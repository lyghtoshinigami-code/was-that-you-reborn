package wasthatyou.darkness.events;

import com.player2.playerengine.tasks.base.Task;
import com.player2.playerengine.tasks.construction.PlaceBlockTask;
import com.player2.playerengine.tasks.movement.GetToBlockTask;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import java.util.Arrays;

/** Choose a generic prospecting region, not a coordinate derived from hidden ore. */
public final class PresenceProspectTask extends Task {
    private final Block[] blocks;
    private BlockPos destination,lightTarget;
    private long deadline,lightDeadline,nextLight;
    private int legs;
    private long nextSurvey;
    private double heading=Double.NaN;
    private final java.util.ArrayDeque<BlockPos> visited=new java.util.ArrayDeque<>();
    BlockPos currentWorksite(){return lightTarget!=null?lightTarget:destination;}
    public PresenceProspectTask(Block[] blocks){this.blocks=blocks.clone();}
    public static boolean supports(Block[] blocks){
        for(var block:blocks)if(BuiltInRegistries.BLOCK.getKey(block).getPath().endsWith("_ore")||block==Blocks.ANCIENT_DEBRIS)return true;
        return false;
    }
    private boolean diamond(){return Arrays.asList(blocks).contains(Blocks.DIAMOND_ORE)||Arrays.asList(blocks).contains(Blocks.DEEPSLATE_DIAMOND_ORE);}
    private boolean coal(){return Arrays.asList(blocks).contains(Blocks.COAL_ORE)||Arrays.asList(blocks).contains(Blocks.DEEPSLATE_COAL_ORE);}
    private int torches(){
        int count=0;for(var stack:controller.getInventory().main)if(stack.is(Items.TORCH))count+=stack.getCount();
        return count;
    }
    @Override protected void onStart(){destination=lightTarget=null;deadline=lightDeadline=nextLight=nextSurvey=0;}
    @Override protected Task onTick(){
        var l=controller.getWorld();var body=controller.getEntity();var pos=body.blockPosition();long now=l.getGameTime();
        OtherPresenceEntity presence=body instanceof OtherPresenceEntity p?p:null;
        if(lightTarget!=null){
            if(now<lightDeadline&&l.hasChunkAt(lightTarget)&&l.isEmptyBlock(lightTarget)&&torches()>0&&(presence==null||!presence.externalRejectedWorksite(lightTarget)))
                return new PlaceBlockTask(lightTarget,Blocks.TORCH);
            if(presence!=null&&l.hasChunkAt(lightTarget)&&!l.getBlockState(lightTarget).is(Blocks.TORCH)){
                presence.externalRejectWorksite(lightTarget);
                OtherPresenceConfig.log("EXTERNAL LIGHT REPLAN "+lightTarget);
            }
            lightTarget=null;nextLight=now+20;
        }
        if(now>=nextLight&&!body.isInWater()&&torches()>0&&l.getMaxLocalRawBrightness(pos)<7){
            nextLight=now+80;
            for(var d:Direction.Plane.HORIZONTAL){
                var q=pos.relative(d);var floor=q.below();
                if(l.hasChunkAt(q)&&l.hasChunkAt(floor)&&l.isEmptyBlock(q)&&l.getBlockState(floor).isFaceSturdy(l,floor,Direction.UP)&&(presence==null||!presence.externalRejectedWorksite(q))){
                    lightTarget=q.immutable();lightDeadline=now+70;
                    return new PlaceBlockTask(lightTarget,Blocks.TORCH);
                }
            }
        }
        // Unlit prospecting still uses land-biased waypoints, not unrestricted wandering.
        boolean unlit=torches()==0;
        if(now<nextSurvey)return null;
        if(destination==null||pos.distSqr(destination)<=4||now>=deadline||(presence!=null&&presence.externalRejectedWorksite(destination))){
            boolean failed=destination!=null&&pos.distSqr(destination)>4;
            if(destination!=null){
                if(failed&&presence!=null)presence.externalRejectWorksite(destination);
                visited.addLast(destination);while(visited.size()>12)visited.removeFirst();
            }
            if(Double.isNaN(heading))heading=body.getYRot();
            heading=PresenceTravelRhythm.nextHeading(heading,legs++,failed,body.getId());
            int depth=diamond()?-48:coal()?48:32;
            depth=Math.max(l.getMinBuildHeight()+8,Math.min(l.getMaxBuildHeight()-8,depth));
            // Shallow diagonal legs; avoid asking the pathfinder to dig a deep pit.
            int dy=unlit?0:Math.max(-2,Math.min(2,depth-pos.getY()));
            destination=null;
            // Keep a general direction instead of walking around a four-sided loop.
            // Candidate positions are geometric only, not selected from hidden ores.
            for(double turn:new double[]{0,30,-30,65,-65,110,-110,180}){
                double angle=Math.toRadians(heading+turn);
                int length=12+Math.floorMod(body.getId()+legs,5);
                var q=pos.offset((int)Math.round(-Math.sin(angle)*length),dy,(int)Math.round(Math.cos(angle)*length));
                if(!l.hasChunkAt(q)||(presence!=null&&presence.externalRejectedWorksite(q))||!PresenceLandSurvey.accept(l,pos,q))continue;
                if(visited.stream().anyMatch(old->old.distSqr(q)<36))continue;
                destination=q.immutable();heading+=turn;break;
            }
            deadline=now+400;
            if(destination!=null)OtherPresenceConfig.log("EXTERNAL PROSPECT waypoint="+destination+" depth="+depth+" observed target=false");
        }
        if(destination==null){nextSurvey=now+20;setDebugState("Surveying for a dry route");return null;}
        setDebugState("Exploring region for new visible ores");
        return new GetToBlockTask(destination,true);
    }
    @Override protected void onStop(Task interruptTask){}
    @Override protected boolean isEqual(Task other){return other instanceof PresenceProspectTask task&&Arrays.equals(blocks,task.blocks);}
    @Override protected String toDebugString(){return "WTY visual ore prospecting";}
}
