package wasthatyou.voice;

import java.util.*;

/** Text-only construction and structural/semantic checks. Not an unrestricted grammar parser. */
final class LanguageGenerator {
    private LanguageGenerator() {}
    enum Rejection { NONE, INVALID, TOO_LONG, WRONG_TOPIC, UNGROUNDED_ASSERTION, NOT_EQUIVALENT }
    record Evaluation(String text, Rejection rejection) { boolean accepted(){return rejection==Rejection.NONE;} }
    static List<String> candidates(VoiceMind.Frame frame) {
        var lines=new LinkedHashSet<>(VoiceMind.realize(frame));
        if(!frame.valid())return List.copyOf(lines);
        var t=frame.topic();
        if(t==null)return List.copyOf(lines);
        // Combine clauses and subject agreement only for uncertainty/clarification.
        if(frame.goal()==VoiceMind.Goal.QUESTION) {
            for(String verb:List.of("entender","compreender","saber mais"))
                for(String modal:List.of("Preciso","Quero"))
                    lines.add(modal+" "+verb+" "+(verb.equals("saber mais")?t.about(): "melhor "+t.definite())+".");
        } else if(frame.understanding().certainty()==NativeDialogue.Certainty.TENTATIVE) {
            for(String hedge:List.of("Ainda","Por enquanto"))
                lines.add(hedge+" não tenho certeza "+t.about()+".");
        }
        return List.copyOf(lines);
    }
    static Evaluation evaluate(VoiceMind.Frame frame,String candidate,List<String> allowed) {
        if(candidate==null||!LanguageLexicon.validObservation(candidate))
            return new Evaluation("",Rejection.INVALID);
        if(VoiceMind.tokens(candidate).size()>16)return new Evaluation(candidate,Rejection.TOO_LONG);
        // Membership in a bounded frame-specific construction is the provenance
        // check; lexical similarity by itself cannot establish semantic equivalence.
        if(!allowed.contains(candidate))return new Evaluation(candidate,Rejection.NOT_EQUIVALENT);
        if(frame.topic()!=null && (frame.goal()==VoiceMind.Goal.QUESTION || frame.understanding().purpose()==LanguageLexicon.Purpose.DISCOVERY
                || frame.understanding().certainty()==NativeDialogue.Certainty.TENTATIVE) &&
                !VoiceMind.tokens(candidate).contains(frame.topic().surface()))
            return new Evaluation(candidate,Rejection.WRONG_TOPIC);
        if(frame.understanding().certainty()==NativeDialogue.Certainty.TENTATIVE &&
                !Set.of(VoiceMind.Goal.QUESTION,VoiceMind.Goal.GREET,VoiceMind.Goal.FAREWELL,VoiceMind.Goal.RESPECT_REFUSAL).contains(frame.goal()) &&
                !candidate.toLowerCase(Locale.ROOT).matches(".*(?:dúvida|certeza|preciso saber).*"))
            return new Evaluation(candidate,Rejection.UNGROUNDED_ASSERTION);
        return new Evaluation(candidate,Rejection.NONE);
    }
    static List<String> validated(VoiceMind.Frame frame) {
        var options=candidates(frame);
        return options.stream().filter(s->evaluate(frame,s,options).accepted()).toList();
    }
}
