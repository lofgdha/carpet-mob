package dev.farmscope;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/** Watches box-shaped areas: what spawns, dies and drops there, and how long its entities take to tick. */
final class FarmTracker {
    private static final Map<String, Farm> FARMS = new TreeMap<>();
    private static int running;
    private static @Nullable Entity tickingEntity;
    private static long tickStartNanos;

    private FarmTracker() {}

    static final class Farm {
        final String name;
        final ResourceKey<Level> dimension;
        final int minX, minY, minZ, maxX, maxY, maxZ;
        final Tally<Item> items = new Tally<>();
        final Tally<EntityType<?>> spawns = new Tally<>();
        final Tally<EntityType<?>> deaths = new Tally<>();
        long experience;
        long entityNanos;
        long startTick;
        long startMillis;
        /** Set once stopped, -1 while running. */
        long endTick = -1;
        long endMillis;

        Farm(String name, ResourceKey<Level> dimension, BlockPos a, BlockPos b) {
            this.name = name;
            this.dimension = dimension;
            minX = Math.min(a.getX(), b.getX());
            minY = Math.min(a.getY(), b.getY());
            minZ = Math.min(a.getZ(), b.getZ());
            maxX = Math.max(a.getX(), b.getX());
            maxY = Math.max(a.getY(), b.getY());
            maxZ = Math.max(a.getZ(), b.getZ());
        }

        void restart(MinecraftServer server) {
            items.clear();
            spawns.clear();
            deaths.clear();
            experience = 0;
            entityNanos = 0;
            startTick = server.overworld().getGameTime();
            startMillis = System.currentTimeMillis();
            endTick = -1;
        }

        boolean isRunning() {
            return endTick < 0;
        }

        boolean contains(ServerLevel level, BlockPos pos) {
            return isRunning() && level.dimension() == dimension
                    && pos.getX() >= minX && pos.getX() <= maxX
                    && pos.getY() >= minY && pos.getY() <= maxY
                    && pos.getZ() >= minZ && pos.getZ() <= maxZ;
        }

        long ticks(MinecraftServer server) {
            return Math.max(1, (isRunning() ? server.overworld().getGameTime() : endTick) - startTick);
        }

        long realTicks() {
            return Math.max(1, ((isRunning() ? System.currentTimeMillis() : endMillis) - startMillis) / 50);
        }

        MutableComponent brief(MinecraftServer server) {
            long ticks = ticks(server);
            return Text.of(name, ChatFormatting.AQUA)
                    .append(Text.white(" " + Text.num(Tally.perHour(items.total(), ticks))))
                    .append(Text.gray(" предм/ч, "))
                    .append(Text.white(Text.num(Tally.perHour(deaths.total(), ticks))))
                    .append(Text.gray(" убийств/ч"));
        }
    }

    static boolean isIdle() {
        return running == 0;
    }

    static void clear() {
        FARMS.clear();
        updateRunning();
    }

    static @Nullable Farm get(String name) {
        return FARMS.get(name);
    }

    static Collection<Farm> all() {
        return FARMS.values();
    }

    static Farm start(MinecraftServer server, String name, ResourceKey<Level> dimension, BlockPos a, BlockPos b) {
        Farm farm = new Farm(name, dimension, a, b);
        farm.restart(server);
        FARMS.put(name, farm);
        updateRunning();
        return farm;
    }

    static void restart(MinecraftServer server, Farm farm) {
        farm.restart(server);
        updateRunning();
    }

    static void stop(MinecraftServer server, Farm farm) {
        if (farm.isRunning()) {
            farm.endTick = server.overworld().getGameTime();
            farm.endMillis = System.currentTimeMillis();
            updateRunning();
        }
    }

    static void remove(Farm farm) {
        FARMS.remove(farm.name);
        updateRunning();
    }

    private static void updateRunning() {
        running = (int) FARMS.values().stream().filter(Farm::isRunning).count();
        tickingEntity = null;
    }

    static void onItem(ServerLevel level, ItemEntity entity) {
        ItemStack stack = entity.getItem();
        if (stack.isEmpty()) {
            return;
        }
        for (Farm farm : FARMS.values()) {
            if (farm.contains(level, entity.blockPosition())) {
                farm.items.add(stack.getItem(), stack.getCount());
            }
        }
    }

