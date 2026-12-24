package dev.skm4.core.client;

import dev.skm4.core.SKM4Core;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** Client-only entry point. Runs during mod construction, before the first resource load. */
@Mod(value = SKM4Core.MODID, dist = Dist.CLIENT)
public final class SKM4CoreClient {
    public SKM4CoreClient(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        ResourcePackOrderFix.apply();
        SchoolMenu.register();
        KeyDefaultsFix.register();
        KeyGuide.register(modBus);
        ClientConfig.register();
        GerakClient.register();
        TabMenu.register();
        VehicleSounds.register();
        DashCam.register();
        JoinIntro.register();
    }
}
