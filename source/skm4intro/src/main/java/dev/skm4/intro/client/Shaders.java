package dev.skm4.intro.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.skm4.intro.SKM4Intro;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/** The film's own small graphics programs. One that a graphics card doesn't like is left out, and with it only the effect it is for. */
@EventBusSubscriber(modid = SKM4Intro.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
final class Shaders {
    private static final Map<String, ShaderInstance> READY = new HashMap<>();

    private Shaders() {}

    static ShaderInstance get(String name) { return READY.get(name); }

    @SubscribeEvent
    static void register(RegisterShadersEvent e) {
        READY.clear();
        for (String s : new String[]{"far", "half", "bright", "down", "up", "bokeh", "rays", "grade"}) load(e, "film_" + s, DefaultVertexFormat.BLIT_SCREEN);
        load(e, "letters", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);
    }

    private static void load(RegisterShadersEvent e, String name, VertexFormat format) {
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), SKM4Intro.id(name), format), s -> READY.put(name, s));
        } catch (Exception x) {
            SKM4Intro.LOG.warn("[SKM4 Intro] No {} on this computer: {}", name, x.toString());
        }
    }
}
