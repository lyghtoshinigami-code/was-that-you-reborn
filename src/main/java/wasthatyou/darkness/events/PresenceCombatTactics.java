package wasthatyou.darkness.events;

import java.util.function.ToIntFunction;

/** Minecraft mob-specific combat knowledge with bounded outcome preferences. */
final class PresenceCombatTactics {
    enum Style { HUNT_BURST, SINGLE_BURST, SPACING, GROUP_SWEEP, SHIELD_APPROACH, COVER_APPROACH, CREEPER_KITE, WITHDRAW }
    static Style select(String type,boolean hunt,int threats,double health,boolean shield,boolean sword,ToIntFunction<String> memory){
        if(health<.35||threats>=3&&health<.55)return Style.WITHDRAW;
        if(type.equals("creeper"))return Style.CREEPER_KITE;
        if(hunt)return Style.HUNT_BURST;
        if(threats>=2)return sword?Style.GROUP_SWEEP:Style.SPACING;
        if(type.contains("skeleton")||type.equals("stray")||type.equals("bogged")||type.equals("pillager")||type.equals("blaze"))
            return shield?Style.SHIELD_APPROACH:Style.COVER_APPROACH;
        if(type.equals("spider")||type.equals("cave_spider")||type.equals("slime")||type.equals("magma_cube"))return Style.SPACING;
        int burst=memory.applyAsInt(key(type,Style.SINGLE_BURST,"hit"))-memory.applyAsInt(key(type,Style.SINGLE_BURST,"hurt"))*2;
        int spacing=memory.applyAsInt(key(type,Style.SPACING,"hit"))-memory.applyAsInt(key(type,Style.SPACING,"hurt"))*2;
        return spacing>burst+2?Style.SPACING:Style.SINGLE_BURST;
    }
    static String key(String type,Style style,String result){return "tactic_"+type+"_"+style.name().toLowerCase(java.util.Locale.ROOT)+"_"+result;}
    static boolean allowsCritical(Style style){return style==Style.HUNT_BURST||style==Style.SINGLE_BURST;}
    static boolean wantsSpacing(Style style){return style==Style.SPACING||style==Style.GROUP_SWEEP;}
}
