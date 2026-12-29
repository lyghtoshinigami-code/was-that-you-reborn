package wasthatyou.darkness.events;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import java.util.List;
import java.util.ArrayList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import wasthatyou.darkness.OmnipresenceSoundscape.Cue;
import net.fabricmc.loader.api.FabricLoader;
import wasthatyou.voice.UnfinishedEcho;
import wasthatyou.voice.UnfinishedEchoRules;

/** One permanent scheduler per overworld, not one timer per entity or player. */
public final class DreadDirector {
    private DreadDirector(){}
    private static final class Ledger extends SavedData {
        long next, count,nextVoice,settleUntil,quietCount,nextNear,nearCount,nextPhysical;
        List<DreadRefinementRules.Mark> history=List.of();
        NearMissRules.Kind lastNear,earlierNear;
        FalseComfortRules.Phase phase=FalseComfortRules.Phase.WAITING;
        FalseComfortRules.Anomaly lastAnomaly;
        DreadRules.Event last, earlier;
        Cue lastCue, earlierCue;
        boolean calm;
        private static <E extends Enum<E>> E parse(Class<E> type,String name){
            try{return Enum.valueOf(type,name);}catch(IllegalArgumentException e){return null;}
        }
        static Ledger load(CompoundTag t,HolderLookup.Provider lookup){
            Ledger d=new Ledger();d.next=t.getLong("Next");d.count=t.getLong("Count");d.nextVoice=t.getLong("NextVoice");
            d.last=parse(DreadRules.Event.class,t.getString("Last"));
            d.earlier=parse(DreadRules.Event.class,t.getString("Earlier"));
            d.lastCue=parse(Cue.class,t.getString("LastCue"));
            d.earlierCue=parse(Cue.class,t.getString("EarlierCue"));
            d.calm=t.getBoolean("Calm");d.quietCount=t.getLong("QuietCount");d.settleUntil=t.getLong("SettleUntil");
            var phase=parse(FalseComfortRules.Phase.class,t.getString("Phase"));
            d.phase=phase!=null?phase:d.calm?FalseComfortRules.Phase.PEACE:FalseComfortRules.Phase.WAITING;
            d.lastAnomaly=parse(FalseComfortRules.Anomaly.class,t.getString("LastAnomaly"));
            d.nextNear=t.getLong("NextNear");d.nearCount=t.getLong("NearCount");d.nextPhysical=t.getLong("NextPhysical");
            var marks=t.getList("OutputHistory",Tag.TAG_COMPOUND);var history=new ArrayList<DreadRefinementRules.Mark>();
            for(int i=Math.max(0,marks.size()-DreadRefinementRules.MAX_MARKS);i<marks.size();i++){
                CompoundTag mark=marks.getCompound(i);String key=mark.getString("Key");
                if(!key.isEmpty()&&key.length()<=64)history.add(new DreadRefinementRules.Mark(key,mark.getLong("Tick")));
            }
            d.history=List.copyOf(history);
            d.lastNear=parse(NearMissRules.Kind.class,t.getString("LastNear"));d.earlierNear=parse(NearMissRules.Kind.class,t.getString("EarlierNear"));
            return d;
        }
        @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider lookup){
            t.putLong("Next",next);t.putLong("Count",count);t.putBoolean("Calm",calm);t.putLong("NextVoice",nextVoice);
            t.putLong("QuietCount",quietCount);t.putLong("SettleUntil",settleUntil);t.putString("Phase",phase.name());
            if(lastAnomaly!=null)t.putString("LastAnomaly",lastAnomaly.name());
            t.putLong("NextNear",nextNear);t.putLong("NearCount",nearCount);t.putLong("NextPhysical",nextPhysical);
            ListTag marks=new ListTag();for(var mark:history){var row=new CompoundTag();row.putString("Key",mark.key());row.putLong("Tick",mark.tick());marks.add(row);}t.put("OutputHistory",marks);
            if(lastNear!=null)t.putString("LastNear",lastNear.name());if(earlierNear!=null)t.putString("EarlierNear",earlierNear.name());
            if(last!=null)t.putString("Last",last.name());
            if(earlier!=null)t.putString("Earlier",earlier.name());
            if(lastCue!=null)t.putString("LastCue",lastCue.name());
            if(earlierCue!=null)t.putString("EarlierCue",earlierCue.name());
            return t;
        }
        void record(DreadRules.Event event,long now,ServerLevel l){
            earlier=last;last=event;count++;mark("event:"+event.name(),now);
            var pause=event==DreadRules.Event.NEAR_MISS?new FalseComfortRules.Pause(NearMissRules.quietAfter(l.random::nextInt),FalseComfortRules.Phase.PEACE):FalseComfortRules.after(event,l.random::nextInt);
            long delay=Math.max(pause.ticks(),3L*DreadRefinementRules.MINUTE+l.random.nextInt(4*DreadRefinementRules.MINUTE+1));
            next=event==DreadRules.Event.NIGHT_PATROL||event==DreadRules.Event.DIM_HUNT?Math.max(next,now+delay):now+delay;phase=pause.phase();calm=phase==FalseComfortRules.Phase.PEACE;
            settleUntil=now+90*DreadRules.SECOND;
            setDirty();
        }
        void mark(String key,long now){history=DreadRefinementRules.add(history,key,now);setDirty();}
        int frequency(String key,long now){return DreadRefinementRules.frequency(history,key,now);}
    }
    private static Ledger ledger(ServerLevel l){
        return l.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Ledger::new,Ledger::load,null),"wty_dread");
    }
    static int detailWeight(ServerLevel l,String key,int base){return DreadRefinementRules.weight(base,ledger(l).frequency(key,l.getGameTime()));}
    static void recordDetail(ServerLevel l,String key){ledger(l).mark(key,l.getGameTime());}
    public static boolean repelRevealAllowed(ServerPlayer p){
        return p.serverLevel().dimension().equals(net.minecraft.world.level.Level.OVERWORLD)&&p.serverLevel().getGameTime()>=ledger(p.serverLevel()).nextPhysical;
    }
    public static boolean opportunisticPhysicalAllowed(ServerPlayer p){return repelRevealAllowed(p)&&PursuerAdaptation.day(p.serverLevel())>=2;}
    static void notePhysical(ServerPlayer p){
        ServerLevel l=p.serverLevel();if(!l.dimension().equals(net.minecraft.world.level.Level.OVERWORLD))return;
        var d=ledger(l);long now=l.getGameTime();
        d.nextPhysical=Math.max(d.nextPhysical,now+DreadRefinementRules.physicalCooldown(l.random::nextInt));
        d.next=Math.max(d.next,now+DreadRefinementRules.afterPhysical(l.random::nextInt));d.setDirty();
    }
    static void finishPhysical(ServerPlayer p,ServerLevel l){
        if(!l.dimension().equals(net.minecraft.world.level.Level.OVERWORLD))return;
        var d=ledger(l);long now=l.getGameTime();
        d.nextPhysical=Math.max(d.nextPhysical,now+DreadRefinementRules.physicalCooldown(l.random::nextInt));
        d.next=Math.max(d.next,now+DreadRefinementRules.afterPhysical(l.random::nextInt));d.setDirty();
    }
    private static boolean voiceInstalled(){return FabricLoader.getInstance().isModLoaded("voicechat");}
    /** Physical priority is independent of the optional voice lock, so real encounters can preempt it. */
    public static boolean voicePhysicalFree(){
        return ManifestationController.free()&&ManifestationController.ambientSlotFree()&&!BlackoutEvents.eventActive();
    }
    public static boolean voiceOpportunityFree(){return voicePhysicalFree()&&!FalseComfort.active()&&!NearMiss.active();}
    static boolean slotFree(){return voiceOpportunityFree()&&(!voiceInstalled()||!UnfinishedEcho.active());}
    static void occupied(ServerLevel l,long now){
        if(now%20!=0)return;
        Ledger d=ledger(l);
        long recovery=now+DreadRules.recoveryDelay();
        if(d.next<recovery){d.next=recovery;d.setDirty();}
    }
    /** Called from Omnipresence only for a valid survival player. True means a real dim hunt started. */
    static boolean tick(ServerPlayer p,int light,int exposure,boolean surface){
        ServerLevel l=p.serverLevel();long now=l.getGameTime();
        if(now%20!=0||exposure>0||light<=0||!slotFree())return false;
        var candidates=l.players().stream().filter(q->q.isAlive()&&!q.isCreative()&&!q.isSpectator()&&!q.isSleeping()).toList();
        if(candidates.isEmpty()||candidates.get((int)Math.floorMod(now/20,candidates.size()))!=p)return false;
        Ledger d=ledger(l);
        if(d.next==0){d.next=now+DreadRules.initialDelay(l.random::nextInt);d.setDirty();return false;}
        if(now<d.next)return false;
        boolean night=NocturnalPresenceRules.night(l.getDayTime());
        boolean dim=light<=Math.min(7,PursuerAdaptation.repelThreshold()-1);
        long day=PursuerAdaptation.day(l);
        // Silence is an outcome in itself. In particular, night never guarantees a manifestation.
        if(day>=2&&FalseComfortRules.skip(night,l.random::nextInt)){
            peace(d,now,l);return false;
        }
        boolean voice=false,reply=false;
        if(day>=2&&voiceInstalled()&&(d.nextVoice==0||now>=d.nextVoice)){
            boolean original=UnfinishedEcho.available(p),reactive=UnfinishedEcho.nearReplyAvailable(p);
            if(d.nextVoice==0&&(original||reactive)){d.nextVoice=now+UnfinishedEchoRules.initialDelay(l.random::nextInt);d.setDirty();}
            else if(d.nextVoice>0){voice=original;reply=reactive;}
        }
        boolean near=false;
        if(day>=2){
            if(d.nextNear==0){d.nextNear=now+6*NearMissRules.MINUTE+l.random.nextInt(9*NearMissRules.MINUTE+1);d.setDirty();}
            else near=now>=d.nextNear;
        }
        DreadRules.Event event=DreadRefinementRules.choose(day,night,dim,voice,light>=8&&SafeHaven.near(p),near,opportunisticPhysicalAllowed(p),d.last,d.earlier,e->d.frequency("event:"+e.name(),now),l.random::nextInt);
        var thread=event==DreadRules.Event.AUDIO||event==DreadRules.Event.TRACE||event==DreadRules.Event.GLIMPSE?DreadContinuity.candidate(p):null;
        boolean success=false;
        if(event!=null)switch(event){
            case AUDIO -> success=audio(p,light,surface,d,thread);
            case TRACE -> success=OtherManifestations.tryTrace(p,thread);
            case GLIMPSE -> success=OtherManifestations.tryGlimpse(p,thread);
            case NIGHT_PATROL -> success=PursuerManifestations.spawnNight(p);
            case DIM_HUNT -> success=PursuerManifestations.spawn(p,!surface);
            case FAMILIAR -> {
                var result=FalseComfort.automatic(p,d.lastAnomaly,d.lastCue,d.earlierCue);
                if(result!=null){d.lastAnomaly=result.kind();d.mark("familiar:"+result.kind().name(),l.getGameTime());if(result.cue()!=null)recordCue(d,result.cue(),l.getGameTime());success=true;}
            }
            case UNFULFILLED -> {
                Cue cue=Omnipresence.playFalseCue(p,false,d.lastCue,d.earlierCue);
                if(cue!=null){recordCue(d,cue,l.getGameTime());success=true;}
            }
            case NEAR_MISS -> {
                // Consume even a failed site search; no new independent event clock.
                d.nextNear=now+NearMissRules.cooldown(l.random::nextInt);d.setDirty();
                var kind=NearMiss.automatic(p,d.lastNear,d.earlierNear,reply);
                if(kind!=null){recordNear(d,kind,l,now);success=true;}
            }
            case VOICE -> {
                // Even an unavailable clip/model consumes the rare voice opportunity.
                d.nextVoice=now+UnfinishedEchoRules.afterAttempt(l.random::nextInt);d.setDirty();
                success=UnfinishedEcho.tryAutomatic(p);
            }
        }
        if(success){d.record(event,now,l);}
        else{
            // Failed placement or intentionally silent opportunity: no fallback cascade.
            d.next=now+(event==null?DreadRules.initialDelay(l.random::nextInt):DreadRules.retryDelay(l.random::nextInt));d.calm=false;d.phase=FalseComfortRules.Phase.WAITING;d.setDirty();
            // Allow the sole day-one event after an intentionally silent interval.
            if(event==null){d.earlier=d.last;d.last=null;}
        }
        return success&&event==DreadRules.Event.DIM_HUNT;
    }
    private static void recordNear(Ledger d,NearMissRules.Kind kind,ServerLevel l,long now){
        d.earlierNear=d.lastNear;d.lastNear=kind;d.nearCount++;d.mark("near:"+kind.name(),now);
        if(kind==NearMissRules.Kind.VOICE_REPLY)d.nextVoice=now+UnfinishedEchoRules.afterAttempt(l.random::nextInt);
        d.setDirty();
    }
    static boolean testNearMiss(ServerPlayer p,NearMissRules.Kind kind){
        if(!p.serverLevel().dimension().equals(net.minecraft.world.level.Level.OVERWORLD)||!slotFree())return false;
        var l=p.serverLevel();var d=ledger(l);long now=l.getGameTime();
        if(!NearMiss.test(p,kind))return false;
        d.nextNear=now+NearMissRules.cooldown(l.random::nextInt);recordNear(d,kind,l,now);d.record(DreadRules.Event.NEAR_MISS,now,l);return true;
    }
    private static void peace(Ledger d,long now,ServerLevel l){
        var pause=FalseComfortRules.quiet(l.random::nextInt);
        d.next=now+pause.ticks();d.phase=pause.phase();d.calm=true;d.quietCount++;d.setDirty();
    }
    private static void recordCue(Ledger d,Cue cue,long now){d.earlierCue=d.lastCue;d.lastCue=cue;d.mark("cue:"+cue.name(),now);}
    static boolean testComfort(ServerPlayer p,FalseComfortRules.Anomaly kind){
        if(!p.serverLevel().dimension().equals(net.minecraft.world.level.Level.OVERWORLD)||!slotFree())return false;
        var l=p.serverLevel();var d=ledger(l);
        var result=FalseComfort.test(p,kind,d.lastCue,d.earlierCue);
        if(result==null)return false;
        d.lastAnomaly=result.kind();d.mark("familiar:"+result.kind().name(),l.getGameTime());if(result.cue()!=null)recordCue(d,result.cue(),l.getGameTime());
        d.record(DreadRules.Event.FAMILIAR,l.getGameTime(),l);return true;
    }
    static boolean testUnfulfilled(ServerPlayer p){
        if(!p.isAlive()||p.isSpectator()||p.isSleeping()||!slotFree()||!p.serverLevel().dimension().equals(net.minecraft.world.level.Level.OVERWORLD))return false;
        var l=p.serverLevel();var d=ledger(l);
        var cue=Omnipresence.playFalseCue(p,false,d.lastCue,d.earlierCue);
        if(cue==null)return false;
        recordCue(d,cue,l.getGameTime());d.record(DreadRules.Event.UNFULFILLED,l.getGameTime(),l);return true;
    }
    static boolean testPeace(ServerPlayer p){
        if(!slotFree()||!p.serverLevel().dimension().equals(net.minecraft.world.level.Level.OVERWORLD))return false;
        var l=p.serverLevel();peace(ledger(l),l.getGameTime(),l);return true;
    }
    private static boolean audio(ServerPlayer p,int light,boolean surface,Ledger d,DreadContinuity.Thread thread){
        var l=p.serverLevel();Cue cue=thread==null?null:Omnipresence.playThreadPulse(p,thread,d.lastCue,d.earlierCue);
        if(cue!=null)DreadContinuity.used(l,thread);
        else cue=Omnipresence.playUncertainPulse(p,light,surface,d.lastCue,d.earlierCue);
        if(cue==null)return false;
        recordCue(d,cue,l.getGameTime());return true;
    }
    static boolean testAudio(ServerPlayer p){
        if(!slotFree()||!p.isAlive()||p.isSpectator())return false;
        var l=p.serverLevel();
        if(!l.dimension().equals(net.minecraft.world.level.Level.OVERWORLD))return false;
        Ledger d=ledger(l);
        if(!audio(p,12,l.canSeeSky(p.blockPosition().above()),d,null))return false;
        // A manual test shares the cooldown; it cannot stack with a queued event.
        d.record(DreadRules.Event.AUDIO,l.getGameTime(),l);
        return true;
    }
    static void noteManual(ServerLevel l,DreadRules.Event event){
        Ledger d=ledger(l);d.record(event,l.getGameTime(),l);
    }
    public static void noteVoiceTest(ServerLevel l){
        Ledger d=ledger(l);long now=l.getGameTime();
        d.nextVoice=now+UnfinishedEchoRules.afterAttempt(l.random::nextInt);d.record(DreadRules.Event.VOICE,now,l);
    }
    static String status(ServerLevel l){
        Ledger d=ledger(l);
        return "DREAD | "+FalseComfortRules.phase(d.phase,l.getGameTime(),d.next,d.settleUntil)+" | next="+Math.max(0,(d.next-l.getGameTime()+19)/20)+"s | events="+d.count+" | last="+d.last+" | cue="+d.lastCue+" | quiet="+d.quietCount+" | familiar="+d.lastAnomaly+" | illusion="+FalseComfort.active()+" | voice next="+Math.max(0,(d.nextVoice-l.getGameTime()+19)/20)+"s | near="+d.nearCount+" | last near="+d.lastNear+" | near next="+Math.max(0,(d.nextNear-l.getGameTime()+19)/20)+"s | camps="+NearMissSites.count(l);
    }
}
