package wasthatyou.darkness.events;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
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
        long next, count,nextVoice,settleUntil,quietCount;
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
            return d;
        }
        @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider lookup){
            t.putLong("Next",next);t.putLong("Count",count);t.putBoolean("Calm",calm);t.putLong("NextVoice",nextVoice);
            t.putLong("QuietCount",quietCount);t.putLong("SettleUntil",settleUntil);t.putString("Phase",phase.name());
            if(lastAnomaly!=null)t.putString("LastAnomaly",lastAnomaly.name());
            if(last!=null)t.putString("Last",last.name());
            if(earlier!=null)t.putString("Earlier",earlier.name());
            if(lastCue!=null)t.putString("LastCue",lastCue.name());
            if(earlierCue!=null)t.putString("EarlierCue",earlierCue.name());
            return t;
        }
        void record(DreadRules.Event event,long now,ServerLevel l){
            earlier=last;last=event;count++;
            var pause=FalseComfortRules.after(event,l.random::nextInt);
            next=now+pause.ticks();phase=pause.phase();calm=phase==FalseComfortRules.Phase.PEACE;
            settleUntil=now+90*DreadRules.SECOND;
            setDirty();
        }
    }
    private static Ledger ledger(ServerLevel l){
        return l.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Ledger::new,Ledger::load,null),"wty_dread");
    }
    private static boolean voiceInstalled(){return FabricLoader.getInstance().isModLoaded("voicechat");}
    /** Physical priority is independent of the optional voice lock, so real encounters can preempt it. */
    public static boolean voicePhysicalFree(){
        return ManifestationController.free()&&ManifestationController.ambientSlotFree()&&!BlackoutEvents.eventActive();
    }
    public static boolean voiceOpportunityFree(){return voicePhysicalFree()&&!FalseComfort.active();}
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
        boolean voice=false;
        if(day>=2&&voiceInstalled()&&(d.nextVoice==0||now>=d.nextVoice)&&UnfinishedEcho.available(p)){
            if(d.nextVoice==0){d.nextVoice=now+UnfinishedEchoRules.initialDelay(l.random::nextInt);d.setDirty();}
            else voice=true;
        }
        DreadRules.Event event=DreadRules.choose(day,night,dim,voice,light>=8&&SafeHaven.near(p),true,d.last,d.earlier,l.random::nextInt);
        boolean success=false;
        if(event!=null)switch(event){
            case AUDIO -> success=audio(p,light,surface,d);
            case TRACE -> success=OtherManifestations.tryTrace(p);
            case GLIMPSE -> success=OtherManifestations.tryGlimpse(p);
            case NIGHT_PATROL -> success=PursuerManifestations.spawnNight(p);
            case DIM_HUNT -> success=PursuerManifestations.spawn(p,!surface);
            case FAMILIAR -> {
                var result=FalseComfort.automatic(p,d.lastAnomaly,d.lastCue,d.earlierCue);
                if(result!=null){d.lastAnomaly=result.kind();if(result.cue()!=null)recordCue(d,result.cue());success=true;}
            }
            case UNFULFILLED -> {
                Cue cue=Omnipresence.playFalseCue(p,false,d.lastCue,d.earlierCue);
                if(cue!=null){recordCue(d,cue);success=true;}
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
    private static void peace(Ledger d,long now,ServerLevel l){
        var pause=FalseComfortRules.quiet(l.random::nextInt);
        d.next=now+pause.ticks();d.phase=pause.phase();d.calm=true;d.quietCount++;d.setDirty();
    }
    private static void recordCue(Ledger d,Cue cue){d.earlierCue=d.lastCue;d.lastCue=cue;d.setDirty();}
    static boolean testComfort(ServerPlayer p,FalseComfortRules.Anomaly kind){
        if(!p.serverLevel().dimension().equals(net.minecraft.world.level.Level.OVERWORLD)||!slotFree())return false;
        var l=p.serverLevel();var d=ledger(l);
        var result=FalseComfort.test(p,kind,d.lastCue,d.earlierCue);
        if(result==null)return false;
        d.lastAnomaly=result.kind();if(result.cue()!=null)recordCue(d,result.cue());
        d.record(DreadRules.Event.FAMILIAR,l.getGameTime(),l);return true;
    }
    static boolean testUnfulfilled(ServerPlayer p){
        if(!p.isAlive()||p.isSpectator()||p.isSleeping()||!slotFree()||!p.serverLevel().dimension().equals(net.minecraft.world.level.Level.OVERWORLD))return false;
        var l=p.serverLevel();var d=ledger(l);
        var cue=Omnipresence.playFalseCue(p,false,d.lastCue,d.earlierCue);
        if(cue==null)return false;
        recordCue(d,cue);d.record(DreadRules.Event.UNFULFILLED,l.getGameTime(),l);return true;
    }
    static boolean testPeace(ServerPlayer p){
        if(!slotFree()||!p.serverLevel().dimension().equals(net.minecraft.world.level.Level.OVERWORLD))return false;
        var l=p.serverLevel();peace(ledger(l),l.getGameTime(),l);return true;
    }
    private static boolean audio(ServerPlayer p,int light,boolean surface,Ledger d){
        Cue cue=Omnipresence.playUncertainPulse(p,light,surface,d.lastCue,d.earlierCue);
        if(cue==null)return false;
        recordCue(d,cue);return true;
    }
    static boolean testAudio(ServerPlayer p){
        if(!slotFree()||!p.isAlive()||p.isSpectator())return false;
        var l=p.serverLevel();
        if(!l.dimension().equals(net.minecraft.world.level.Level.OVERWORLD))return false;
        Ledger d=ledger(l);
        if(!audio(p,12,l.canSeeSky(p.blockPosition().above()),d))return false;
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
        return "DREAD | "+FalseComfortRules.phase(d.phase,l.getGameTime(),d.next,d.settleUntil)+" | next="+Math.max(0,(d.next-l.getGameTime()+19)/20)+"s | events="+d.count+" | last="+d.last+" | cue="+d.lastCue+" | quiet="+d.quietCount+" | familiar="+d.lastAnomaly+" | illusion="+FalseComfort.active()+" | voice next="+Math.max(0,(d.nextVoice-l.getGameTime()+19)/20)+"s";
    }
}
