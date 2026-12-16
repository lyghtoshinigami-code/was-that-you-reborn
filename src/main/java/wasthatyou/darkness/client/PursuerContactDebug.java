package wasthatyou.darkness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

/** F8 overlay, drawn after both render passes in dispatcher-relative coordinates. */
record PursuerContactDebug(String name, GroundContactArm.Pose pose, GroundContactArm.Surface hit,
        GroundContactArm.Support anchor, Vector3d pole, GroundContactArm.State state, double tick,
        PursuerContactWindow window) {
    void draw(PoseStack stack, MultiBufferSource buffers, Vec3 origin) {
        var mc = Minecraft.getInstance();
        var lines = buffers.getBuffer(RenderType.lines());
        stack.pushPose();
        var wrist = relative(pose.wrist(), origin);
        var shoulder = relative(pose.shoulder(), origin);
        var elbow = relative(pose.elbow(), origin);
        box(stack, lines, wrist, .052, 0, 1, 1);
        if (hit != null) box(stack, lines, relative(hit.point(), origin), .07, 1, .8f, 0);
        if (anchor != null) box(stack, lines, relative(anchor.surface().point(), origin), .038, 0, 1, .2f);
        Vector3d direction = pole == null ? new Vector3d(elbow).sub(shoulder).normalize() : pole;
        line(stack, lines, elbow, new Vector3d(elbow).fma(.5, direction), 0xffff55cc);
        Vector3d goal = anchor == null ? wrist : relative(anchor.surface().point(), origin);
        Vector3d end = new Vector3d(goal).sub(shoulder).normalize(pose.reach()).add(shoulder);
        line(stack, lines, shoulder, end, 0xff8499ff);
        box(stack, lines, end, .025, .5f, .6f, 1);
        stack.translate(wrist.x, wrist.y + .3, wrist.z);
        stack.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        stack.scale(-.011f, -.011f, .011f);
        String text = String.format(Locale.ROOT, "%s %s  %.1f [%.1f–%.1f]", name, state, tick, window.start(), window.end());
        mc.font.drawInBatch(text, -mc.font.width(text)/2f, 0, 0xffffffff, false, stack.last().pose(),
                buffers, Font.DisplayMode.SEE_THROUGH, 0x80000000, LightTexture.FULL_BRIGHT);
        stack.popPose();
    }

    private static Vector3d relative(Vector3d point, Vec3 origin) {
        return new Vector3d(point).sub(origin.x, origin.y, origin.z);
    }

    private static void box(PoseStack stack, VertexConsumer lines, Vector3d p, double d, float r, float g, float b) {
        LevelRenderer.renderLineBox(stack, lines, p.x-d,p.y-d,p.z-d,p.x+d,p.y+d,p.z+d, r,g,b,1);
    }

    private static void line(PoseStack stack, VertexConsumer lines, Vector3d a, Vector3d b, int color) {
        var n = new Vector3d(b).sub(a).normalize();
        for (var p : new Vector3d[]{a,b})
            lines.addVertex(stack.last().pose(), (float)p.x, (float)p.y, (float)p.z).setColor(color)
                    .setNormal(stack.last(), (float)n.x, (float)n.y, (float)n.z);
    }
}
