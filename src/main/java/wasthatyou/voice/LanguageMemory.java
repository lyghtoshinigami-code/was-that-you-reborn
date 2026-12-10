package wasthatyou.voice;

import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/** World-local, owner-specific data. Never stores PCM, audio paths or full transcripts. */
final class LanguageMemory extends SavedData {
    final LanguageLexicon lexicon = new LanguageLexicon();
    private boolean readOnly;
    static LanguageMemory get(ServerPlayer player) {
        return player.getServer().overworld().getDataStorage().computeIfAbsent(
                new Factory<>(LanguageMemory::new, LanguageMemory::load, null),
                "wty_language_" + player.getUUID());
    }
    void observe(String text, LanguageLexicon.Context context) {
        if (readOnly) return;
        long before = lexicon.observationClock();
        lexicon.observe(text, context);
        if (lexicon.observationClock() != before) setDirty();
    }
    void markUsed(String phrase) {
        if(!readOnly && lexicon.markUsed(phrase))setDirty();
    }
    boolean applyStudy(SemanticStudy.Candidate candidate, SemanticStudy.Answer answer) {
        if (readOnly || !lexicon.applyStudy(candidate,answer)) return false;
        setDirty(); return true;
    }
    boolean applyContextStudy(ContextualKnowledge.Candidate candidate, SemanticStudy.Answer answer) {
        if(readOnly || !lexicon.contextual.apply(lexicon,candidate,answer))return false;
        setDirty();return true;
    }
    boolean erase() {
        if (readOnly) return false;
        lexicon.clear(); setDirty(); return true;
    }
    static LanguageMemory load(CompoundTag tag, HolderLookup.Provider provider) {
        var result = new LanguageMemory();
        int version = tag.getInt("version");
        if (version != 1 && version != 2) { result.readOnly = true; return result; }
        boolean migrate = version == 1;
        result.lexicon.restoreClock(tag.getLong("observations"));
        var rows = tag.getList("entries", Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(rows.size(), LanguageLexicon.LIMIT); i++) {
            var row = rows.getCompound(i);
            int count = row.getInt("count");
            if (count < 1 || count > 100000) continue;
            var purposes = new EnumMap<LanguageLexicon.Purpose,Integer>(LanguageLexicon.Purpose.class);
            var contexts = new EnumMap<LanguageLexicon.Context,Integer>(LanguageLexicon.Context.class);
            for (var p : LanguageLexicon.Purpose.values()) {
                int n = row.getCompound("purposes").getInt(p.name());
                if (n > 0 && n <= count) purposes.put(p,n);
            }
            for (var c : LanguageLexicon.Context.values()) {
                int n = row.getCompound("contexts").getInt(c.name());
                if (n > 0 && n <= count) contexts.put(c,n);
            }
            if (migrate) {
                // V1 mixed utterance intent into word counts; retain frequency and context only.
                purposes.clear();
                String expression = row.getString("expression");
                purposes.put(expression.contains(" ") ? LanguageLexicon.Purpose.OTHER
                        : LanguageLexicon.lexicalPurpose(expression),count);
            }
            result.lexicon.restore(new LanguageLexicon.Entry(row.getString("expression"),count,
                    Map.copyOf(purposes), Map.copyOf(contexts)));
            if(row.contains("lastObserved",Tag.TAG_LONG))
                result.lexicon.restoreLastObserved(row.getString("expression"),row.getLong("lastObserved"));
            if (!migrate && row.contains("semantic",Tag.TAG_COMPOUND)) {
                var m = row.getCompound("semantic");
                try { result.lexicon.restoreMeaning(row.getString("expression"),new SemanticStudy.Hypothesis(
                        m.getString("meaning"),LanguageLexicon.Purpose.valueOf(m.getString("purpose")),
                        m.getInt("observations"),m.getInt("agreements"),m.getInt("revisions"))); }
                catch (IllegalArgumentException ignored) { }
            }
        }
        var senses=tag.getList("contextual",Tag.TAG_COMPOUND);
        for(int i=0;i<Math.min(senses.size(),ContextualKnowledge.LIMIT);i++){
            var row=senses.getCompound(i);
            try{
                result.lexicon.contextual.restore(result.lexicon,
                    new ContextualKnowledge.Key(row.getString("word"),row.getString("example")),
                    new SemanticStudy.Hypothesis(row.getString("meaning"),
                        LanguageLexicon.Purpose.valueOf(row.getString("purpose")),
                        row.getInt("observations"),row.getInt("agreements"),row.getInt("revisions")));
            }catch(IllegalArgumentException ignored){}
        }
        if (migrate) result.setDirty();
        return result;
    }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putInt("version",2);
        tag.putLong("observations",lexicon.observationClock());
        var rows = new ListTag();
        for (var entry : lexicon.entries()) {
            var row = new CompoundTag(); row.putString("expression",entry.expression()); row.putInt("count",entry.count());
            row.putLong("lastObserved",lexicon.lastObserved(entry.expression()));
            var purposes = new CompoundTag(); entry.purposes().forEach((p,n) -> purposes.putInt(p.name(),n));
            var contexts = new CompoundTag(); entry.contexts().forEach((c,n) -> contexts.putInt(c.name(),n));
            row.put("purposes",purposes); row.put("contexts",contexts);
            var hypothesis = lexicon.meaning(entry.expression());
            if (hypothesis != null) {
                var m = new CompoundTag(); m.putString("meaning",hypothesis.gloss()); m.putString("purpose",hypothesis.purpose().name());
                m.putInt("observations",hypothesis.observations()); m.putInt("agreements",hypothesis.agreements());
                m.putInt("revisions",hypothesis.revisions()); row.put("semantic",m);
            }
            rows.add(row);
        }
        tag.put("entries",rows);
        var senses=new ListTag();
        for(var s:lexicon.contextual.all()){
            var row=new CompoundTag();var h=s.hypothesis();
            row.putString("word",s.key().word());row.putString("example",s.key().example());
            row.putString("meaning",h.gloss());row.putString("purpose",h.purpose().name());
            row.putInt("observations",h.observations());row.putInt("agreements",h.agreements());
            row.putInt("revisions",h.revisions());senses.add(row);
        }
        tag.put("contextual",senses);
        return tag;
    }
}
