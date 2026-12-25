package dev.farmscope;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.neoforged.neoforge.common.ModConfigSpec;

final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    static final ModConfigSpec.BooleanValue HOPPER_COUNTERS = BUILDER
            .comment("Hoppers pointing into wool DESTROY their items and count them. Toggle in game: /counter on|off")
            .define("hopperCounters", false);

    static final ModConfigSpec.BooleanValue OPS_ONLY = BUILDER
            .comment("If true, /farm and counter resets need operator permissions. Recommended on public servers.")
            .define("opsOnly", false);

    static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {}

    static boolean isOp(CommandSourceStack source) {
        return Commands.LEVEL_GAMEMASTERS.check(source.permissions());
    }

    static boolean canManage(CommandSourceStack source) {
        return SPEC.isLoaded() && !OPS_ONLY.get() || isOp(source);
    }
}
