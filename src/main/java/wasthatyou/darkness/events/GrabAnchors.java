package wasthatyou.darkness.events;

import java.io.*;
import java.util.*;
import net.minecraft.world.phys.Vec3;

/** Samples of the rigid rig, in blocks, indexed by server animation tick. */
final class GrabAnchors {
    private static final Map<Integer,Vec3[][]> DATA=new HashMap<>();
    static {
        try(var in=GrabAnchors.class.getResourceAsStream("/assets/was-that-you/pursuer/grab-anchors.csv")){
            if(in!=null)try(var reader=new BufferedReader(new InputStreamReader(in,java.nio.charset.StandardCharsets.UTF_8))){
                for(String line;(line=reader.readLine())!=null;){
                    String[] f=line.split(",");
                    int id=PursuerAnimationCatalog.id(f[0]),tick=Integer.parseInt(f[1]);
                    var row=DATA.computeIfAbsent(id,k->new Vec3[PursuerAnimationCatalog.ticks(k)+1][4])[tick];
                    for(int i=0;i<4;i++)row[i]=new Vec3(Double.parseDouble(f[2+i*3]),Double.parseDouble(f[3+i*3]),Double.parseDouble(f[4+i*3]));
                }
            }
        }catch(Exception ex){DATA.clear();System.err.println("[WTY] grab anchors "+ex);}
    }
    // Blockbench faces -Z, the entity at body yaw zero faces +Z.
    // Both horizontal axes must rotate by 180 degrees.
    static Vec3 worldLocal(Vec3 p){return new Vec3(-p.x,p.y,-p.z);}
    static boolean ready(){
        return DATA.containsKey(PostGrab.HIGH)&&DATA.containsKey(PostGrab.RELEASE);
    }
    static Vec3 at(int id,int tick,int part){
        var rows=DATA.get(id);
        return rows==null?Vec3.ZERO:rows[Math.max(0,Math.min(tick,rows.length-1))][part];
    }
}
