package dev.farmscope;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;

/** One counter per wool colour. The clock starts with the first counted item. */
final class HopperCounter {
    private static final Map<DyeColor, HopperCounter> COUNTERS = new EnumMap<>(DyeColor.class);

    static {
        for (DyeColor color : DyeColor.values()) {
            COUNTERS.put(color, new HopperCounter(color));
        }
    }

    private final DyeColor color;
    private final Tally<Item> items = new Tally<>();
    private long startTick = -1;
    private long startMillis;

    private HopperCounter(DyeColor color) {
        this.color = color;
    }

    static HopperCounter get(DyeColor color) {
        return COUNTERS.get(color);
    }

    static void clearAll() {
        COUNTERS.values().forEach(HopperCounter::reset);
    }

    static List<HopperCounter> active() {
        return COUNTERS.values().stream().filter(HopperCounter::isRunning).toList();
    }

    boolean isRunning() {
        return startTick >= 0;
    }

    void reset() {
        items.clear();
        startTick = -1;
    }

    void add(MinecraftServer server, Item item, long amount) {
        if (!isRunning()) {
            startTick = server.overworld().getGameTime();
            startMillis = System.currentTimeMillis();
        }
        items.add(item, amount);
    }

    private long ticks(MinecraftServer server) {
        return Math.max(1, server.overworld().getGameTime() - startTick);
    }

    MutableComponent brief(MinecraftServer server) {
        return name().append(Text.white(" " + items.total())).append(Text.gray(" шт, "))
                .append(Text.white(Text.num(Tally.perHour(items.total(), ticks(server))))).append(Text.gray("/ч"));
    }

    List<Component> report(MinecraftServer server) {
        List<Component> lines = new ArrayList<>();
        if (!isRunning()) {
            lines.add(name().append(Text.gray(": предметов ещё не было")));
            return lines;
        }
        long ticks = ticks(server);
        long realTicks = Math.max(1, (System.currentTimeMillis() - startMillis) / 50);
        lines.add(brief(server).append(Text.gray(" за " + Text.minutes(ticks)
                + " (в реальном времени " + Text.num(Tally.perHour(items.total(), realTicks)) + "/ч)")));
        for (Map.Entry<Item, Long> entry : items.top(15)) {
            lines.add(Text.gray(" - ").append(Text.item(entry.getKey()))
                    .append(Text.white(" " + entry.getValue()))
                    .append(Text.gray(", " + Text.num(Tally.perHour(entry.getValue(), ticks)) + "/ч")));
        }
        return lines;
    }

    private MutableComponent name() {
        return Component.literal(color.getName()).withColor(color.getTextColor() & 0xFFFFFF);
    }
}
