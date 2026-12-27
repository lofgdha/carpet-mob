package dev.farmscope;

import java.util.List;
import java.util.function.BiConsumer;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.Vec3;

final class ModCommands {
    private static final int DEFAULT_RADIUS = 32;

    private ModCommands() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("tps")
                .executes(ctx -> send(ctx, Stats.tpsReport(ctx.getSource().getServer()))));
        dispatcher.register(mobcap());
        dispatcher.register(hud());
        dispatcher.register(entities());
        dispatcher.register(golems());
        dispatcher.register(counter());
        dispatcher.register(farm());
        dispatcher.register(help("farmscope"));
        dispatcher.register(help("fs"));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> help(String name) {
        LiteralArgumentBuilder<CommandSourceStack> help = Commands.literal("help")
                .executes(ctx -> send(ctx, Help.index()));
        for (String topic : Help.topics()) {
            help.then(Commands.literal(topic).executes(ctx -> send(ctx, Help.show(topic))));
        }
        return Commands.literal(name).executes(ctx -> send(ctx, Help.index())).then(help);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> topicHelp(String topic) {
        return Commands.literal("help").executes(ctx -> send(ctx, Help.show(topic)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> mobcap() {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("mobcap").then(topicHelp("mobcap"))
                .executes(ctx -> send(ctx, Stats.mobcapReport(ctx.getSource().getLevel())))
                .then(Commands.literal("in").then(Commands.argument("dimension", DimensionArgument.dimension())
                        .executes(ctx -> send(ctx, Stats.mobcapReport(DimensionArgument.getDimension(ctx, "dimension"))))))
                .then(Commands.literal("all").executes(ctx -> {
                    for (ServerLevel level : ctx.getSource().getServer().getAllLevels()) {
                        send(ctx, Stats.mobcapReport(level));
                    }
                    return 1;
                }));
        LiteralArgumentBuilder<CommandSourceStack> list = Commands.literal("list");
        for (MobCategory category : MobCategory.values()) {
            if (category.getMaxInstancesPerChunk() > 0) {
                list.then(Commands.literal(category.getName())
                        .executes(ctx -> send(ctx, Stats.mobcapDetails(ctx.getSource().getLevel(), category))));
            }
        }
        return root.then(list);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> entities() {
        return Commands.literal("entities").then(topicHelp("entities"))
                .executes(ctx -> countEntities(ctx, DEFAULT_RADIUS))
                .then(Commands.argument("radius", IntegerArgumentType.integer(1, 256))
                        .executes(ctx -> countEntities(ctx, IntegerArgumentType.getInteger(ctx, "radius"))));
    }

    private static int countEntities(CommandContext<CommandSourceStack> ctx, int radius) {
        CommandSourceStack source = ctx.getSource();
        Vec3 center = source.getPosition();
        return send(ctx, EntityCensus.count(source.getLevel().getAllEntities(), source.getEntity(),
                center.x, center.y, center.z, radius).lines(15));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> golems() {
        return Commands.literal("golems").then(topicHelp("golems"))
                .executes(ctx -> send(ctx, GolemWatch.report(ctx.getSource().getLevel(), ctx.getSource().getPosition(),
                        GolemWatch.DEFAULT_RADIUS)))
                .then(Commands.argument("radius", IntegerArgumentType.integer(1, 128))
                        .executes(ctx -> send(ctx, GolemWatch.report(ctx.getSource().getLevel(), ctx.getSource().getPosition(),
                                IntegerArgumentType.getInteger(ctx, "radius")))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> hud() {
        return Commands.literal("hud").then(topicHelp("hud"))
                .then(Commands.literal("bar").executes(ctx -> {
                    Hud.set(ctx.getSource().getPlayerOrException(), Hud.Mode.BAR);
                    return say(ctx, "HUD включён над хотбаром");
                }))
                .then(Commands.literal("tab").executes(ctx -> {
                    Hud.set(ctx.getSource().getPlayerOrException(), Hud.Mode.TAB);
                    return say(ctx, "HUD включён в списке игроков (Tab). В одиночной игре список обычно скрыт, там удобнее /hud bar");
                }))
                .then(Commands.literal("golems").executes(ctx -> {
                    Hud.set(ctx.getSource().getPlayerOrException(), Hud.Mode.GOLEMS);
                    return say(ctx, "Состояние фермы железа показано над хотбаром. Выключить: /hud off");
                }))
                .then(Commands.literal("off").executes(ctx -> {
                    Hud.off(ctx.getSource().getPlayerOrException());
                    return say(ctx, "HUD выключен");
                }));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> counter() {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("counter").then(topicHelp("counter"))
                .executes(ctx -> {
                    List<HopperCounter> active = HopperCounter.active();
                    if (active.isEmpty()) {
                        return say(ctx, Config.HOPPER_COUNTERS.get()
                                ? "Счётчики включены, но предметов ещё не было. Направьте воронку в шерсть"
                                : "Счётчики выключены. Включить: /counter on (нужны права оператора)");
                    }
                    for (HopperCounter counter : active) {
                        send(ctx, counter.report(ctx.getSource().getServer()));
                    }
                    return 1;
                })
                .then(Commands.literal("on").requires(Config::isOp).executes(ctx -> toggle(ctx, true)))
                .then(Commands.literal("off").requires(Config::isOp).executes(ctx -> toggle(ctx, false)))
                .then(Commands.literal("reset").requires(Config::canManage).executes(ctx -> {
                    HopperCounter.clearAll();
                    return say(ctx, "Все счётчики сброшены");
                }));
        for (DyeColor color : DyeColor.values()) {
            root.then(Commands.literal(color.getName())
                    .executes(ctx -> send(ctx, HopperCounter.get(color).report(ctx.getSource().getServer())))
                    .then(Commands.literal("reset").requires(Config::canManage).executes(ctx -> {
                        HopperCounter.get(color).reset();
                        return say(ctx, "Счётчик " + color.getName() + " сброшен");
                    })));
        }
        return root;
    }

    private static int toggle(CommandContext<CommandSourceStack> ctx, boolean enabled) {
        Config.HOPPER_COUNTERS.set(enabled);
        Config.HOPPER_COUNTERS.save();
        return say(ctx, enabled
                ? "Счётчики включены. Внимание: воронки, направленные в шерсть, теперь УНИЧТОЖАЮТ предметы"
                : "Счётчики выключены, шерсть снова обычная");
    }

    private static LiteralArgumentBuilder<CommandSourceStack> farm() {
        return Commands.literal("farm").then(topicHelp("farm")).requires(Config::canManage)
                .executes(ctx -> {
                    if (FarmTracker.all().isEmpty()) {
                        return say(ctx, "Ферм нет. Встаньте в центр фермы и введите /farm start <имя> [радиус]");
                    }
                    for (FarmTracker.Farm farm : FarmTracker.all()) {
                        send(ctx, List.of(farm.brief(ctx.getSource().getServer())));
                    }
                    return 1;
                })
                .then(Commands.literal("start").then(Commands.argument("name", StringArgumentType.word())
                        .executes(ctx -> startAround(ctx, DEFAULT_RADIUS))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(1, 256))
                                .executes(ctx -> startAround(ctx, IntegerArgumentType.getInteger(ctx, "radius"))))))
                .then(Commands.literal("area").then(Commands.argument("name", StringArgumentType.word())
                        .then(Commands.argument("from", BlockPosArgument.blockPos())
                                .then(Commands.argument("to", BlockPosArgument.blockPos())
                                        .executes(ctx -> start(ctx, BlockPosArgument.getSpawnablePos(ctx, "from"),
                                                BlockPosArgument.getSpawnablePos(ctx, "to")))))))
                .then(farmAction("report", (ctx, farm) -> send(ctx, FarmTracker.report(ctx.getSource().getServer(), farm))))
                .then(farmAction("reset", (ctx, farm) -> {
                    FarmTracker.restart(ctx.getSource().getServer(), farm);
                    say(ctx, "Замер " + farm.name + " начат заново");
                }))
                .then(farmAction("stop", (ctx, farm) -> {
                    FarmTracker.stop(ctx.getSource().getServer(), farm);
                    send(ctx, FarmTracker.report(ctx.getSource().getServer(), farm));
                }))
                .then(farmAction("remove", (ctx, farm) -> {
                    FarmTracker.remove(farm);
                    say(ctx, "Ферма " + farm.name + " удалена из замеров");
                }));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> farmAction(String action,
            BiConsumer<CommandContext<CommandSourceStack>, FarmTracker.Farm> body) {
        return Commands.literal(action).then(Commands.argument("name", StringArgumentType.word())
                .suggests((ctx, builder) -> {
                    for (FarmTracker.Farm farm : FarmTracker.all()) {
                        if (farm.name.startsWith(builder.getRemaining())) {
                            builder.suggest(farm.name);
                        }
                    }
                    return builder.buildFuture();
                })
                .executes(ctx -> {
                    String name = StringArgumentType.getString(ctx, "name");
                    FarmTracker.Farm farm = FarmTracker.get(name);
                    if (farm == null) {
                        ctx.getSource().sendFailure(Component.literal("Нет фермы с именем " + name));
                        return 0;
                    }
                    body.accept(ctx, farm);
                    return 1;
                }));
    }

    private static int startAround(CommandContext<CommandSourceStack> ctx, int radius) {
        BlockPos center = BlockPos.containing(ctx.getSource().getPosition());
        return start(ctx, center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius));
    }

    private static int start(CommandContext<CommandSourceStack> ctx, BlockPos from, BlockPos to) {
        CommandSourceStack source = ctx.getSource();
        FarmTracker.Farm farm = FarmTracker.start(source.getServer(), StringArgumentType.getString(ctx, "name"),
                source.getLevel().dimension(), from, to);
        return say(ctx, "Замер " + farm.name + " начат: "
                + farm.minX + " " + farm.minY + " " + farm.minZ + " → " + farm.maxX + " " + farm.maxY + " " + farm.maxZ
                + ". Отчёт: /farm report " + farm.name);
    }

    private static int send(CommandContext<CommandSourceStack> ctx, List<Component> lines) {
        for (Component line : lines) {
            ctx.getSource().sendSuccess(() -> line, false);
        }
        return 1;
    }

    private static int say(CommandContext<CommandSourceStack> ctx, String message) {
        return send(ctx, List.of(Component.literal(message)));
    }
}
