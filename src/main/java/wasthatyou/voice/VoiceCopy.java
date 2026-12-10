package wasthatyou.voice;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** VoiceCopy boundary. Existing validated private montage engine and consent checks are unchanged. */
final class VoiceCopy {
    private VoiceCopy() {}
    static int test(ServerPlayer player, Vec3 origin, NativeGrammar.Intent intent, boolean underground) {
        return VoiceEcho.nativeExpression(player,origin,intent,underground);
    }
}
