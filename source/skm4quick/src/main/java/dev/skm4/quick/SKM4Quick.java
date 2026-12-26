package dev.skm4.quick;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;

/** Everything happens in the mixins; this only holds the log. */
@Mod(value = "skm4quick", dist = Dist.CLIENT)
public final class SKM4Quick {
    public static final Logger LOG = LogUtils.getLogger();
}
