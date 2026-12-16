import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import jdk.jfr.consumer.RecordingFile;

/** Summarize JFR samples attributed to the body, excluding world creation and the test driver. */
public class PursuerProfile {
    private static final String ROOT="wasthatyou.darkness.";
    private static final Map<String,Long> methods=new HashMap<>(), allocated=new HashMap<>();
    private static void print(Map<String,Long> map){
        map.entrySet().stream().sorted(Map.Entry.<String,Long>comparingByValue(Comparator.reverseOrder()))
                .limit(10).forEach(e->System.out.println(e.getKey()+" "+e.getValue()));
    }
    public static void main(String[] args) throws Exception {
        long samples=0, weight=0, collections=0, pauses=0, longest=0;
        try(var recording=new RecordingFile(Path.of(args[0]))){
            while(recording.hasMoreEvents()){
                var event=recording.readEvent();
                String type=event.getEventType().getName();
                if(type.equals("jdk.GarbageCollection")){
                    collections++;
                    pauses+=event.getDuration("sumOfPauses").toNanos();
                    longest=Math.max(longest,event.getDuration("longestPause").toNanos());
                }
                boolean cpu=type.equals("jdk.ExecutionSample");
                if(!cpu&&!type.equals("jdk.ObjectAllocationSample"))continue;
                if(event.getStackTrace()==null)continue;
                String first=null;
                boolean inTick=false;
                for(var frame:event.getStackTrace().getFrames()){
                    var method=frame.getMethod();
                    String name=method.getType().getName();
                    if(!name.startsWith(ROOT))continue;
                    if(first==null)first=name.substring(ROOT.length())+"."+method.getName();
                    if(name.equals(ROOT+"events.ListeningEntity")&&method.getName().equals("tick")){
                        inTick=true;
                        break;
                    }
                }
                if(!inTick)continue;
                if(cpu){
                    samples++;
                    methods.merge(first,1L,Long::sum);
                }else{
                    long bytes=event.getLong("weight");
                    weight+=bytes;
                    allocated.merge(event.getClass("objectClass").getName(),bytes,Long::sum);
                }
            }
        }
        System.out.println("Execution samples with ListeningEntity.tick = "+samples);
        print(methods);
        System.out.println("Estimated allocation weight in tick (bytes) = "+weight);
        print(allocated);
        System.out.println("Whole JVM collections = "+collections+", total pause ms = "+pauses/1e6+", max ms = "+longest/1e6);
    }
}
