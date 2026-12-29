package wasthatyou.darkness.events;

import net.minecraft.tags.BlockTags;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.block.Blocks;
import wasthatyou.darkness.OmnipresenceSoundscape;
import wasthatyou.darkness.OmnipresenceSoundscape.Cue;
import wasthatyou.darkness.OmnipresenceSoundscape.Context;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;
import wasthatyou.darkness.PresencePulsePayload;

/** The abstract identity delegates all optional events to the shared DREAD director. */
public final class Omnipresence {
    private static long pauseUntil;
    private Omnipresence(){}
    static void pauseForPreview(MinecraftServer server){pauseUntil=server.overworld().getGameTime()+200;}
    public static void clear(){pauseUntil=0;FalseComfort.clear();NearMiss.clear();}
    // The only transient optional visual scene is restored when invalid or expired.
    public static void retain(MinecraftServer server){FalseComfort.retain(server);NearMiss.retain(server);}
    public static void reset(ServerPlayer p){FalseComfort.cancel(p);NearMiss.cancel(p);}
    public static boolean tick(ServerPlayer p,int light,int exposure,boolean surface,boolean physical){
        var level=p.serverLevel();long now=level.getGameTime();
        NearMissSites.sample(p);
        if(physical||exposure>0||light<=0||now<pauseUntil){FalseComfort.cancel(p);NearMiss.cancel(p);}
        if(physical||!DreadDirector.slotFree()||now<pauseUntil){
            DreadDirector.occupied(level,now);return false;
        }
        SafeHaven.sample(p,light,exposure);
        return DreadDirector.tick(p,light,exposure,surface);
    }
    /** Called only when a new scene starts, never scans beyond loaded nearby blocks. */
    private static Context context(ServerPlayer p,boolean surface){
        var level=p.serverLevel();var pos=p.blockPosition();
        boolean covered=!level.canSeeSky(pos.above());
        if(covered||!surface){
            int built=0;
            for(int dx=-4;dx<=4;dx+=2)for(int dz=-4;dz<=4;dz+=2)
                for(int dy:new int[]{-1,0,2,3}){
                    var sample=pos.offset(dx,dy,dz);
                    if(!level.hasChunkAt(sample))continue;
                    var block=level.getBlockState(sample);
                    if(block.is(BlockTags.DOORS))return Context.HOUSE;
                    if((block.is(BlockTags.PLANKS)||block.is(Blocks.STONE_BRICKS)||block.is(Blocks.GLASS)||block.is(Blocks.GLASS_PANE))&&++built>=3)return Context.HOUSE;
                }
            if(!surface)return Context.CAVE;
        }
        var biome=level.getBiome(pos);
        if(biome.is(BiomeTags.IS_FOREST)||biome.is(BiomeTags.IS_TAIGA)||biome.is(BiomeTags.IS_JUNGLE))return Context.FOREST;
        for(int dx=-4;dx<=4;dx+=4)for(int dz=-4;dz<=4;dz+=4){
            var sample=pos.offset(dx,2,dz);
            if(level.hasChunkAt(sample)&&(level.getBlockState(sample).is(BlockTags.LEAVES)||level.getBlockState(sample).is(BlockTags.LOGS)))return Context.FOREST;
        }
        return Context.OPEN;
    }
    /** Select the surface from the actual nearby sound origin, with a contextual fallback. */
    static Cue stepAt(ServerPlayer p,Vec3 origin,Context context){
        var level=p.serverLevel();var pos=BlockPos.containing(origin);
        if(!level.hasChunkAt(pos))return OmnipresenceSoundscape.defaultStep(context);
        var block=level.getBlockState(pos.below());
        if(block.is(BlockTags.PLANKS)||block.is(BlockTags.LOGS))return Cue.WOOD_STEP;
        if(block.is(BlockTags.SAND))return Cue.SAND_STEP;
        if(block.is(Blocks.GRAVEL))return Cue.GRAVEL_STEP;
        if(block.is(Blocks.SNOW)||block.is(Blocks.SNOW_BLOCK)||block.is(Blocks.POWDER_SNOW)||level.getBlockState(pos).is(Blocks.SNOW))return Cue.SNOW_STEP;
        if(block.is(BlockTags.DIRT)||block.is(Blocks.GRASS_BLOCK)||block.is(BlockTags.LEAVES))return Cue.GRASS_STEP;
        if(block.is(Blocks.STONE)||block.is(Blocks.DEEPSLATE)||block.is(Blocks.COBBLESTONE)||block.is(Blocks.STONE_BRICKS))return Cue.HUMAN_STEP;
        return OmnipresenceSoundscape.defaultStep(context);
    }

