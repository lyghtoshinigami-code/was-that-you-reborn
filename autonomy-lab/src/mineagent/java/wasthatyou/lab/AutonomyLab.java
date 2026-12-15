package wasthatyou.lab;

import com.mineagent.api.entity.CompanionGameMode;
import com.mineagent.engine.MineAgentEngine;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Item;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Only in the isolated lab. The upstream scheduler owns all physical actions. */
public final class AutonomyLab implements ModInitializer {
    private static final String NAME = "WTYPresence";
    private static final String MODEL = "wty-agent";
    private final Map<UUID, Session> sessions = new HashMap<>();
    private long ticks;
    private static final class Session {
        long spawnAfter, nextReview, lastOrder, nextReport;
        UUID body;
        String stage = "";
        int retries;
        boolean spawnAttempted, stopped;
        boolean bootstrapDone;
        final SurvivalBootstrap bootstrap = new SurvivalBootstrap();
    }

    @Override public void onInitialize() {
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> { sessions.clear(); ticks = 0; });
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) ->
            dispatcher.register(Commands.literal("wtylab")
                .then(Commands.literal("start").executes(ctx -> {
                    var p = ctx.getSource().getPlayerOrException();
                    if (!allowed(p.getServer(), p)) return 0;
                    sessions.remove(p.getUUID());
                    p.sendSystemMessage(Component.literal("[WTY LAB] Automatic survival enabled."));
                    return 1;
                }))
                .then(Commands.literal("stop").executes(ctx -> {
                    var p = ctx.getSource().getPlayerOrException();
                    if (!allowed(p.getServer(), p)) return 0;
                    Session session = sessions.computeIfAbsent(p.getUUID(), k -> new Session());
                    session.stopped = true;
                    MineAgentEngine.getCompanionByName(p.getUUID(), NAME).ifPresent(s -> { s.loop.pause(); s.auction.cancelTask(); });
                    p.sendSystemMessage(Component.literal("[WTY LAB] Supervisor paused; use /wtylab start to resume."));
                    return 1;
                }))));
    }

    private boolean allowed(MinecraftServer server, ServerPlayer p) {
        return server != null && !server.isDedicatedServer()
            && "WTYLab".equals(p.getGameProfile().getName())
            && !MineAgentEngine.isCompanionPlayer(p.getUUID());
    }

    private void tick(MinecraftServer server) {
        if (server.isDedicatedServer()) return;
        ticks++;
        // Snapshot: the upstream spawn path may modify the player list.
        for (ServerPlayer p : java.util.List.copyOf(server.getPlayerList().getPlayers())) {
            if (!allowed(server, p)) continue;
            var session = sessions.computeIfAbsent(p.getUUID(), k -> {
                var s = new Session();
                s.spawnAfter = ticks + 60;
                return s;
            });
            if (session.stopped || ticks < session.spawnAfter) continue;
            if (ticks < session.nextReview) continue;
            // Fast native review; LLM remains independently rate limited.
            session.nextReview = ticks + (session.bootstrapDone ? 20 : 4);
            var state = MineAgentEngine.getCompanionByName(p.getUUID(), NAME).orElse(null);
            if (state == null && !session.spawnAttempted) {
                session.spawnAttempted = true;
                // No replacement of a user's existing agents and no repeated spawn loop.
                if (!MineAgentEngine.getCompanionsByOwner(p.getUUID()).isEmpty()) {
                    p.sendSystemMessage(Component.literal("[WTY LAB] Existing companion: use a fresh lab world."));
                    continue;
                }
                try {
                    var body = MineAgentEngine.spawnCompanion(p, NAME, "ollama", "", MODEL,
                        "http://127.0.0.1:11434", 0.2, "", CompanionGameMode.SURVIVAL, false);
                    if (body != null) {
                        state = MineAgentEngine.getCompanion(body.companionId()).orElse(null);
                        if (state != null) state.loop.pause();
                        MineAgentEngine.setCompanionMode(body.companionId(), MineAgentEngine.CompanionMode.FREE);
                    }
                } catch (RuntimeException e) {
                    System.err.println("[WTY LAB] spawn failed: " + e);
                    continue;
                }
            }
            if (state == null || !state.companion.isAlive()) continue;
            if (!"ollama".equals(state.loop.getProviderId()) || !MODEL.equals(state.loop.getModel())) {
                session.stopped = true;
                System.err.println("[WTY LAB] Existing incompatible connection; refusing to send automatic goal.");
                continue;
            }
            if (!state.companion.companionId().equals(session.body)) {
                session.body = state.companion.companionId();
                session.spawnAttempted = true;
                session.lastOrder = ticks - 600;
                MineAgentEngine.setCompanionMode(session.body, MineAgentEngine.CompanionMode.FREE);
                session.bootstrapDone = false;
                session.bootstrap.reset();
                state.loop.pause();
            }
            ServerPlayer body = state.companion.serverPlayer();
            if (body.isCreative() || body.isSpectator()) {
                session.stopped = true;
                System.err.println("[WTY LAB] Non-survival body; supervisor stopped.");
                continue;
            }
            String current = stage(body);
            if (ticks >= session.nextReport) {
                session.nextReport = ticks + 200;
                System.out.println("[WTY LAB] stage=" + current + " hp=" + body.getHealth()
                    + " food=" + body.getFoodData().getFoodLevel() + " pos=" + body.blockPosition()
                    + " thinking=" + state.loop.isInProgress() + " executing=" + state.loop.hasActiveExecutor()
                    + " inv=" + inventory(body));
            }
            // Initial survival mechanics are driven by one native scheduler,
            // independently of the LLM's ability to emit tools.
            if (!session.bootstrapDone) {
                if (state.lifecycle.isDead() || state.lifecycle.isPaused()) continue;
                if (!current.equals("WOOD") && !current.equals("STONE")) {
                    if (state.loop.hasActiveExecutor() || state.loop.isInProgress()) continue;
                    session.bootstrapDone = true;
                    session.stage = "";
                    state.loop.resume("wty_bootstrap_complete");
                    System.out.println("[WTY LAB] Bootstrap verified: stone-or-better pickaxe acquired. Handing strategic goals to local model.");
                } else {
                    if (state.loop.isInProgress()) { state.loop.pause(); continue; }
                    session.bootstrap.tick(state, ticks);
                    continue;
                }
            }
            // Do not interrupt a real executor or a pending model response.
            if (state.loop.hasActiveExecutor() || state.loop.isInProgress()) continue;
            boolean advanced = !current.equals(session.stage);
            if (!advanced && ticks - session.lastOrder < 600) continue;
            if (advanced) { session.stage = current; session.retries = 0; }
            else if (session.retries >= 4) {
                session.stopped = true;
                System.err.println("[WTY LAB] No verified milestone progress after four idle retries; /wtylab start to retry.");
                continue;
            }
            session.lastOrder = ticks;
            session.retries++;
            String goal = objective(current);
            System.out.println("[WTY LAB] goal=" + current + " attempt=" + session.retries);
            state.loop.onOwnerMessage(goal);
        }
    }

    private static boolean has(ServerPlayer p, Item item) {
        for (int i=0;i<p.getInventory().getContainerSize();i++) {
            var stack=p.getInventory().getItem(i);
            if (stack.is(item) && (!stack.isDamageableItem() || stack.getMaxDamage()-stack.getDamageValue()>1)) return true;
        }
        return false;
    }
    private static String stage(ServerPlayer p) {
        boolean diamond = has(p, Items.DIAMOND_PICKAXE) || has(p, Items.NETHERITE_PICKAXE);
        boolean iron = diamond || has(p, Items.IRON_PICKAXE);
        boolean stone = iron || has(p, Items.STONE_PICKAXE);
        boolean wood = stone || has(p, Items.WOODEN_PICKAXE);
        if (!wood) return "WOOD";
        if (!stone) return "STONE";
        if (!iron) return "IRON";
        if (!diamond) return "DIAMOND";
        return "SURVIVE";
    }
    private static String objective(String s) {
        String rules = "Survival only. Do not follow me, teleport, request items, use hidden ore positions or invent success. Use actions, not just chat. Eat, retreat and recover when needed. ";
        return rules + switch(s) {
            case "WOOD" -> "Find visible logs, gather them, make planks, sticks, a crafting table and a wooden pickaxe.";
            case "STONE" -> "Acquire cobblestone with your pickaxe and craft a stone pickaxe. Keep your crafting table.";
            case "IRON" -> "Get food, light, furnace and fuel. Explore safely until visible iron, mine and smelt it, craft an iron pickaxe.";
            case "DIAMOND" -> "Prepare food, torches and iron equipment. Explore caves or dig a safe staircase, mine exposed diamond and craft a diamond pickaxe.";
            default -> "Maintain food and equipment, build a shelter, store surplus, explore and develop an independent sustainable survival routine.";
        };
    }
    private static String inventory(ServerPlayer body) {
        StringBuilder out = new StringBuilder();
        for (int i=0;i<body.getInventory().getContainerSize();i++) {
            var stack=body.getInventory().getItem(i);
            if (!stack.isEmpty()) out.append(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()))
                .append(':').append(stack.getCount()).append(' ');
        }
        return out.toString();
    }
}
