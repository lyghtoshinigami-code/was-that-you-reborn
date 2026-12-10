package wasthatyou.voice;

import java.util.*;

/** Session-only useful recordings. Caller owns synchronization and consent.
 * Audio arrays are immutable shared references, independent of the temporary FIFO. */
final class ImportantSpeech {
    static final int LIMIT = 48, PER_SECTION = 6, MAX_SAMPLES = 16000*120;
    static final long UNUSED_TICKS = 36_000; // 30 minutes of active world time
    private static final int EVIDENCE_LIMIT = 128;
    record Entry(String phrase, LanguageLexicon.Purpose section, short[] pcm,
                 int heard, int used, int aligned, long lastHeard, long lastUsed) {
        long recent() { return Math.max(lastHeard,lastUsed); }
        double value(long now) {
            double freshness=Math.max(0,1-(now-recent())/(double)UNUSED_TICKS);
            return freshness*(1+Math.log1p(Math.min(8,heard))+.6*Math.log1p(Math.min(8,used))
                    + (section==LanguageLexicon.Purpose.OTHER?0:.5) + .04*Math.min(5,aligned));
        }
    }
    private record Evidence(int count,long at) {}
    private final LinkedHashMap<String,Entry> entries=new LinkedHashMap<>();
    private final LinkedHashMap<String,Evidence> evidence=new LinkedHashMap<>();
    // Arrays have identity equality. Weak keys avoid retaining PCM after eviction.
    private final Map<short[],Boolean> observedClips=new WeakHashMap<>();
    private int samples;
    private long promotions,evictions;

    static boolean eligible(String phrase) {
        return LanguageLexicon.eligible(phrase) && LanguageLexicon.safeInput(phrase)
                && Arrays.stream(phrase.split(" ")).allMatch(w -> !GameVoiceWords.word(w).isEmpty());
    }
    int size(){return entries.size();}
    int samples(){return samples;}
    long promotions(){return promotions;}
    long evictions(){return evictions;}
    List<Entry> entries(){return List.copyOf(entries.values());}
    boolean contains(short[] pcm){return entries.values().stream().anyMatch(e->e.pcm()==pcm);}
    short[] exact(String phrase){var e=entries.get(phrase);return e==null?null:e.pcm();}
    private void remove(Entry e,List<short[]> removed) {
        entries.remove(e.phrase()); samples-=e.pcm().length; removed.add(e.pcm());
    }
    List<short[]> expire(long now) {
        var removed=new ArrayList<short[]>();
        for(var e:entries()) if(now<e.recent() || now-e.recent()>=UNUSED_TICKS) {
            remove(e,removed);evictions++;
        }
        evidence.entrySet().removeIf(e->now<e.getValue().at()||now-e.getValue().at()>=UNUSED_TICKS);
        return removed;
    }
    List<short[]> observe(String phrase,LanguageLexicon.Purpose purpose,short[] pcm,int aligned,long now) {
        var removed=expire(now);
        if(purpose==null || !eligible(phrase)||pcm==null||pcm.length<3200||pcm.length>96000||now<0) return removed;
        // Retrying a recognition on the same captured clip is not fresh evidence.
        if(observedClips.putIfAbsent(pcm,Boolean.TRUE)!=null)return removed;
        var old=entries.get(phrase);
        var prior=evidence.remove(phrase);
        int heard=Math.min(100,old!=null?old.heard()+1:prior==null?1:prior.count()+1);
        evidence.put(phrase,new Evidence(heard,now));
        while(evidence.size()>EVIDENCE_LIMIT)evidence.remove(evidence.keySet().iterator().next());
        // A single transcription is not enough to permanently promote a clip.
        if(old==null && heard<2)return removed;
        if(old!=null && old.pcm()==pcm)return removed;
        var selected=old!=null && old.aligned()>aligned?old.pcm():pcm;
        var candidate=new Entry(phrase,purpose,selected,heard,old==null?0:old.used(),
                Math.max(aligned,old==null?0:old.aligned()),now,old==null?-1:old.lastUsed());
        // Plan evictions before mutating the archive. A weak candidate cannot displace
        // a more useful incumbent unless it has a stronger recency-weighted score.
        var survivors=new ArrayList<>(entries());
        if(old!=null)survivors.remove(old);
        var victims=new ArrayList<Entry>();
        int occupied=survivors.stream().mapToInt(e->e.pcm().length).sum();
        var weakest=Comparator.comparingDouble((Entry e)->e.value(now)).thenComparingLong(Entry::recent);
        while(survivors.stream().filter(e->e.section()==purpose).count()>=PER_SECTION
                || survivors.size()>=LIMIT || occupied+candidate.pcm().length>MAX_SAMPLES) {
            boolean sectionFull=survivors.stream().filter(e->e.section()==purpose).count()>=PER_SECTION;
            var victim=survivors.stream().filter(e->!sectionFull||e.section()==purpose).min(weakest).orElse(null);
            if(victim==null || victim.value(now)>candidate.value(now))return removed;
            survivors.remove(victim);victims.add(victim);occupied-=victim.pcm().length;
        }
        if(old!=null)remove(old,removed);else promotions++;
        for(var victim:victims){remove(victim,removed);evictions++;}
        entries.put(phrase,candidate);samples+=candidate.pcm().length;
        removed.removeIf(this::contains);
        return removed;
    }
    void used(short[] pcm,long now) {
        for(var e:entries())if(e.pcm()==pcm)entries.put(e.phrase(),new Entry(e.phrase(),e.section(),e.pcm(),
                e.heard(),Math.min(100,e.used()+1),e.aligned(),e.lastHeard(),now));
    }
    short[] choose(Set<LanguageLexicon.Purpose> purposes,short[] previous,long now,int variation) {
        var ranked=entries.values().stream().filter(e->purposes.contains(e.section())&&e.pcm()!=previous)
                .sorted(Comparator.comparingDouble((Entry e)->e.value(now)).reversed()).limit(3).toList();
        if(ranked.isEmpty())return null;
        return ranked.get(Math.floorMod(variation,ranked.size())).pcm();
    }
    List<short[]> clear() {
        var removed=entries.values().stream().map(Entry::pcm).toList();
        entries.clear();evidence.clear();observedClips.clear();samples=0;promotions=evictions=0;
        return removed;
    }
}
