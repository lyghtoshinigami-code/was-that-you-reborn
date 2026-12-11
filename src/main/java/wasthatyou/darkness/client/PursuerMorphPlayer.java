package wasthatyou.darkness.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import wasthatyou.darkness.events.ListeningEntity;

/** Render only the chosen in-game profile's vanilla skin. No fake player or network identity. */
final class PursuerMorphPlayer {
    private static final ResourceLocation CUES=ResourceLocation.fromNamespaceAndPath("was-that-you","pursuer/transformation_cues.json");
    private final PlayerModel<ListeningEntity> normal, slim;
    private JsonObject tracks;
    private boolean loadAttempted;
    PursuerMorphPlayer(EntityRendererProvider.Context context){
        normal=new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER),false);
        slim=new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM),true);
    }
    private void load(){
        if(loadAttempted)return;
        loadAttempted=true;
        try(var reader=new InputStreamReader(Minecraft.getInstance().getResourceManager().getResourceOrThrow(CUES).open(),StandardCharsets.UTF_8)){
            tracks=JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("player_preview_tracks");
        }catch(Exception ex){
            com.mojang.logging.LogUtils.getLogger().error("Cannot load Pursuer transformation cues",ex);
        }
    }
    private static String key(int tick){return BigDecimal.valueOf(tick/20.0).stripTrailingZeros().toPlainString();}
    private float sample(String bone,String channel,float seconds,int axis,float fallback){
        if(tracks==null)return fallback;
        var curve=tracks.getAsJsonObject(bone).getAsJsonObject(channel);
        float frame=Mth.clamp(seconds*20,0,104);
        int low=Mth.floor(frame), high=Math.min(104,low+1);
        float a=curve.getAsJsonArray(key(low)).get(axis).getAsFloat();
        float b=curve.getAsJsonArray(key(high)).get(axis).getAsFloat();
        return Mth.lerp(frame-low,a,b);
    }
    private void rotate(ModelPart part,String bone,float seconds){
        part.xRot=sample(bone,"rotation",seconds,0,0)*Mth.DEG_TO_RAD;
        part.yRot=sample(bone,"rotation",seconds,1,0)*Mth.DEG_TO_RAD;
        part.zRot=sample(bone,"rotation",seconds,2,0)*Mth.DEG_TO_RAD;
    }
    void render(ListeningEntity mob,float yaw,float partialTick,float seconds,PoseStack poses,MultiBufferSource buffers,int light){
        load();
        var mc=Minecraft.getInstance();
        var uuid=mob.morphPlayer().orElse(mob.getUUID());
        var info=mc.getConnection()==null?null:mc.getConnection().getPlayerInfo(uuid);
        PlayerSkin skin=info==null?DefaultPlayerSkin.get(uuid):info.getSkin();
        var model=skin.model()==PlayerSkin.Model.SLIM?slim:normal;
        model.setAllVisible(true);
        model.attackTime=0;model.riding=false;model.young=false;
        model.crouching=false;
        model.setupAnim(mob,0,0,0,0,0);
        rotate(model.head,"player_preview_head",seconds);
        rotate(model.body,"player_preview_body",seconds);
        rotate(model.leftArm,"player_preview_left_arm",seconds);
        rotate(model.rightArm,"player_preview_right_arm",seconds);
        model.hat.copyFrom(model.head);model.jacket.copyFrom(model.body);
        model.leftSleeve.copyFrom(model.leftArm);model.rightSleeve.copyFrom(model.rightArm);
        model.leftPants.copyFrom(model.leftLeg);model.rightPants.copyFrom(model.rightLeg);
        float fallback=Mth.clamp((seconds-3.42f)/0.53f,0.001f,1f);
        float sx=sample("player_preview_root","scale",seconds,0,fallback);
        float sy=sample("player_preview_root","scale",seconds,1,fallback);
        float sz=sample("player_preview_root","scale",seconds,2,fallback);
        float rise=sample("player_preview_root","position",seconds,1,0)/16f;
        poses.pushPose();
        try{
            poses.translate(0,rise,0);
            poses.mulPose(Axis.YP.rotationDegrees(180f-Mth.rotLerp(partialTick,mob.yBodyRotO,mob.yBodyRot)));
            poses.scale(-sx,-sy,sz);poses.translate(0,-1.501f,0);
            model.renderToBuffer(poses,buffers.getBuffer(RenderType.entityCutoutNoCull(skin.texture())),light,OverlayTexture.NO_OVERLAY,-1);
        }finally{poses.popPose();}
    }
}
