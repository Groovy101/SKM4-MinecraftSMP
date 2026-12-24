package dev.skm4.props;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

@Mod(SKM4Props.MODID)
public final class SKM4Props {
    public static final String MODID = "skm4props";
    public static final Logger LOG = LogUtils.getLogger();

    public SKM4Props(IEventBus modBus) {
        modBus.addListener(PropNet::register);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
