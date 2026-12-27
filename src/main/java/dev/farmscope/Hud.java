package dev.farmscope;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Per-player live readout, refreshed once per second. */
final class Hud {
    enum Mode { BAR, TAB, GOLEMS }

    private static final Map<UUID, Mode> PLAYERS = new HashMap<>();
    private static int ticks;

    private Hud() {}

    static void set(ServerPlayer player, Mode mode) {
        off(player);
        PLAYERS.put(player.getUUID(), mode);
    }

    static void off(ServerPlayer player) {
        if (PLAYERS.remove(player.getUUID()) == Mode.TAB) {
            player.setTabListFooter(Component.empty());
        }
    }

    static void clear() {
        PLAYERS.clear();
    }

    static void tick(MinecraftServer server) {
        if (PLAYERS.isEmpty() || ++ticks % 20 != 0) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Mode mode = PLAYERS.get(player.getUUID());
            if (mode == null) {
                continue;
            }
            if (mode == Mode.GOLEMS) {
                if (player.level() instanceof ServerLevel level) {
                    player.sendOverlayMessage(GolemWatch.brief(level, new Vec3(player.getX(), player.getY(), player.getZ()),
                            GolemWatch.DEFAULT_RADIUS));
                }
                continue;
            }
            String separator = mode == Mode.TAB ? "\n" : "  ";
            MutableComponent text = Stats.tpsLine(server);
            if (player.level() instanceof ServerLevel level) {
                text.append(Component.literal(separator)).append(Stats.monsterCap(level));
            }
            for (FarmTracker.Farm farm : FarmTracker.all()) {
                if (farm.isRunning()) {
                    text.append(Component.literal(separator)).append(farm.brief(server));
                    if (mode == Mode.BAR) {
                        break; // the action bar is a single line
                    }
                }
            }
            if (mode == Mode.TAB) {
                for (HopperCounter counter : HopperCounter.active()) {
                    text.append(Component.literal(separator)).append(counter.brief(server));
                }
                player.setTabListFooter(text);
            } else {
                player.sendOverlayMessage(text);
            }
        }
    }
}
