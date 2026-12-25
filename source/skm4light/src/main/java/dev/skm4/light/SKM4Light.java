package dev.skm4.light;

import com.mojang.logging.LogUtils;
import dev.skm4.light.client.LightClient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(SKM4Light.ID)
public final class SKM4Light {
    public static final String ID = "skm4light";
    public static final Logger LOG = LogUtils.getLogger();

    public SKM4Light(ModContainer mod, Dist dist) {
        NeoForge.EVENT_BUS.addListener(Leftovers::found);
        if (dist.isClient()) LightClient.start(mod);
    }
}
