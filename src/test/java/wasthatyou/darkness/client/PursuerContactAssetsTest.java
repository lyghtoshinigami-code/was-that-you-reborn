package wasthatyou.darkness.client;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.loading.json.raw.Model;
import software.bernie.geckolib.loading.json.typeadapter.KeyFramesAdapter;
import software.bernie.geckolib.loading.object.BakedAnimations;
import software.bernie.geckolib.loading.object.BakedModelFactory;
import software.bernie.geckolib.loading.object.GeometryTree;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class PursuerContactAssetsTest {
    @Test void installedV10() throws IOException {
        Path root = Path.of("src/main/resources/assets/was-that-you");
        assumeTrue(Files.exists(root.resolve("pursuer/v10_animation.marker")), "External V10 package not installed");
        verify(Files.readString(root.resolve("geo/entity/pursuer_v9.geo.json")),
                Files.readString(root.resolve("animations/entity/pursuer_v9.animation.json")),
                List.of("left_hand","right_hand"), List.of("stumble","predatory_turn","sudden_stop"));
    }

    @Test void bakedGeckoKeyframesUseTicks() {
        verify("""
            {"format_version":"1.12.0","minecraft:geometry":[{"description":{
            "identifier":"geometry.test","texture_width":64,"texture_height":64},
            "bones":[{"name":"left_upper_arm","pivot":[0,30,0]},
            {"name":"left_forearm","parent":"left_upper_arm","pivot":[8,17,0]},
            {"name":"left_hand","parent":"left_forearm","pivot":[0,4,0],
             "cubes":[{"origin":[-2,3,0],"size":[4,2,4],"uv":[0,0]}]},
            {"name":"left_digit","parent":"left_hand","pivot":[0,4,4]}]}]}
            """, """
            {"animations":{"animation.pursuer.stumble":{"animation_length":1.36,
             "bones":{"left_upper_arm":{"position":{"0":[0,10,0],"0.6":[0,0,0],"1.36":[0,10,0]}}}}}}
            """, List.of("left_hand"), List.of("stumble"));
    }

    private static void verify(String geometry, String animations, List<String> names, List<String> clips) {
        var gson = KeyFramesAdapter.GEO_GSON;
        var model = BakedModelFactory.DEFAULT_FACTORY.constructGeoModel(GeometryTree.fromModel(gson.fromJson(geometry, Model.class)));
        var library = gson.fromJson(JsonParser.parseString(animations).getAsJsonObject().get("animations"), BakedAnimations.class);
        for (String clip : clips) {
            var animation = library.getAnimation("animation.pursuer."+clip);
            assertNotNull(animation, clip);
            boolean enabled = false;
            for (String name : names) {
                var rig = new PursuerArmRig(model.getBone(name).orElseThrow());
                assertTrue(rig.valid(), name);
                assertFalse(rig.fingers.isEmpty(), name);
                rig.chain.forEach(GeoBone::saveInitialSnapshot);
                var window = PursuerContactWindow.measure(animation, rig.chain, rig.center, rig.normal);
                System.out.println(clip + " " + name + " " + window);
                if (window == null) continue;
                assertTrue(window.end() <= animation.length());
                if (names.size() == 1) assertTrue(window.contains(12));
                enabled |= window.end() > window.start();
            }
            assertTrue(enabled, "No measurable contact window for " + clip);
        }
    }
}
