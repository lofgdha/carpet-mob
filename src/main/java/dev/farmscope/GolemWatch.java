package dev.farmscope;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Explains why villagers do or do not summon iron golems. Vanilla rules: a villager takes part if it slept within
 * 24000 ticks and does not remember a golem (the memory lasts 30 s, and is renewed while a golem is in sight).
 * A panicking villager tries every 100 ticks and needs 3 participants within 10 blocks; a gossiping one needs 5.
 */
final class GolemWatch {
    static final int DEFAULT_RADIUS = 32;
    private static final long SLEEP_VALID_TICKS = 24000;
    private static final int PANIC_GROUP = 3;
    private static final int GOSSIP_GROUP = 5;
    /** Search box of 10 blocks around the villager, plus the villagers' own size. */
    private static final double GROUP_XZ = 10.6;
    private static final double GROUP_Y = 11.95;
    private static final long NEVER = -1;
    private static final long HISTORY_TICKS = 12000;

    private record Spawn(ResourceKey<Level> dimension, Vec3 pos, long time) {}

    private static final Deque<Spawn> SPAWNS = new ArrayDeque<>();

    private GolemWatch() {}

    /** One villager. Cooldown is in ticks; sleepLeft is NEVER if it has not slept recently enough. */
    record Status(double x, double y, double z, long cooldown, long sleepLeft, boolean panic, String fear) {
        boolean slept() {
            return sleepLeft > 0;
        }

        boolean ready() {
            return slept() && cooldown <= 0;
        }

        boolean near(Status other) {
            return Math.abs(x - other.x) < GROUP_XZ && Math.abs(y - other.y) < GROUP_Y && Math.abs(z - other.z) < GROUP_XZ;
        }
    }

    static void onSpawn(ServerLevel level, IronGolem golem) {
        long now = level.getGameTime();
        SPAWNS.addLast(new Spawn(level.dimension(), new Vec3(golem.getX(), golem.getY(), golem.getZ()), now));
        while (now - SPAWNS.getFirst().time() > HISTORY_TICKS) {
            SPAWNS.removeFirst();
        }
    }

    static void clear() {
        SPAWNS.clear();
    }

    private static Status read(Villager villager, long now) {
        Brain<?> brain = villager.getBrain();
        long cooldown = brain.getMemory(MemoryModuleType.GOLEM_DETECTED_RECENTLY).isPresent()
                ? Math.max(1, brain.getTimeUntilExpiry(MemoryModuleType.GOLEM_DETECTED_RECENTLY)) : 0;
        Optional<Long> slept = brain.getMemory(MemoryModuleType.LAST_SLEPT);
        long sleepLeft = slept.isPresent() ? Math.max(NEVER, SLEEP_VALID_TICKS - (now - slept.get())) : NEVER;
        Optional<LivingEntity> hostile = brain.getMemory(MemoryModuleType.NEAREST_HOSTILE);
        return new Status(villager.getX(), villager.getY(), villager.getZ(), cooldown, sleepLeft,
                brain.isActive(Activity.PANIC), hostile.map(entity -> entity.getType().getDescription().getString()).orElse(""));
    }

    /** Ticks until this villager has enough participants, or NEVER if too few of its neighbours have slept. */
    static long readyIn(Status villager, List<Status> all) {
        if (!villager.slept()) {
            return NEVER;
        }
        int needed = villager.panic() ? PANIC_GROUP : GOSSIP_GROUP;
        long[] cooldowns = all.stream().filter(other -> other.slept() && other.near(villager))
                .mapToLong(Status::cooldown).sorted().toArray();
        return cooldowns.length < needed ? NEVER : Math.max(villager.cooldown(), cooldowns[needed - 1]);
    }

    private static final class Scan {
        final List<Status> villagers = new ArrayList<>();
        int golems;
        int recent;
        long lastSpawn = NEVER;
        int slept;
        int panic;
        int cooling;
        long maxCooldown;
        /** Best wait among villagers that panic, and among all of them. */
        long panicReadyIn = NEVER;
        long gossipReadyIn = NEVER;

        Scan(ServerLevel level, Vec3 center, int radius) {
            long now = level.getGameTime();
            // Participants just outside the radius still count, so read everyone first.
            List<Status> all = new ArrayList<>();
            for (Entity entity : level.getAllEntities()) {
                double dx = entity.getX() - center.x;
                double dy = entity.getY() - center.y;
                double dz = entity.getZ() - center.z;
                boolean inside = dx * dx + dy * dy + dz * dz <= (double) radius * radius;
                if (entity instanceof Villager villager) {
                    Status status = read(villager, now);
                    all.add(status);
                    if (inside) {
                        villagers.add(status);
                    }
                } else if (inside && entity instanceof IronGolem) {
                    golems++;
                }
            }
            for (Status status : villagers) {
                slept += status.slept() ? 1 : 0;
                panic += status.panic() ? 1 : 0;
                cooling += status.cooldown() > 0 ? 1 : 0;
                maxCooldown = Math.max(maxCooldown, status.cooldown());
                long wait = readyIn(status, all);
                if (status.panic()) {
                    panicReadyIn = sooner(panicReadyIn, wait);
                } else {
                    gossipReadyIn = sooner(gossipReadyIn, wait);
                }
            }
            for (Spawn spawn : SPAWNS) {
                double dx = spawn.pos().x - center.x;
                double dy = spawn.pos().y - center.y;
                double dz = spawn.pos().z - center.z;
                if (spawn.dimension() == level.dimension() && now - spawn.time() <= HISTORY_TICKS
                        && dx * dx + dy * dy + dz * dz <= (double) radius * radius) {
                    recent++;
                    lastSpawn = now - spawn.time();
                }
            }
        }