    /** One subtle positional cue, with a real loaded floor and no entity or world mutation. */
    static Cue playUncertainPulse(ServerPlayer p,int light,boolean surface,Cue last,Cue earlier){
        if(!ServerPlayNetworking.canSend(p,PresencePulsePayload.TYPE))return null;
        var l=p.serverLevel();Vec3 look=p.getLookAngle();
        double heading=Math.atan2(look.z,look.x);
        for(int i=0;i<12;i++){
            double angle=heading+(i%2==0?1:-1)*Math.toRadians(90+l.random.nextDouble()*85);
            double radius=5+l.random.nextDouble()*6;
            BlockPos base=BlockPos.containing(p.position().add(Math.cos(angle)*radius,0,Math.sin(angle)*radius));
            for(int dy:new int[]{0,1,-1,2,-2}){
                BlockPos at=base.above(dy);
                if(!l.getWorldBorder().isWithinBounds(at)||!OtherPresenceEvents.validGround(l,at))continue;
                Vec3 origin=Vec3.atBottomCenterOf(at);
                Context ctx=context(p,surface);
                Cue cue=OmnipresenceSoundscape.uncertainCue(ctx,last,earlier,stepAt(p,origin,ctx),k->DreadDirector.detailWeight(l,"cue:"+k.name(),12),4,l.random::nextInt);
                float gain=(light<=7?.24f:.20f)*(.8f+l.random.nextFloat()*.20f);
                if(cue==Cue.BREATH||cue==Cue.WHISPER)gain*=.75f;
                ServerPlayNetworking.send(p,new PresencePulsePayload(origin.x,origin.y+(cue.footstep()?.1:.9),origin.z,cue.ordinal(),gain));
                return cue;
            }
        }
        return null;
    }
    /** A single context-appropriate human cue, with no entity or follow-up. */
    static Cue playFalseCue(ServerPlayer p,boolean footsteps,Cue last,Cue earlier){
        if(!ServerPlayNetworking.canSend(p,PresencePulsePayload.TYPE))return null;
        var l=p.serverLevel();Vec3 look=p.getLookAngle();double heading=Math.atan2(look.z,look.x);
        Context ctx=footsteps?Context.HOUSE:context(p,l.canSeeSky(p.blockPosition().above()));
        for(int i=0;i<16;i++){
            double angle=heading+(i%2==0?1:-1)*Math.toRadians(85+l.random.nextDouble()*85);
            double radius=5+l.random.nextDouble()*6;
            BlockPos base=BlockPos.containing(p.position().add(Math.cos(angle)*radius,0,Math.sin(angle)*radius));
            for(int dy:new int[]{0,1,-1,2,-2}){
                BlockPos at=base.above(dy);
                if(!l.getWorldBorder().isWithinBounds(at)||!OtherPresenceEvents.validGround(l,at))continue;
                Vec3 origin=Vec3.atBottomCenterOf(at);Cue step=stepAt(p,origin,ctx);
                var pool=new java.util.ArrayList<Cue>();
                if(footsteps)pool.add(step);
                else{
                    pool.add(step);
                    switch(ctx){
                        case HOUSE -> {pool.add(Cue.KNOCK);pool.add(Cue.CREAK);}
                        case CAVE -> {pool.add(Cue.DIG);pool.add(Cue.STONE_ROLL);}
                        case FOREST,OPEN -> {pool.add(Cue.TWIG);pool.add(Cue.RUSTLE);}
                    }
                }
                pool.removeIf(c->c==last||c==earlier);
                if(pool.isEmpty())continue;
                Cue cue=pool.get(DreadRefinementRules.weightedIndex(pool,k->DreadDirector.detailWeight(l,"cue:"+k.name(),12),l.random::nextInt));
                ServerPlayNetworking.send(p,new PresencePulsePayload(origin.x,origin.y+(cue.footstep()?.1:.9),origin.z,cue.ordinal(),.20f+l.random.nextFloat()*.05f));
                return cue;
            }
        }
        return null;
    }
    /** A short ordinary cue in the neighborhood of an older real trace, never a forced sequel. */
    static Cue playThreadPulse(ServerPlayer p,DreadContinuity.Thread thread,Cue last,Cue earlier){
        if(!ServerPlayNetworking.canSend(p,PresencePulsePayload.TYPE))return null;
        var l=p.serverLevel();Vec3 center=Vec3.atBottomCenterOf(thread.pos());
        var palette=switch(thread.theme()){
            case WOOD->java.util.List.of(Cue.TWIG,Cue.RUSTLE,Cue.WOOD_STEP);
            case MINING->java.util.List.of(Cue.DIG,Cue.TOOL,Cue.STONE_ROLL);
            case CAMP->java.util.List.of(Cue.CREAK,Cue.BLOCK_PLACE,Cue.TOOL);
            case TRAVEL->java.util.List.of(Cue.HUMAN_STEP,Cue.GRASS_STEP,Cue.RUSTLE);
        };
        var choices=new java.util.ArrayList<>(palette);choices.removeIf(c->c==last||c==earlier);
        if(choices.isEmpty())return null;
        for(int i=0;i<18;i++){
            BlockPos q=BlockPos.containing(center.add(l.random.nextInt(13)-6,0,l.random.nextInt(13)-6));
            for(int dy:new int[]{0,1,-1,2,-2}){
                BlockPos at=q.above(dy);Vec3 pos=Vec3.atBottomCenterOf(at),delta=pos.add(0,1,0).subtract(p.getEyePosition());
                if(delta.lengthSqr()<6*6||delta.lengthSqr()>15*15||delta.normalize().dot(p.getLookAngle())>-.12
                    ||!l.getWorldBorder().isWithinBounds(at)||!OtherPresenceEvents.validGround(l,at)||!l.getFluidState(at).isEmpty())continue;
                Cue cue=choices.get(DreadRefinementRules.weightedIndex(choices,k->DreadDirector.detailWeight(l,"cue:"+k.name(),12),l.random::nextInt));
                if(cue.footstep())cue=stepAt(p,pos,context(p,l.canSeeSky(p.blockPosition().above())));
                if(cue==last||cue==earlier)continue;
                ServerPlayNetworking.send(p,new PresencePulsePayload(pos.x,pos.y+(cue.footstep()?.1:.9),pos.z,cue.ordinal(),.19f+l.random.nextFloat()*.05f));
                return cue;
            }
        }
        return null;
    }
    public static String status(ServerPlayer p){
        String state=PursuerManifestations.ambient(p)?"NIGHT STALKER":DreadDirector.slotFree()?"ABSTRACT":"OCCUPIED";
        return state+" | "+DreadDirector.status(p.serverLevel())+" | familiar sites="+SafeHaven.count(p);
    }
}
