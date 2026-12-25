package dev.farmscope;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerTickRateManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;

/** TPS/MSPT and mob cap readouts. */
final class Stats {
    /** 17 x 17 chunks: the area vanilla mob caps are defined for. */
    private static final int CAP_CHUNK_AREA = 289;

    private Stats() {}

    record Times(double mean, double p95, double max) {
        static Times of(long[] nanos) {
            // Slots are zero until the server has run for 100 ticks.
            long[] sorted = Arrays.stream(nanos).filter(n -> n > 0).sorted().toArray();
            if (sorted.length == 0) {
                return new Times(0, 0, 0);
            }
            double mean = Arrays.stream(sorted).average().orElse(0);
            long p95 = sorted[(int) Math.ceil(sorted.length * 0.95) - 1];
            return new Times(mean / 1e6, p95 / 1e6, sorted[sorted.length - 1] / 1e6);
        }
    }

    static MutableComponent tpsLine(MinecraftServer server) {
        ServerTickRateManager rate = server.tickRateManager();
        Times times = Times.of(server.getTickTimesNanos());
        double budget = rate.millisecondsPerTick();
        ChatFormatting color = Text.load(times.mean(), budget);
        MutableComponent line = Text.gray("TPS ");
        if (rate.isFrozen()) {
            line.append(Text.of("заморожен", ChatFormatting.AQUA));
        } else {
            double tps = 1000.0 / Math.max(0.001, Math.max(rate.isSprinting() ? 0 : budget, times.mean()));
            line.append(Text.of(Text.num(tps), color));
        }
        return line.append(Text.gray("  MSPT ")).append(Text.of(Text.ms(times.mean()), color));
    }

    static List<Component> tpsReport(MinecraftServer server) {
        List<Component> lines = new ArrayList<>();
        Times times = Times.of(server.getTickTimesNanos());
        double budget = server.tickRateManager().millisecondsPerTick();
        lines.add(tpsLine(server)
                .append(Text.gray("  95%: "))
                .append(Text.of(Text.ms(times.p95()), Text.load(times.p95(), budget)))
                .append(Text.gray("  макс: "))
                .append(Text.of(Text.ms(times.max()), Text.load(times.max(), budget)))
                .append(Text.gray("  лимит: " + Text.num(budget) + " мс")));
        for (ServerLevel level : server.getAllLevels()) {
            long[] nanos = server.getTickTime(level.dimension());
            if (nanos != null) {
                double mean = Times.of(nanos).mean();
                lines.add(Text.gray(" - " + dimensionName(level) + ": ")
                        .append(Text.of(Text.ms(mean) + " мс", Text.load(mean, budget))));
            }
        }
        return lines;
    }

    static String dimensionName(ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    private static int cap(MobCategory category, NaturalSpawner.SpawnState state) {
        return category.getMaxInstancesPerChunk() * state.getSpawnableChunkCount() / CAP_CHUNK_AREA;
    }

    static List<Component> mobcapReport(ServerLevel level) {
        List<Component> lines = new ArrayList<>();
        NaturalSpawner.SpawnState state = level.getChunkSource().getLastSpawnState();
        if (state == null) {
            lines.add(Text.gray("Мобкап " + dimensionName(level) + ": нет данных (рядом нет игроков)"));
            return lines;
        }
        lines.add(Text.title("Мобкап " + dimensionName(level))
                .append(Text.gray(" — чанков для спавна: " + state.getSpawnableChunkCount())));
        Object2IntMap<MobCategory> counts = state.getMobCategoryCounts();
        for (MobCategory category : MobCategory.values()) {
            if (category.getMaxInstancesPerChunk() > 0) {
                int count = counts.getInt(category);
                int cap = cap(category, state);
                lines.add(Text.gray(" " + category.getName() + ": ")
                        .append(Text.of(String.valueOf(count), Text.load(count, cap)))
                        .append(Text.gray(" / " + cap)));
            }
        }
        return lines;
    }

    static MutableComponent monsterCap(ServerLevel level) {
        NaturalSpawner.SpawnState state = level.getChunkSource().getLastSpawnState();
        MutableComponent line = Text.gray("Мобкап ");
        if (state == null) {
            return line.append(Text.gray("-"));
        }
        int count = state.getMobCategoryCounts().getInt(MobCategory.MONSTER);
        int cap = cap(MobCategory.MONSTER, state);
        return line.append(Text.of(String.valueOf(count), Text.load(count, cap))).append(Text.gray("/" + cap));
    }

    /** Lists which loaded mobs fill a category. Persistent mobs are ignored by the cap, as in vanilla. */
    static List<Component> mobcapDetails(ServerLevel level, MobCategory category) {
        Tally<EntityType<?>> counted = new Tally<>();
        int persistent = 0;
        for (Entity entity : level.getAllEntities()) {
            if (!(entity instanceof Mob mob) || entity.getClassification(true) != category) {
                continue;
            }
            if (mob.isPersistenceRequired() || mob.requiresCustomPersistence()) {
                persistent++;
            } else {
                counted.add(entity.getType(), 1);
            }
        }
        List<Component> lines = new ArrayList<>();
        lines.add(Text.title(category.getName()).append(Text.gray(" в " + dimensionName(level)
                + ": " + counted.total() + " в мобкапе, " + persistent + " не учитываются (именные и т. п.)")));
        for (Map.Entry<EntityType<?>, Long> entry : counted.top(15)) {
            lines.add(Text.gray(" - ").append(entry.getKey().getDescription())
                    .append(Text.white(" " + entry.getValue())));
        }
        return lines;
    }
}
