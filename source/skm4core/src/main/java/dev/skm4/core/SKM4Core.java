package dev.skm4.core;

import com.mojang.logging.LogUtils;
import dev.skm4.core.courier.CourierEntity;
import dev.skm4.core.guard.GuardEntity;
import dev.skm4.core.net.SkmNetwork;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import org.slf4j.Logger;

/**
 * SKM4 Core: admin-only legendary weapons (event drops only), the courier newsletter, the gate guard and Hahamove parcels.
 */
@Mod(SKM4Core.MODID)
public class SKM4Core {
    public static final String MODID = "skm4core";
    public static final Logger LOG = LogUtils.getLogger();

    public SKM4Core(IEventBus modBus, ModContainer container) {
        dev.skm4.core.legendary.Restrictions.load();
        SkmRegistry.register(modBus);
        modBus.addListener(SkmNetwork::register);
        modBus.addListener(SKM4Core::attributes);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(ShutdownWatchdog::onServerStopped);
    }

    private static void attributes(EntityAttributeCreationEvent event) {
        event.put(SkmRegistry.COURIER.get(), CourierEntity.createAttributes().build());
        event.put(SkmRegistry.GUARD.get(), GuardEntity.createAttributes().build());
        event.put(SkmRegistry.HAHAMOVE_RIDER.get(), CourierEntity.createAttributes().build());
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
