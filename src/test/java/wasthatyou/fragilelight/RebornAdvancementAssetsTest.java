package wasthatyou.fragilelight;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RebornAdvancementAssetsTest {
    private static final String NS="was-that-you";
    private static final String[] IDS={"a_little_warmer","adaptation","another_morning","before_nightfall","not_a_sound","not_yet","powerless","root","safe_for_now","something_is_wrong","too_late","under_the_weather"};
    private InputStream resource(String path){
        var in=getClass().getClassLoader().getResourceAsStream(path);
        assertNotNull(in,path);
        return in;
    }
    private JsonObject json(String path)throws Exception{
        try(var reader=new InputStreamReader(resource(path),StandardCharsets.UTF_8)){
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }
    @Test void everyIconAndTranslationResolves()throws Exception{
        var en=json("assets/"+NS+"/lang/en_us.json");
        var pt=json("assets/"+NS+"/lang/pt_br.json");
        var atlas=json("assets/minecraft/atlases/blocks.json").getAsJsonArray("sources");
        for(String id:IDS){
            var a=json("data/"+NS+"/advancement/reborn/"+id+".json");
            var display=a.getAsJsonObject("display");
            assertEquals(NS+":icon_"+id,display.getAsJsonObject("icon").get("id").getAsString());
            assertTrue(a.getAsJsonObject("criteria").has("event"),id);
            if(a.has("parent")){
                String parent=a.get("parent").getAsString();
                assertTrue(parent.startsWith(NS+":reborn/"),parent);
                json("data/"+NS+"/advancement/reborn/"+parent.substring((NS+":reborn/").length())+".json");
            }
            for(String key:new String[]{"title","description"}){
                String translation=display.getAsJsonObject(key).get("translate").getAsString();
                assertTrue(en.has(translation),translation);
                assertTrue(pt.has(translation),translation);
            }
            assertTrue(en.has("item."+NS+".icon_"+id),id);
            assertTrue(pt.has("item."+NS+".icon_"+id),id);
            var model=json("assets/"+NS+"/models/item/icon_"+id+".json");
            String texture=model.getAsJsonObject("textures").get("layer0").getAsString();
            assertEquals(NS+":item/icon_"+id,texture);
            assertEquals(texture,model.getAsJsonObject("textures").get("particle").getAsString());
            boolean stitched=false;
            for(var source:atlas){var entry=source.getAsJsonObject();if(entry.get("resource").getAsString().equals(texture)&&entry.get("sprite").getAsString().equals(texture))stitched=true;}
            assertTrue(stitched,id+" missing from atlas");
            try(var in=resource("assets/"+NS+"/textures/item/icon_"+id+".png")){
                var image=ImageIO.read(in);
                assertNotNull(image,id);
                assertEquals(32,image.getWidth(),id);
                assertEquals(32,image.getHeight(),id);
                assertTrue(image.getColorModel().hasAlpha(),id);
            }
        }
    }
}
