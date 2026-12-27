package dev.farmscope;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod(FarmScope.MODID)
public class FarmScope {
    public static final String MODID = "farmscope";

    public FarmScope(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        modBus.addListener(this::registerCapabilities);
        NeoForge.EVENT_BUS.register(this);
    }

    /** Wool acts as a counting item sink. This is what lets a hopper "push" into it, without any mixins. */
    private void registerCapabilities(RegisterCapabilitiesEvent event) {
        for (DyeColor color : DyeColor.values()) {
            Block wool = Blocks.WOOL.pick(color);
            event.registerBlock(Capabilities.Item.BLOCK, (level, pos, state, blockEntity, side) -> {
                if (!(level instanceof ServerLevel serverLevel) || !Config.HOPPER_COUNTERS.get()) {
                    return null;
                }
                return new CounterSink(serverLevel, pos.immutable(), side, HopperCounter.get(color));
            }, wool);
        }
    }

    @SubscribeEvent
    public void onCommands(RegisterCommandsEvent event) {
        ModCommands.register(event.getDispatcher());
    }

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        Hud.tick(event.getServer());
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        // Important in singleplayer: the JVM outlives the world.
        FarmTracker.clear();
        HopperCounter.clearAll();
        Hud.clear();
        GolemWatch.clear();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (event.getEntity() instanceof IronGolem golem) {
            GolemWatch.onSpawn(level, golem);
        }
        if (FarmTracker.isIdle()) {
            return;
        }
        if (event.getEntity() instanceof ItemEntity item) {
            FarmTracker.onItem(level, item);
        } else if (event.getEntity() instanceof Mob mob) {
            FarmTracker.onSpawn(level, mob);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (!FarmTracker.isIdle() && entity instanceof Mob && entity.level() instanceof ServerLevel level) {
            FarmTracker.onDeath(level, entity);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onExperience(LivingExperienceDropEvent event) {
        LivingEntity entity = event.getEntity();
        if (!FarmTracker.isIdle() && entity.level() instanceof ServerLevel level) {
            FarmTracker.onExperience(level, entity, event.getDroppedExperience());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onEntityTickStart(EntityTickEvent.Pre event) {
        if (!FarmTracker.isIdle() && event.getEntity().level() instanceof ServerLevel) {
            FarmTracker.beginEntityTick(event.getEntity());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onEntityTickEnd(EntityTickEvent.Post event) {
        if (!FarmTracker.isIdle() && event.getEntity().level() instanceof ServerLevel level) {
            FarmTracker.endEntityTick(level, event.getEntity());
        }
    }
}
