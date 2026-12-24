package dev.skm4.intro.client.scene;

import dev.skm4.intro.client.Scene;
import dev.skm4.intro.client.View;
import net.minecraft.world.phys.Vec3;

public final class Compiler extends Scene {
    public Compiler(float from, float to) { super("compiler", from, to); }

    @Override protected View camera(float t) {
        Vec3 h = set.stage.heart;
        float a = t * 0.1F;
        return View.at(h.add(Math.cos(a) * 30, 20, Math.sin(a) * 30), h, 60);
    }

    @Override protected float sun(float t) { return 17500; }
}
