package dev.farmscope.client;

import java.util.List;

import dev.farmscope.EntityCensus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.gui.GuiLayer;

/** Panel in the top left corner. It counts what the client can see, so it works on any server. */
final class EntityWindow implements GuiLayer {
    private static final long REFRESH_NANOS = 500_000_000L;
    private static final int LINE_HEIGHT = 10;
    private static final int MAX_ROWS = 8;

    private List<Component> lines = List.of();
    private long lastRefresh;
    private int lastRadius;

    @Override
    public void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientConfig.WindowMode mode = ClientConfig.WINDOW.get();
        if (minecraft.level == null || minecraft.player == null || mode == ClientConfig.WindowMode.OFF
                || mode == ClientConfig.WindowMode.TAB && !minecraft.options.keyPlayerList.isDown()) {
            return;
        }
        long now = System.nanoTime();
        int radius = ClientConfig.RADIUS.get();
        if (lines.isEmpty() || now - lastRefresh > REFRESH_NANOS || radius != lastRadius) {
            var player = minecraft.player;
            lines = EntityCensus.count(minecraft.level.entitiesForRendering(), player,
                    player.getX(), player.getY(), player.getZ(), radius).lines(MAX_ROWS);
            lastRefresh = now;
            lastRadius = radius;
        }
        int width = 0;
        for (Component line : lines) {
            width = Math.max(width, minecraft.font.width(line));
        }
        graphics.fill(4, 4, 12 + width, 10 + lines.size() * LINE_HEIGHT, 0xA0000000);
        int y = 8;
        for (Component line : lines) {
            graphics.text(minecraft.font, line, 8, y, 0xFFFFFFFF, true);
            y += LINE_HEIGHT;
        }
    }
}