    static void onSpawn(ServerLevel level, Entity entity) {
        for (Farm farm : FARMS.values()) {
            if (farm.contains(level, entity.blockPosition())) {
                farm.spawns.add(entity.getType(), 1);
            }
        }
    }

    static void onDeath(ServerLevel level, Entity entity) {
        for (Farm farm : FARMS.values()) {
            if (farm.contains(level, entity.blockPosition())) {
                farm.deaths.add(entity.getType(), 1);
            }
        }
    }

    static void onExperience(ServerLevel level, Entity entity, int amount) {
        for (Farm farm : FARMS.values()) {
            if (farm.contains(level, entity.blockPosition())) {
                farm.experience += amount;
            }
        }
    }

    static void beginEntityTick(Entity entity) {
        tickingEntity = entity;
        tickStartNanos = System.nanoTime();
    }

    static void endEntityTick(ServerLevel level, Entity entity) {
        long elapsed = System.nanoTime() - tickStartNanos;
        if (tickingEntity != entity) {
            return;
        }
        tickingEntity = null;
        for (Farm farm : FARMS.values()) {
            if (farm.contains(level, entity.blockPosition())) {
                farm.entityNanos += elapsed;
            }
        }
    }

    static List<Component> report(MinecraftServer server, Farm farm) {
        long ticks = farm.ticks(server);
        long realTicks = farm.realTicks();
        List<Component> lines = new ArrayList<>();
        lines.add(Text.title("Ферма " + farm.name)
                .append(Text.gray(" — " + Text.minutes(ticks) + (farm.isRunning() ? "" : ", остановлена"))));
        lines.add(rate("Предметы", farm.items.total(), ticks, realTicks));
        for (Map.Entry<Item, Long> entry : farm.items.top(8)) {
            lines.add(row(Text.item(entry.getKey()), entry.getValue(), ticks));
        }
        lines.add(rate("Спавн мобов", farm.spawns.total(), ticks, realTicks));
        for (Map.Entry<EntityType<?>, Long> entry : farm.spawns.top(5)) {
            lines.add(row(Component.empty().append(entry.getKey().getDescription()), entry.getValue(), ticks));
        }
        lines.add(rate("Смерти мобов", farm.deaths.total(), ticks, realTicks));
        for (Map.Entry<EntityType<?>, Long> entry : farm.deaths.top(5)) {
            lines.add(row(Component.empty().append(entry.getKey().getDescription()), entry.getValue(), ticks));
        }
        lines.add(rate("Опыт", farm.experience, ticks, realTicks));

        double msPerTick = farm.entityNanos / 1_000_000.0 / ticks;
        MutableComponent load = Text.gray("Нагрузка сущностей: ")
                .append(Text.of(Text.ms(msPerTick) + " мс/тик", Text.load(msPerTick, 10)));
        ServerLevel level = server.getLevel(farm.dimension);
        if (level != null) {
            AABB box = new AABB(farm.minX, farm.minY, farm.minZ, farm.maxX + 1.0, farm.maxY + 1.0, farm.maxZ + 1.0);
            load.append(Text.gray(", сейчас сущностей: "))
                    .append(Text.white(String.valueOf(level.getEntities((Entity) null, box, entity -> true).size())));
        }
        lines.add(load);
        return lines;
    }

    private static Component rate(String label, long amount, long ticks, long realTicks) {
        return Text.gray(label + ": ").append(Text.white(String.valueOf(amount)))
                .append(Text.gray(", "))
                .append(Text.of(Text.num(Tally.perHour(amount, ticks)) + "/ч", ChatFormatting.GREEN))
                .append(Text.gray(" (реально " + Text.num(Tally.perHour(amount, realTicks)) + "/ч)"));
    }

    private static Component row(MutableComponent name, long amount, long ticks) {
        return Text.gray(" - ").append(name).append(Text.white(" " + amount))
                .append(Text.gray(", " + Text.num(Tally.perHour(amount, ticks)) + "/ч"));
    }
}
