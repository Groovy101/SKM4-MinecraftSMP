package dev.skm4.intro;

import com.mojang.logging.LogUtils;
import dev.skm4.intro.client.Intro;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

@Mod(SKM4Intro.ID)
public final class SKM4Intro {
    public static final String ID = "skm4intro";
    public static final Logger LOG = LogUtils.getLogger();
    /** Raise this when the film changes so much that everybody should see it once more, for example when the school stands. */
    public static final int EDITION = 1;

    public SKM4Intro(IEventBus modBus, Dist dist) {
        modBus.addListener(IntroNet::register);
        IntroServer.register();
        if (dist.isClient()) Intro.register();
    }

    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(ID, path); }
}
