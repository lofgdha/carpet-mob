package dev.farmscope.client;

import net.neoforged.neoforge.common.ModConfigSpec;

final class ClientConfig {
    enum WindowMode {
        TAB("по Tab"), ALWAYS("всегда"), OFF("выкл");

        final String label;

        WindowMode(String label) {
            this.label = label;
        }

        WindowMode next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    static final int MAX_RADIUS = 128;

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    static final ModConfigSpec.EnumValue<WindowMode> WINDOW = BUILDER
            .comment("When to show the entity window: while Tab is held, always, or never")
            .defineEnum("entityWindow", WindowMode.TAB);

    static final ModConfigSpec.IntValue RADIUS = BUILDER
            .comment("Entity window radius in blocks")
            .defineInRange("entityRadius", 32, 1, MAX_RADIUS);

    static final ModConfigSpec SPEC = BUILDER.build();

    private ClientConfig() {}
}
