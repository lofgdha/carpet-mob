package dev.farmscope.client;

import dev.farmscope.FarmScope;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client-only entry point; never loaded on a dedicated server. */
@Mod(value = FarmScope.MODID, dist = Dist.CLIENT)
public class FarmScopeClient {
    public FarmScopeClient(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        modBus.addListener(FarmScopeClient::registerLayers);
        NeoForge.EVENT_BUS.addListener(FarmScopeClient::addPauseButton);
    }

    private static void registerLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(Identifier.fromNamespaceAndPath(FarmScope.MODID, "entities"), new EntityWindow());
    }

    private static void addPauseButton(ScreenEvent.Init.Post event) {
        // F3+Esc pauses without a menu, so there are no buttons to join.
        if (event.getScreen() instanceof PauseScreen pause
                && event.getListenersList().stream().anyMatch(widget -> widget instanceof Button)) {
            event.addListener(Button.builder(Component.literal("FarmScope"),
                    button -> Minecraft.getInstance().gui.setScreen(new FarmScopeScreen(pause)))
                    .bounds(4, 4, 80, 20).build());
        }
    }
}
