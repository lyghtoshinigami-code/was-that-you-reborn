package wasthatyou.darkness.events;
import java.nio.file.Files;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;
final class OtherPresenceConfig {
    static int minDistance=15,maxDistance=30,minInterval=2400,maxInterval=7200,peripheralTicks=55,watcherTicks=360,passingTicks=140;
    static boolean logs=true;
    static void load(){
        try{
            var file=FabricLoader.getInstance().getConfigDir().resolve("wty-other-presence.properties");
            Files.createDirectories(file.getParent());
            if(!Files.exists(file))Files.writeString(file,"minDistance=15\nmaxDistance=30\nminIntervalTicks=2400\nmaxIntervalTicks=7200\nperipheralTicks=55\nwatcherTicks=360\npassingTicks=140\nlogs=true\n");
            var p=new Properties();try(var r=Files.newBufferedReader(file)){p.load(r);}
            minDistance=read(p,"minDistance",15,10,48);maxDistance=read(p,"maxDistance",30,minDistance,64);
            minInterval=read(p,"minIntervalTicks",2400,200,72000);maxInterval=read(p,"maxIntervalTicks",7200,minInterval,144000);
            peripheralTicks=read(p,"peripheralTicks",55,15,200);watcherTicks=read(p,"watcherTicks",360,60,1200);passingTicks=read(p,"passingTicks",140,40,400);
            logs=Boolean.parseBoolean(p.getProperty("logs","true"));
        }catch(Exception ex){System.err.println("[WTY PRESENCE] config: "+ex.getMessage());}
    }
    private static int read(Properties p,String k,int d,int min,int max){try{return Math.max(min,Math.min(max,Integer.parseInt(p.getProperty(k,""+d))));}catch(NumberFormatException ex){return Math.max(min,Math.min(max,d));}}
    static void log(String msg){if(logs)System.out.println("[WTY PRESENCE] "+msg);}
}
