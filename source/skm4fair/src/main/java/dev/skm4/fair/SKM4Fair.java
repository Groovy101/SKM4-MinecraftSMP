package dev.skm4.fair;

import com.mojang.logging.LogUtils;
import dev.skm4.fair.server.FairServer;
import java.nio.file.Path;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(SKM4Fair.MODID)
public final class SKM4Fair {
    public static final String MODID = "skm4fair";
    public static final Logger LOG = LogUtils.getLogger();

    public SKM4Fair(IEventBus modBus) {
        modBus.addListener(FairNet::register);
        FairServer.register(NeoForge.EVENT_BUS);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }

    public static Path gameDir() {
        return FMLPaths.GAMEDIR.get().toAbsolutePath().normalize();
    }
}
