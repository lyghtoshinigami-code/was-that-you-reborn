package wasthatyou.darkness;

import java.nio.file.Files;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

final class DarknessBalanceConfig {
    private DarknessBalanceConfig(){}
    static DarknessDomain.Balance load(){
        var defaults=DarknessDomain.DEFAULT;
        var file=FabricLoader.getInstance().getConfigDir().resolve("wty-darkness-balance.properties");
        try{
            Files.createDirectories(file.getParent());
            if(!Files.exists(file))Files.writeString(file,
                    "# Light bands, recovery per tick, and adaptation in elapsed world days. Restart world to apply.\n"+
                    "closeMax=3\nperipheralMax=7\ndistantMax=11\n"+
                    "slowRecovery=1\nfastRecovery=4\nsafeRecovery=40\nsolarClearMin=12\n"+
                    "adaptDayOne=3\nadaptDayTwo=7\ncooldownMin=300\ncooldownMax=600\n");
            Properties p=new Properties();
            try(var reader=Files.newBufferedReader(file)){p.load(reader);}
            return new DarknessDomain.Balance(
                read(p,"closeMax",defaults.closeMax()),read(p,"peripheralMax",defaults.peripheralMax()),
                read(p,"distantMax",defaults.distantMax()),read(p,"slowRecovery",defaults.slowRecovery()),
                read(p,"fastRecovery",defaults.fastRecovery()),read(p,"safeRecovery",defaults.safeRecovery()),
                read(p,"solarClearMin",defaults.solarClearMin()),read(p,"adaptDayOne",defaults.adaptDayOne()),
                read(p,"adaptDayTwo",defaults.adaptDayTwo()),read(p,"cooldownMin",defaults.cooldownMin()),
                read(p,"cooldownMax",defaults.cooldownMax()));
        }catch(Exception ex){
            System.err.println("[WTY DARKNESS] Invalid balance config; using defaults: "+ex.getMessage());
            return defaults;
        }
    }
    private static int read(Properties p,String key,int fallback){
        return Integer.parseInt(p.getProperty(key,Integer.toString(fallback)).strip());
    }
}
