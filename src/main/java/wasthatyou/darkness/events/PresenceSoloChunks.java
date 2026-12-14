package wasthatyou.darkness.events;
import java.util.Comparator;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/** A single moving ticket for the solo experiment. Never modifies persistent force-load flags. */
final class PresenceSoloChunks {
    private static final TicketType<ChunkPos> TYPE=TicketType.create("wty_solo",Comparator.comparingLong(p->p.toLong()),100);
    private static final int RADIUS=3;
    private static ServerLevel level;
    private static ChunkPos center;
    private PresenceSoloChunks(){}
    static void tick(){
        var body=ManifestationController.soloBody();
        if(body==null||!(body.level() instanceof ServerLevel current)){clear();return;}
        var next=body.chunkPosition();
        if(level!=current||!next.equals(center)){
            clear();level=current;center=next;
        }
        level.getChunkSource().addRegionTicket(TYPE,center,RADIUS,center);
    }
    static void clear(){
        if(level!=null&&center!=null)level.getChunkSource().removeRegionTicket(TYPE,center,RADIUS,center);
        level=null;center=null;
    }
}
