package dev.skm4.peek;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/** Shows what other players are doing: a live hologram of the screen they have open, with their hand moving over it. */
@Mod(SKM4Peek.ID)
public class SKM4Peek {
    public static final String ID = "skm4peek";
    public static final Logger LOG = LogUtils.getLogger();

    public SKM4Peek(IEventBus bus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, PeekRules.SPEC);
        bus.addListener(Net::register);
        NeoForge.EVENT_BUS.register(PeekServer.class);
    }
}
