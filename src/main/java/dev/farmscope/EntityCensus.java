package dev.farmscope;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;

/** Counts entities inside a sphere. Shared by the server command and the client window. */
public final class EntityCensus {
    private final int radius;
    private final Tally<EntityType<?>> mobs = new Tally<>();
    private final Tally<EntityType<?>> others = new Tally<>();
    private final Tally<Item> items = new Tally<>();
    private int monsters;
    private int itemEntities;

    private EntityCensus(int radius) {
        this.radius = radius;
    }

    public static EntityCensus count(Iterable<Entity> entities, @Nullable Entity exclude, double x, double y, double z, int radius) {
        EntityCensus census = new EntityCensus(radius);
        for (Entity entity : entities) {
            double dx = entity.getX() - x;
            double dy = entity.getY() - y;
            double dz = entity.getZ() - z;
            if (entity != exclude && dx * dx + dy * dy + dz * dz <= (double) radius * radius) {
                census.add(entity);
            }
        }
        return census;
    }

    private void add(Entity entity) {
        if (entity instanceof ItemEntity item) {
            itemEntities++;
            if (!item.getItem().isEmpty()) {
                items.add(item.getItem().getItem(), item.getItem().getCount());
            }
        } else if (entity instanceof Mob) {
            mobs.add(entity.getType(), 1);
            if (entity.getClassification(true) == MobCategory.MONSTER) {
                monsters++;
            }
        } else {
            others.add(entity.getType(), 1);
        }
    }

    /** One line per entry, ready for chat or for the window. */
    public List<Component> lines(int limit) {
        List<Component> lines = new ArrayList<>();
        long total = mobs.total() + others.total() + itemEntities;
        lines.add(Text.title("Сущности").append(Text.gray(" в радиусе " + radius + ": ")).append(Text.white("" + total)));
        lines.add(Text.gray("Мобы: ").append(Text.white("" + mobs.total()))
                .append(Text.gray(" (враждебных ")).append(Text.of("" + monsters, ChatFormatting.RED)).append(Text.gray(")")));
        for (Map.Entry<EntityType<?>, Long> entry : mobs.top(limit)) {
            lines.add(row(entry.getKey().getDescription(), entry.getValue()));
        }
        more(lines, mobs.size() - limit);
        if (itemEntities > 0) {
            lines.add(Text.gray("Предметы на земле: ").append(Text.white("" + items.total()))
                    .append(Text.gray(" (сущностей " + itemEntities + ")")));
            for (Map.Entry<Item, Long> entry : items.top(limit / 2)) {
                lines.add(row(Text.item(entry.getKey()), entry.getValue()));
            }
            more(lines, items.size() - limit / 2);
        }
        if (others.total() > 0) {
            lines.add(Text.gray("Прочее: ").append(Text.white("" + others.total())));
            for (Map.Entry<EntityType<?>, Long> entry : others.top(limit / 2)) {
                lines.add(row(entry.getKey().getDescription(), entry.getValue()));
            }
            more(lines, others.size() - limit / 2);
        }
        return lines;
    }

    private static Component row(Component name, long amount) {
        return Text.gray(" - ").append(name).append(Text.white(" " + amount));
    }

    private static void more(List<Component> lines, int hidden) {
        if (hidden > 0) {
            lines.add(Text.gray("   ещё видов: " + hidden));
        }
    }
}
