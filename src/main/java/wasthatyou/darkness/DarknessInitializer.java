package wasthatyou.darkness;

import net.fabricmc.api.ModInitializer;

public final class DarknessInitializer implements ModInitializer {
    @Override public void onInitialize() {
        wasthatyou.fragilelight.FragileLight.initialize();
        AdvancementIcons.initialize();
        DarknessRuntime.initialize();
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
            dispatcher.register(net.minecraft.commands.Commands.literal("wty").then(
                net.minecraft.commands.Commands.literal("discovery").requires(source -> source.hasPermission(2))
                .then(net.minecraft.commands.Commands.literal("allow").executes(ctx -> {
                    wasthatyou.darkness.events.PursuerAdaptation.authorize(ctx.getSource().getLevel());
                    ctx.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.literal("Discovery authorized; awaiting natural conditions."), false);
                    return 1;
                }))
                .then(net.minecraft.commands.Commands.literal("status").executes(ctx -> {
                    var world=ctx.getSource().getLevel();
                    var status=wasthatyou.darkness.events.PursuerAdaptation.discovered(world)?"COMPLETED":wasthatyou.darkness.events.PursuerAdaptation.available(world)?"AVAILABLE":"LOCKED";
                    ctx.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.literal("Discovery: "+status), false);
                    return 1;
                }))
                .then(net.minecraft.commands.Commands.literal("reset").executes(ctx -> {
                    wasthatyou.darkness.events.PursuerAdaptation.reset(ctx.getSource().getLevel());
                    ctx.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.literal("Discovery reset; torch protection restored."), true);
                    return 1;
                })) )));
        System.out.println("[WTY REBORN] THE DARKNESS initialized");
    }
}
