package dev.skm4.portal;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import org.slf4j.Logger;

@Mod(SKM4Portal.ID)
public final class SKM4Portal {
    public static final String ID = "skm4portal";
    public static final Logger LOG = LogUtils.getLogger();

    public SKM4Portal(IEventBus bus, ModContainer mod) {
        mod.registerConfig(ModConfig.Type.COMMON, PortalConfig.SPEC);
        bus.addListener(PortalNet::register);
        Arrivals.register();
        PortalCommand.register();
        if (FMLEnvironment.dist == Dist.CLIENT) dev.skm4.portal.client.Scenes.register();
    }

    static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(ID, path); }
}
