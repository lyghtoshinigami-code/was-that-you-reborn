package wasthatyou.darkness.events;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

public final class ManifestationParticles {
    public static final SimpleParticleType SHADOW_MIST=register("shadow_mist"), VOID_ASH=register("void_ash"),
        SHADOW_TENDRIL=register("shadow_tendril"), CONTACT_DUST=register("contact_dust");
    private static SimpleParticleType register(String id){
        return Registry.register(BuiltInRegistries.PARTICLE_TYPE,ResourceLocation.fromNamespaceAndPath("was-that-you",id),FabricParticleTypes.simple());
    }
    public static void initialize(){}
    private ManifestationParticles(){}
}
