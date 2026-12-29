package wasthatyou.darkness.events;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import wasthatyou.darkness.NearMissVisualPayload;
import wasthatyou.darkness.PresencePulsePayload;
import wasthatyou.darkness.OmnipresenceSoundscape.Context;
import wasthatyou.darkness.OmnipresenceSoundscape.Cue;
import wasthatyou.voice.UnfinishedEcho;
import static wasthatyou.darkness.events.NearMissRules.*;

/** A single bounded almost-encounter; no automatic chase, damage, actor loop or chunk ticket. */
final class NearMiss {
    private NearMiss(){}
    private record Action(ServerLevel level,long tick,BlockPos pos){}
    private static final Map<UUID,Action> knocks=new HashMap<>(),mining=new HashMap<>();
    private record Beat(Vec3 at,Cue cue){}
    private static final class Scene {
        final ServerPlayer owner;final ServerLevel level;final List<Beat> beats;final Vec3 origin;final int visual;final long expires;
        int cursor;long next;Vec3 lastHeard;
        Scene(ServerPlayer p,List<Beat> beats,Vec3 origin,int visual,int duration){
            owner=p;level=p.serverLevel();this.beats=List.copyOf(beats);this.origin=origin;this.visual=visual;
            next=level.getGameTime();expires=next+duration;
        }
    }
    private static Scene scene;
    static boolean active(){return scene!=null;}
    static void clear(){scene=null;knocks.clear();mining.clear();}
    private static boolean eligible(ServerPlayer p){
        return p!=null&&p.isAlive()&&!p.isCreative()&&!p.isSpectator()&&!p.isSleeping()&&!p.hasDisconnected()
            &&p.serverLevel().dimension().equals(Level.OVERWORLD);
    }
    private static boolean loaded(ServerLevel l,BlockPos q){
        return q.getY()>=l.getMinBuildHeight()&&q.getY()<l.getMaxBuildHeight()&&l.hasChunkAt(q)&&l.getWorldBorder().isWithinBounds(q);
    }
    private static boolean supported(ServerLevel l,BlockPos q){
        return loaded(l,q)&&loaded(l,q.above())&&loaded(l,q.below())&&OtherPresenceEvents.validGround(l,q)
            &&l.getFluidState(q).isEmpty()&&l.getFluidState(q.above()).isEmpty()&&!l.getBlockState(q.below()).is(Blocks.MAGMA_BLOCK);
    }
    private static Action recent(ServerPlayer p,Map<UUID,Action> entries){
        Action a=entries.get(p.getUUID());
        return a!=null&&a.level==p.serverLevel()&&fresh(a.level.getGameTime(),a.tick)&&a.pos.distSqr(p.blockPosition())<8*8?a:null;
    }
    private static void remember(ServerPlayer p,BlockPos pos,Map<UUID,Action> entries){
        if(!eligible(p))return;
        if(entries.size()>=MAX_ACTIONS&&!entries.containsKey(p.getUUID()))return;
        entries.put(p.getUUID(),new Action(p.serverLevel(),p.serverLevel().getGameTime(),pos.immutable()));
    }
    static void knocked(ServerPlayer p,BlockPos pos){remember(p,pos,knocks);}
    static void mined(ServerPlayer p,BlockPos pos){remember(p,pos,mining);}
    private static boolean voiceReady(ServerPlayer p){
        return FabricLoader.getInstance().isModLoaded("voicechat")&&UnfinishedEcho.nearReplyAvailable(p);
    }
    private static boolean rayClear(ServerPlayer p,Vec3 to){
        ServerLevel l=p.serverLevel();Vec3 from=p.getEyePosition();
        int samples=Math.max(1,(int)Math.ceil(from.distanceTo(to)));
        for(int i=0;i<=samples;i++)if(!loaded(l,BlockPos.containing(from.lerp(to,(double)i/samples))))return false;
        return l.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p)).getType()==HitResult.Type.MISS;
    }
    private static boolean visible(ServerPlayer p,Vec3 at){
        Vec3 d=at.subtract(p.getEyePosition());
        return d.lengthSqr()<1||d.normalize().dot(p.getLookAngle())>.82&&rayClear(p,at);
    }
    private static boolean canCue(ServerPlayer p){return ServerPlayNetworking.canSend(p,PresencePulsePayload.TYPE);}
    private static boolean canVisual(ServerPlayer p){return ServerPlayNetworking.canSend(p,NearMissVisualPayload.TYPE);}
    private static boolean pulse(ServerPlayer p,Beat b){
        if(!canCue(p)||p.distanceToSqr(b.at)>18*18||!loaded(p.serverLevel(),BlockPos.containing(b.at)))return false;
        ServerPlayNetworking.send(p,new PresencePulsePayload(b.at.x,b.at.y,b.at.z,b.cue.ordinal(),.27f+p.getRandom().nextFloat()*.03f));return true;
    }
    private static boolean sequence(ServerPlayer p,List<Beat> beats){
        if(beats.isEmpty()||!pulse(p,beats.get(0)))return false;
        if(beats.size()==1)return true;
        Scene s=new Scene(p,beats,beats.get(0).at,0,120);s.cursor=1;s.lastHeard=beats.get(0).at;
        s.next+=pulseGap(p.getRandom()::nextInt);scene=s;return true;
    }
    private static boolean visual(ServerPlayer p,NearMissVisualPayload packet){
        if(!canVisual(p))return false;
        ServerPlayNetworking.send(p,packet);scene=new Scene(p,List.of(),new Vec3(packet.x(),packet.y(),packet.z()),packet.kind(),packet.ticks());return true;
    }
    static void cancel(ServerPlayer p){
        if(scene!=null&&scene.owner==p)cancel();
        var body=ManifestationController.ambientBody();if(body!=null&&body.nearMissFor(p))body.discard();
        if(FabricLoader.getInstance().isModLoaded("voicechat"))UnfinishedEcho.stopNearReply(p);
    }
    private static void cancel(){
        Scene s=scene;scene=null;
        if(s!=null&&s.visual!=0&&!s.owner.hasDisconnected()&&s.owner.serverLevel()==s.level&&canVisual(s.owner))
            ServerPlayNetworking.send(s.owner,NearMissVisualPayload.stop());
    }
    static void retain(MinecraftServer server){
        long now=server.overworld().getGameTime();
        if(now%20==0){
            knocks.entrySet().removeIf(e->!fresh(now,e.getValue().tick)||server.getPlayerList().getPlayer(e.getKey())==null);
            mining.entrySet().removeIf(e->!fresh(now,e.getValue().tick)||server.getPlayerList().getPlayer(e.getKey())==null);
        }
        Scene s=scene;if(s==null)return;ServerPlayer p=s.owner;
        if(server.getPlayerList().getPlayer(p.getUUID())!=p||!eligible(p)||p.serverLevel()!=s.level
            ||!DreadDirector.voicePhysicalFree()||now>=s.expires||!loaded(s.level,BlockPos.containing(s.origin))){cancel();return;}
        if(s.visual!=0){
            if(p.distanceToSqr(s.origin)<7*7||p.distanceToSqr(s.origin)>26*26)cancel();
            return;
        }
        if(s.cursor>=s.beats.size()||s.lastHeard!=null&&stopAudio(p.distanceToSqr(s.lastHeard),visible(p,s.lastHeard))){cancel();return;}
        if(now<s.next)return;
        Beat next=s.beats.get(s.cursor);
        if(stopAudio(p.distanceToSqr(next.at),visible(p,next.at))||!pulse(p,next)){cancel();return;}
        s.lastHeard=next.at;s.cursor++;s.next=now+pulseGap(p.getRandom()::nextInt);
    }
    static Kind automatic(ServerPlayer p,Kind last,Kind earlier,boolean allowVoice){
        if(!eligible(p)||!DreadDirector.slotFree())return null;
        for(Kind k:options(PursuerAdaptation.day(p.serverLevel()),recent(p,knocks)!=null,recent(p,mining)!=null,allowVoice&&voiceReady(p),last,earlier,k->DreadDirector.detailWeight(p.serverLevel(),"near:"+k.name(),12),p.getRandom()::nextInt))
            if(play(p,k,false))return k;
        return null;
    }
    static boolean test(ServerPlayer p,Kind k){
        return eligible(p)&&DreadDirector.slotFree()&&play(p,k,true);
    }
    private static boolean play(ServerPlayer p,Kind k,boolean manual){
        ServerLevel l=p.serverLevel();
        return switch(k){
            case DOORWAY -> OtherManifestations.test(p,OtherManifestations.Profile.NEAR_DOOR,true);
            case TREE_PEEK -> OtherManifestations.test(p,OtherManifestations.Profile.NEAR_TREE,true);
            case TUNNEL_CROSSING -> OtherManifestations.test(p,OtherManifestations.Profile.NEAR_TUNNEL,true);
            case NAME_TAG -> nameTag(p);
            case RETREATING_STEPS -> retreat(p);
            case CLOSING_DOOR -> closeDoor(p);
            case STAIR_STEPS -> stairs(p);
            case DRIFTING_BOAT -> boat(p);
            case MINING_STOPS -> work(p,true);
            case BUILDING_STOPS -> work(p,false);
            case FRESH_ITEM -> AlmostHuman.tryNearPlace(p,AlmostHumanRules.Kind.DROPPED_ITEMS)!=null;
            case FRESH_TREE -> freshTree(p);
            case VOICE_REPLY -> FabricLoader.getInstance().isModLoaded("voicechat")&&UnfinishedEcho.tryNearReply(p,manual);
            case KNOCK_REPLY -> reply(p,true,manual);
            case MINING_REPLY -> reply(p,false,manual);
            case WARM_CAMP -> NearMissSites.encounter(p)!=null;
        };
    }
    private static BlockPos source(ServerPlayer p,int min,int max,boolean occluded,boolean forward,boolean stone){
        ServerLevel l=p.serverLevel();Vec3 look=p.getLookAngle();double heading=Math.atan2(look.z,look.x);
        for(int i=0;i<30;i++){
            double a=heading+(forward?0:Math.PI)+(l.random.nextDouble()-.5)*Math.PI*.95;
            double radius=min+l.random.nextInt(max-min+1);
            BlockPos base=BlockPos.containing(p.position().add(Math.cos(a)*radius,0,Math.sin(a)*radius));
            for(int dy:new int[]{0,1,-1,2,-2,3,-3}){
                BlockPos q=base.above(dy);
                if(!supported(l,q))continue;
                Vec3 at=Vec3.atBottomCenterOf(q).add(0,1,0);
                if(p.distanceToSqr(at)>18*18||visible(p,at)||occluded&&rayClear(p,at))continue;
                if(stone){
                    boolean wall=false;
                    for(Direction side:Direction.Plane.HORIZONTAL){
                        BlockPos a1=q.relative(side);
                        if(!loaded(l,a1))continue;
                        var b=l.getBlockState(a1);
                        wall|=b.is(Blocks.STONE)||b.is(Blocks.DEEPSLATE)||b.is(Blocks.ANDESITE)||b.is(Blocks.GRANITE)||b.is(Blocks.DIORITE);
                    }
                    if(!wall)continue;
                }
                return q;
            }
        }
        return null;
    }
    private static boolean retreat(ServerPlayer p){
        if(!canCue(p))return false;ServerLevel l=p.serverLevel();
        BlockPos q=source(p,5,9,false,false,false);if(q==null)return false;
        var beats=new ArrayList<Beat>();BlockPos at=q;
        for(int i=0;i<5;i++){
            Vec3 pos=Vec3.atBottomCenterOf(at).add(0,.1,0);
            beats.add(new Beat(pos,Omnipresence.stepAt(p,pos,Context.OPEN)));
            BlockPos best=null;double dist=p.distanceToSqr(pos);
            for(Direction side:Direction.Plane.HORIZONTAL){
                BlockPos step=at.relative(side);double range=p.distanceToSqr(Vec3.atCenterOf(step));
                if(range>dist+.5&&range<16*16&&supported(l,step)&&!visible(p,Vec3.atCenterOf(step))){best=step;dist=range;}
            }
            if(best==null)break;at=best;
        }
        return beats.size()>=2&&sequence(p,beats);
    }
    private static boolean closeDoor(ServerPlayer p){
        if(!canCue(p))return false;ServerLevel l=p.serverLevel();BlockPos center=p.blockPosition();BlockPos soundOnly=null;
        for(BlockPos raw:BlockPos.betweenClosed(center.offset(-16,-3,-16),center.offset(16,4,16))){
            BlockPos q=raw.immutable();double dist=p.distanceToSqr(Vec3.atCenterOf(q));
            if(dist<9*9||dist>16*16||!loaded(l,q)||!loaded(l,q.above())||visible(p,Vec3.atCenterOf(q)))continue;
            var state=l.getBlockState(q);
            if(!state.is(BlockTags.WOODEN_DOORS)||!state.hasProperty(DoorBlock.HALF)||state.getValue(DoorBlock.HALF)!=DoubleBlockHalf.LOWER)continue;
            if(state.getValue(DoorBlock.OPEN)&&FalseComfort.nearClose(p,q)){
                pulse(p,new Beat(Vec3.atCenterOf(q),Cue.DOOR_CLOSE));return true;
            }
            if(!state.getValue(DoorBlock.OPEN)&&soundOnly==null)soundOnly=q;
        }
        return soundOnly!=null&&pulse(p,new Beat(Vec3.atCenterOf(soundOnly),Cue.DOOR_CLOSE));
    }
    private static boolean stairBlock(ServerLevel l,BlockPos q){
        return loaded(l,q)&&(l.getBlockState(q).is(Blocks.LADDER)||l.getBlockState(q).getBlock() instanceof StairBlock);
    }
    private static boolean stairs(ServerPlayer p){
        if(!canCue(p))return false;ServerLevel l=p.serverLevel();BlockPos center=p.blockPosition();
        for(BlockPos raw:BlockPos.betweenClosed(center.offset(-10,-3,-10),center.offset(10,4,10))){
            BlockPos q=raw.immutable();double dist=p.distanceToSqr(Vec3.atCenterOf(q));
            if(dist<5*5||dist>14*14||!stairBlock(l,q)||visible(p,Vec3.atCenterOf(q)))continue;
            var beats=new ArrayList<Beat>();BlockPos at=q;
            for(int i=0;i<4;i++){
                beats.add(new Beat(Vec3.atCenterOf(at),l.getBlockState(at).is(Blocks.LADDER)?Cue.LADDER_STEP:Cue.WOOD_STEP));
                BlockPos next=at.above();
                if(!stairBlock(l,next)){
                    next=null;for(Direction side:Direction.Plane.HORIZONTAL){
                        BlockPos a=at.relative(side).above();if(stairBlock(l,a)){next=a;break;}
                    }
                }
                if(next==null||visible(p,Vec3.atCenterOf(next))||p.distanceToSqr(Vec3.atCenterOf(next))>17*17)break;
                at=next;
            }
            if(beats.size()>=2)return sequence(p,beats);
        }
        return false;
    }
    private static boolean work(ServerPlayer p,boolean mine){
        if(!canCue(p))return false;
        ServerLevel l=p.serverLevel();Cue cue=mine?Cue.DIG:Cue.BLOCK_PLACE;
        // In suitable natural terrain, leave actual protected evidence. Otherwise the sound has no guaranteed explanation.
        var evidence=AlmostHuman.tryNearPlace(p,mine?AlmostHumanRules.Kind.TUNNEL:AlmostHumanRules.Kind.UNFINISHED);
        BlockPos q=evidence==null?source(p,6,13,mine,false,mine):evidence.anchor();
        if(q==null)return false;Vec3 at=Vec3.atCenterOf(q);
        if(evidence!=null&&p.distanceToSqr(at)>14*14){
            Vec3 towards=p.position().subtract(at).normalize();
            for(int step=2;step<=10;step+=2){
                BlockPos nearer=BlockPos.containing(at.add(towards.scale(step)));Vec3 candidate=Vec3.atCenterOf(nearer);
                if(supported(l,nearer)&&p.distanceToSqr(candidate)<=14*14&&!visible(p,candidate)){at=candidate;break;}
            }
        }
        if(p.distanceToSqr(at)<=16*16&&!visible(p,at)){
            int count=2+l.random.nextInt(4);var beats=new ArrayList<Beat>();
            for(int i=0;i<count;i++)beats.add(new Beat(at,cue));
            if(sequence(p,beats))return true;
        }
        return evidence!=null;
    }
    private static boolean freshTree(ServerPlayer p){
        var evidence=AlmostHuman.tryNearPlace(p,AlmostHumanRules.Kind.FRESH_STUMP);
        if(evidence==null)return false;
        pulse(p,new Beat(Vec3.atCenterOf(evidence.anchor()),Cue.LEAVES));return true;
    }
    private static boolean reply(ServerPlayer p,boolean knock,boolean manual){
        if(!canCue(p))return false;ServerLevel l=p.serverLevel();
        Map<UUID,Action> entries=knock?knocks:mining;Action action=recent(p,entries);
        if(action==null&&!manual)return false;
        if(knock&&action!=null&&loaded(l,action.pos)&&l.getBlockState(action.pos).is(BlockTags.WOODEN_DOORS)){
            var state=l.getBlockState(action.pos);
            if(state.hasProperty(DoorBlock.FACING)){
                Direction side=state.getValue(DoorBlock.FACING);
                BlockPos one=action.pos.relative(side),two=action.pos.relative(side.getOpposite());
                BlockPos away=p.distanceToSqr(Vec3.atCenterOf(one))>p.distanceToSqr(Vec3.atCenterOf(two))?one:two;
                if(loaded(l,away)&&pulse(p,new Beat(Vec3.atCenterOf(away),Cue.KNOCK))){entries.remove(p.getUUID());return true;}
            }
        }
        BlockPos q=source(p,5,11,!knock,false,!knock);
        if(q==null)return false;
        if(pulse(p,new Beat(Vec3.atCenterOf(q),knock?Cue.KNOCK:Cue.BLOCK_BREAK))){entries.remove(p.getUUID());return true;}
        return false;
    }
    private static boolean nameTag(ServerPlayer p){
        if(!canVisual(p))return false;
        BlockPos q=source(p,10,17,true,true,false);if(q==null)return false;
        Vec3 at=Vec3.atBottomCenterOf(q);
        return visual(p,new NearMissVisualPayload(NearMissVisualPayload.NAME,at.x,at.y,at.z,0,0,12+p.getRandom().nextInt(13)));
    }
    private static boolean water(ServerLevel l,BlockPos q){
        return loaded(l,q)&&loaded(l,q.above())&&l.getFluidState(q).is(FluidTags.WATER)
            &&l.getFluidState(q.above()).isEmpty()&&l.getBlockState(q.above()).isAir();
    }
    private static boolean boat(ServerPlayer p){
        if(!canVisual(p))return false;ServerLevel l=p.serverLevel();BlockPos center=p.blockPosition();
        if(l.getFluidState(center).is(FluidTags.WATER))return false;
        for(int i=0;i<32;i++){
            double a=l.random.nextDouble()*Math.PI*2,r=10+l.random.nextInt(8);
            BlockPos base=BlockPos.containing(p.position().add(Math.cos(a)*r,0,Math.sin(a)*r));
            for(int dy:new int[]{-1,0,-2,1,-3,2}){
                BlockPos q=base.above(dy);if(!water(l,q))continue;
                Vec3 at=Vec3.atBottomCenterOf(q).add(0,.92,0);
                Vec3 outward=at.subtract(p.position());outward=new Vec3(outward.x,0,outward.z).normalize();
                boolean safe=true;
                for(int j=0;j<=4;j++){
                    BlockPos path=BlockPos.containing(at.add(outward.scale(j*.8)));
                    if(!water(l,path)||!l.getEntitiesOfClass(net.minecraft.world.entity.Entity.class,new AABB(path).inflate(.8)).isEmpty()){safe=false;break;}
                }
                if(safe)return visual(p,new NearMissVisualPayload(NearMissVisualPayload.BOAT,at.x,at.y,at.z,outward.x*.045,outward.z*.045,52+l.random.nextInt(19)));
            }
        }
        return false;
    }
}
