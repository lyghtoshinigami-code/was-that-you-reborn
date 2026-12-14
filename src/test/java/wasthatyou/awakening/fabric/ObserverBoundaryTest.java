package wasthatyou.awakening.fabric;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.spi.ToolProvider;
import org.junit.jupiter.api.Test;
import wasthatyou.awakening.ObserverRuntime;
import static org.junit.jupiter.api.Assertions.*;

/** Inspect compiled call sites without loading a Minecraft world or starting the mixin transformer. */
class ObserverBoundaryTest {
    private static Path classes() throws Exception {
        return Path.of(ObserverRuntime.class.getProtectionDomain().getCodeSource().getLocation().toURI())
            .resolve("wasthatyou");
    }

    private static String code(Path... files) {
        var output = new StringWriter();
        var writer = new PrintWriter(output);
        var args = new java.util.ArrayList<>(java.util.List.of("-p", "-c"));
        for (var file : files) args.add(file.toString());
        int status = ToolProvider.findFirst("javap").orElseThrow().run(writer, writer, args.toArray(String[]::new));
        assertEquals(0, status, output::toString);
        return output.toString();
    }

    @Test void gameCallsAreLimitedToLifecycleMetadataAcceptedSampleAndAdministrativeReplies() throws Exception {
        String bridge;
        try (var files = Files.walk(classes().resolve("awakening"))) {
            bridge = code(files.filter(p -> p.toString().endsWith(".class")).toArray(Path[]::new));
        }
        var calls = new HashSet<String>();
        var methods = Pattern.compile("Method net/minecraft/([^:]+):").matcher(bridge);
        while (methods.find()) calls.add(methods.group(1));
        assertEquals(Set.of("server/MinecraftServer.getWorldPath", "server/MinecraftServer.levelKeys",
            "server/MinecraftServer.isSameThread", "server/level/ServerLevel.getServer",
            "server/level/ServerLevel.dimensionType", "server/level/ServerLevel.getDayTime",
            "server/level/ServerLevel.getSkyDarken", "world/level/dimension/DimensionType.hasSkyLight",
            "world/level/dimension/DimensionType.hasFixedTime",
            "server/level/ServerLevel.dimension", "resources/ResourceKey.location", "resources/ResourceLocation.toString",
            "commands/CommandSourceStack.getServer", "commands/CommandSourceStack.hasPermission",
            "commands/CommandSourceStack.sendSuccess", "network/chat/Component.literal"), calls);
        var mind = classes().resolve("mind");
        String flow = bridge + code(mind.resolve("foundation/SoundObserver.class"),
            mind.resolve("reasoning/NaturalContext.class"), mind.resolve("reasoning/ShadowPlanner.class"),
            mind.resolve("reasoning/Reflection.class"), mind.resolve("knowledge/EpisodicMemory.class"),
            mind.resolve("tools/Manifestation.class"));
        for (String forbidden : Set.of("java/util/Random", "java/util/random/", "java/nio/file/Files",
                "java/io/", "java/net/", "java/lang/Thread.sleep", "java/util/concurrent/Future",
                "wasthatyou/voice/", "wasthatyou/darkness/", "mind/ports/", "mind/foundation/Simulation",
                "mind/foundation/ActionArbiter", "ToolRegistry.submit", "ToolRegistry.registerSimulation",
                "mind/tools/ActionRequest")) assertFalse(flow.contains(forbidden), forbidden);
    }

    @Test void onlyAcceptedPhysicalSamplesReachTheBridge() throws Exception {
        var events = classes().resolve("darkness/events");
        var hearing = code(events.resolve("ListeningEntity.class"));
        int plain = hearing.indexOf("void hear(");
        int physical = hearing.indexOf("void hearWorldSound(");
        int common = hearing.indexOf("private void hear(");
        assertTrue(plain > 0 && physical > plain && common > physical);
        assertTrue(hearing.substring(plain, physical).contains("iconst_0"));
        assertTrue(hearing.substring(physical, common).contains("iconst_1"));
        int gate = hearing.indexOf("PursuerTargetMemory.observe:", common);
        int bridge = hearing.indexOf("MindInitializer.acceptedSound:");
        assertTrue(gate > common && bridge > gate);
        assertTrue(hearing.substring(gate, bridge).contains("return"));
        assertEquals(bridge, hearing.lastIndexOf("MindInitializer.acceptedSound:"));
        int footsteps = hearing.indexOf("PursuerSensors.walkingSound:");
        assertTrue(footsteps > 0 && hearing.indexOf("Method hearWorldSound:") > footsteps);
        var dispatch = code(events.resolve("BlackoutEvents.class"));
        int voice = dispatch.indexOf("EncounterVoiceActivity.consumeVolume:");
        int physicalCall = dispatch.indexOf("ListeningEntity.hearWorldSound:");
        assertTrue(physicalCall > 0 && physicalCall < voice);
        assertEquals(physicalCall, dispatch.lastIndexOf("ListeningEntity.hearWorldSound:"));
        assertTrue(dispatch.indexOf("ListeningEntity.hear:", voice) > voice);
        assertFalse(dispatch.contains("MindInitializer.acceptedSound:"));
    }
}
