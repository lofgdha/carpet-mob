package dev.farmscope;

import java.util.Locale;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.Item;

final class Text {
    private Text() {}

    static MutableComponent of(String text, ChatFormatting color) {
        return Component.literal(text).withStyle(color);
    }

    static MutableComponent gray(String text) {
        return of(text, ChatFormatting.GRAY);
    }

    static MutableComponent white(String text) {
        return of(text, ChatFormatting.WHITE);
    }

    static MutableComponent title(String text) {
        return of(text, ChatFormatting.GOLD);
    }

    static MutableComponent item(Item item) {
        return Component.translatable(item.getDescriptionId()).withStyle(ChatFormatting.AQUA);
    }

    static String num(double value) {
        return String.format(Locale.ROOT, value >= 100 ? "%.0f" : "%.1f", value);
    }

    static String ms(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    static String minutes(long ticks) {
        return String.format(Locale.ROOT, "%.1f мин", ticks / 1200.0);
    }

    /** Green below 60% of the limit, yellow up to the limit, red at or above it. */
    static ChatFormatting load(double value, double limit) {
        return value >= limit ? ChatFormatting.RED : value >= limit * 0.6 ? ChatFormatting.YELLOW : ChatFormatting.GREEN;
    }
}
