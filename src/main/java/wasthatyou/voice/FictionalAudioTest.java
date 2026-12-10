package wasthatyou.voice;

import java.util.*;

/** Only the synthetic eSpeak diagnostic calls this helper. No microphone or repertoire access. */
final class FictionalAudioTest {
    static final int MAX_SAMPLES=48000*6;
    private static final int GAP=960;
    private FictionalAudioTest(){}
    static List<String> words(String input){
        if(input==null||input.length()>120||!LanguageLexicon.validObservation(input)
                ||!input.matches("[\\p{L} ,.!?'-]+"))return List.of();
        var tokens=VoiceMind.tokens(input);
        return tokens.size()>=1&&tokens.size()<=8?List.copyOf(tokens):List.of();
    }
    static short[] join(List<short[]> synthetic){
        if(synthetic.isEmpty()||synthetic.size()>8)return new short[0];
        int total=GAP*(synthetic.size()-1);
        for(var part:synthetic){
            if(part==null||part.length==0||part.length>MAX_SAMPLES-total)return new short[0];
            total+=part.length;
        }
        int padded=(total+959)/960*960;
        if(padded>MAX_SAMPLES)return new short[0];
        short[] result=new short[padded];int offset=0;
        for(var part:synthetic){
            System.arraycopy(part,0,result,offset,part.length);
            offset+=part.length+GAP;
        }
        return result;
    }
}
