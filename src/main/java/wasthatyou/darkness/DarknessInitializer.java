package wasthatyou.darkness;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import wasthatyou.darkness.events.PursuerAdaptation;

public final class DarknessInitializer implements ModInitializer {
    public static LiteralArgumentBuilder<CommandSourceStack> discovery(String name) {
        return Commands.literal(name)
            .executes(ctx -> status(ctx.getSource()))
            .then(Commands.literal("status").executes(ctx -> status(ctx.getSource())))
            .then(Commands.literal("allow").requires(s -> s.hasPermission(2)).executes(ctx -> {
                PursuerAdaptation.authorize(ctx.getSource().getLevel());
                ctx.getSource().sendSuccess(() -> Component.literal("Discovery authorized; awaiting natural conditions."), false);
                return 1;
            }))
            .then(Commands.literal("reset").requires(s -> s.hasPermission(2)).executes(ctx -> {
                PursuerAdaptation.reset(ctx.getSource().getLevel());
                ctx.getSource().sendSuccess(() -> Component.literal("Discovery reset; torch protection restored."), true);
                return 1;
            }));
    }
    private static int status(CommandSourceStack source) {
        var world=source.getLevel();
        var state=PursuerAdaptation.discovered(world)?"COMPLETED":PursuerAdaptation.available(world)?"AVAILABLE":"LOCKED";
        source.sendSuccess(() -> Component.literal("Discovery: "+state+" | tolerance="+PursuerAdaptation.tolerance(world)+" | day="+PursuerAdaptation.day(world)), false);
        return 1;
    }
    @Override public void onInitialize() {
        wasthatyou.fragilelight.FragileLight.initialize();
        AdvancementIcons.initialize();
        DarknessRuntime.initialize();
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> {
            dispatcher.register(Commands.literal("wty").then(discovery("discovery")));
            dispatcher.register(discovery("wtydiscovery"));
            System.out.println("[WTY] Discovery commands registered: /wtydiscovery and /wty discovery");
        });
        System.out.println("[WTY REBORN] THE DARKNESS initialized");
    }
}