        private static long sooner(long a, long b) {
            return a == NEVER ? b : b == NEVER ? a : Math.min(a, b);
        }

        MutableComponent verdict() {
            if (villagers.isEmpty()) {
                return Text.of("жителей рядом нет", ChatFormatting.RED);
            }
            if (panicReadyIn == 0) {
                return Text.of("готовы, попытка каждые 5 с", ChatFormatting.GREEN);
            }
            if (panicReadyIn > 0) {
                return Text.of("КД ещё " + seconds(panicReadyIn), ChatFormatting.YELLOW);
            }
            if (slept < PANIC_GROUP) {
                return Text.of("не спавнят: выспались " + slept + " из нужных " + PANIC_GROUP, ChatFormatting.RED);
            }
            if (panic == 0) {
                return gossipReadyIn == NEVER
                        ? Text.of("не спавнят: никто не напуган", ChatFormatting.RED)
                        : Text.of("никто не напуган, голем возможен только от общения", ChatFormatting.YELLOW);
            }
            return Text.of("не спавнят: рядом с напуганным мало выспавшихся", ChatFormatting.RED);
        }
    }

    static MutableComponent brief(ServerLevel level, Vec3 center, int radius) {
        Scan scan = new Scan(level, center, radius);
        MutableComponent line = Text.gray("Голем: ").append(scan.verdict());
        if (!scan.villagers.isEmpty()) {
            int total = scan.villagers.size();
            line.append(Text.gray("  страх ")).append(count(scan.panic, total))
                    .append(Text.gray("  сон ")).append(count(scan.slept, total));
        }
        if (scan.lastSpawn != NEVER) {
            line.append(Text.gray("  был ")).append(Text.white(seconds(scan.lastSpawn) + " назад"));
        }
        return line;
    }

    static List<Component> report(ServerLevel level, Vec3 center, int radius) {
        Scan scan = new Scan(level, center, radius);
        List<Component> lines = new ArrayList<>();
        int total = scan.villagers.size();
        lines.add(Text.title("Големы").append(Text.gray(" в радиусе " + radius + ": ")).append(scan.verdict()));
        lines.add(Text.gray("Напуганы: ").append(count(scan.panic, total))
                .append(Text.gray(", спали за последние 20 мин: ")).append(count(scan.slept, total))
                .append(Text.gray(", на КД: ")).append(Text.white(scan.cooling + "/" + total))
                .append(Text.gray(scan.cooling > 0 ? " (до " + seconds(scan.maxCooldown) + ")" : "")));
        lines.add(Text.gray("Големов рядом: ").append(Text.white("" + scan.golems))
                .append(Text.gray(", появилось за 10 мин: ")).append(Text.white("" + scan.recent))
                .append(Text.gray(scan.lastSpawn == NEVER ? "" : ", последний " + seconds(scan.lastSpawn) + " назад")));
        int number = 0;
        for (Status status : scan.villagers) {
            if (++number > 10) {
                lines.add(Text.gray("   ещё жителей: " + (total - 10)));
                break;
            }
            lines.add(Text.gray(" " + number + ". ")
                    .append(status.panic()
                            ? Text.of("напуган" + (status.fear().isEmpty() ? "" : " (" + status.fear() + ")"), ChatFormatting.GREEN)
                            : Text.of("спокоен", ChatFormatting.YELLOW))
                    .append(Text.gray(", "))
                    .append(status.slept()
                            ? Text.of("сна хватит на " + status.sleepLeft() / 1200 + " мин", ChatFormatting.GREEN)
                            : Text.of("давно не спал", ChatFormatting.RED))
                    .append(Text.gray(", "))
                    .append(status.cooldown() > 0
                            ? Text.of("КД " + seconds(status.cooldown()), ChatFormatting.YELLOW)
                            : Text.of("без КД", ChatFormatting.GREEN))
                    .append(Text.gray(" [" + (int) Math.floor(status.x()) + " " + (int) Math.floor(status.y()) + " "
                            + (int) Math.floor(status.z()) + "]")));
        }
        if (scan.panicReadyIn == 0 && scan.recent == 0) {
            lines.add(Text.gray("Жители готовы, но големов нет? Проверьте место для спавна: до 8 блоков в стороны и 6 по высоте."));
        }
        if (scan.golems > 0 && scan.cooling > 0) {
            lines.add(Text.gray("Пока жители видят голема, КД начинается заново. Его нужно быстрее убирать."));
        }
        return lines;
    }

    private static Component count(int value, int total) {
        return Text.of(value + "/" + total, value >= PANIC_GROUP ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    private static String seconds(long ticks) {
        return (ticks + 19) / 20 + " с";
    }
}
