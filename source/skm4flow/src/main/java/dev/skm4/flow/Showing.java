package dev.skm4.flow;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** A whole entrance at one place: for the stage where somebody tries it on, and for the pictures without the game (src/lab). */
final class Showing {
    /** What comes after the figure stands there. Not with a special entrance: that has its own end. */
    private static final int REST = 94;

    static int length(Outfit o) { return out(o) + o.scene().exit().before + o.scene().exit().after - (o.scene().exit() == Scene.NONE ? Bodies.GATHER : 0); }

    /** When the way out begins: a special entrance is shown together with how one leaves with it. */
    static int out(Outfit o) { return o.scene().before + (o.scene() == Scene.NONE ? REST : o.scene().leaves() ? o.scene().after : o.scene().after + 24); }

    /** What is played in this moment of a showing: the way in, or the way out from `out` on. */
    static Outfit played(Outfit o, float ticks) { return o.scene().exit() != Scene.NONE && ticks >= out(o) ? new Outfit(o.wind(), o.reveal(), o.mark(), o.scene().exit()) : o; }

    /** For the lab: how much room a scene has. */
    static Room room = Room.OPEN;
    static String who = "PLAYER";
    /** The ground of the stage: what it is made of, and how its pixels lie. */
    static int here = Tex.SMOOTH_STONE.cell;
    static float turned;
    private static final Scene.Set SET = new Scene.Set();
    /** The stage is seen a little from above, so that what lies on the ground can be seen. */
    private static final float TILT = 17;

    private Showing() {}

    /** Where the corners go. Each one is finished before the next begins. */
    interface Layers {
        VertexConsumer skin();
        VertexConsumer wind(Style s);
        VertexConsumer solid();
        VertexConsumer soft();
        /** The same two for the special entrances. */
        VertexConsumer pixels(boolean soft);
        void done();
    }

    /** The stage shows an admin the gold that everybody will see at the join. */
    static boolean admin;

    /** Puts the pose where the game puts a player model, in skin pixels. The pose stands at the feet, blocks, y up. */
    static void model(PoseStack ps, float yaw) {
        ps.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        ps.scale(-0.9375F, -0.9375F, 0.9375F);
        ps.translate(0, -1.501F, 0);
        ps.scale(1 / 16F, 1 / 16F, 1 / 16F);
    }

    static void solid(PoseStack ps, Layers l, Skin.Cell[] cells, Outfit o, float ticks, float yaw, float headYaw, int light, Skin.Stance stance) {
        Scene scene = o.scene();
        int length = length(o), land = scene.before;
        // Nobody stands there any more, also in the pause before it begins again.
        boolean left = scene.leaves() && ticks >= land;
        boolean plays = ticks >= 0 && ticks < length, in = plays && ticks < land, special = scene != Scene.NONE, scened = special && plays && ticks < land + scene.after;
        float t = in ? ticks / land : ticks - land, pop = ticks - land;
        Scene.Set set = scened ? open(ps, o, ticks, yaw, light) : null;
        if (scened) {
            scene.ground(ps, l.pixels(true), set);
            l.done();
            Scene.done();
            ps.popPose();
        }
        if (plays && !special && !in && o.mark() != Mark.NONE) {
            // The stage has less time than the ground outside.
            float m = ticks < length - 16 ? pop : Mark.LIFE - 40 + (ticks - length + 16) / 16 * 40;
            o.mark().draw(ps, l.soft(), m, yaw, light, o.wind().light(admin), o.wind().trim);
            l.done();
        }
        ps.pushPose();
        if (plays && !special && !in && pop < 12) { float s = 0.2F * (float) Math.exp(-pop * 0.35) * Mth.cos(pop * 1.25F); ps.scale(1 + s, 1 - s, 1 + s); }
        if (in && scened) {
            ps.mulPose(Axis.YP.rotationDegrees(-yaw));
            scene.cut(ps, set);
            if (!set.doll.gone) doll(ps, l.skin(), cells, set.doll, light);
        } else if (!left) {
            model(ps, yaw);
            Skin.draw(ps, l.skin(), cells, in ? o.wind().form(t) : Skin.STILL, light, stance, Skin.Look.PLAIN);
        }
        l.done();
        Scene.done();
        ps.popPose();
        if (!plays) return;
        if (scened) {
            open(ps, o, ticks, yaw, light);
            scene.solid(ps, l.pixels(false), set);
            l.done();
            Scene.done();
            ps.popPose();
        }
        if (!special) {
            o.wind().solid(ps, l.wind(o.wind()), in ? Petals.Act.GATHER : Petals.Act.FALL, t, admin, light, false);
            l.done();
        }
        if (!in && !special) {
            Reveal.few = false;
            o.reveal().draw(ps, l.solid(), pop, yaw, headYaw, 0, light, o.wind().light(admin), o.wind().trim);
            l.done();
        }
        if (scened) {
            open(ps, o, ticks, yaw, light);
            scene.soft(ps, l.pixels(true), set);
            l.done();
            Scene.done();
            ps.popPose();
        }
    }

    /** The pose of a scene, and the moment. To be closed with popPose. */
    private static Scene.Set open(PoseStack ps, Outfit o, float ticks, float yaw, int light) {
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-yaw));
        SET.light = light;
        SET.name = who;
        SET.here = here;
        SET.turned = turned;
        SET.seed = 7;
        return SET.at(o.scene(), ticks, room, ps);
    }

    /** The figure of a scene. ps: the pose of the scene. */
    static void doll(PoseStack ps, VertexConsumer vc, Skin.Cell[] cells, Doll d, int light) {
        ps.pushPose();
        d.place(ps);
        Doll.model(ps);
        Skin.draw(ps, vc, cells, d.cubes(), d.lit < 1 ? light : Parts.lit(light, Math.min(15, (int) d.lit)), d.st, Skin.Look.PLAIN);
        ps.popPose();
    }

    /** The walls and shafts of light of a scene. */
    static void rays(PoseStack ps, VertexConsumer vc, Outfit o, float ticks, float yaw, float strength) {
        Scene scene = o.scene();
        if (!scene.rays() || ticks < 0 || ticks >= scene.before + scene.after) return;
        scene.rays(ps, vc, open(ps, o, ticks, yaw, Parts.BRIGHT), strength);
        Scene.done();
        ps.popPose();
    }

    static void light(PoseStack ps, VertexConsumer vc, Skin.Cell[] cells, Outfit o, float ticks, float yaw, float unit, float strength) {
        Scene scene = o.scene();
        if (ticks < 0 || ticks >= length(o)) return;
        boolean in = ticks < scene.before;
        float t = in ? ticks / scene.before : ticks - scene.before;
        if (scene != Scene.NONE && ticks < scene.before + scene.after) {
            Scene.Set s = open(ps, o, ticks, yaw, Parts.BRIGHT);
            scene.shine(ps, vc, s, unit, strength);
            Scene.done();
            ps.popPose();
        }
        if (scene != Scene.NONE) return;
        if (in) {
            ps.pushPose();
            model(ps, yaw);
            Skin.halo(ps, vc, cells, o.wind()::form, t, unit * 0.9375F / 16, o.wind().light(admin), strength);
            ps.popPose();
        }
        o.wind().shine(ps, vc, in ? Petals.Act.GATHER : Petals.Act.FALL, t, admin, unit, strength, false);
        if (in) return;
        o.wind().wave(ps, vc, t, admin, strength);
        o.reveal().shine(ps, vc, t, yaw, unit, strength, o.wind().light(admin), o.wind().trim);
        // The bloom of the moment itself.
        ps.pushPose();
        ps.translate(0, 1, 0);
        Glow.add(ps, vc, unit * (1.7F + 2.2F * Flow.out(t / 6)), o.wind().light(admin), 0.7F * (float) Math.exp(-t * 0.3) * strength);
        ps.popPose();
    }

    // ---- in a screen --------------------------------------------------------------------------------

    private record Screen(MultiBufferSource.BufferSource buffers, PlayerSkin who) implements Layers {
        @Override public VertexConsumer skin() { return buffers.getBuffer(RenderType.entityCutoutNoCull(who.texture())); }
        @Override public VertexConsumer wind(Style s) { return buffers.getBuffer(s.type()); }
        @Override public VertexConsumer solid() { return buffers.getBuffer(Parts.solid()); }
        @Override public VertexConsumer soft() { return buffers.getBuffer(Parts.soft()); }
        @Override public VertexConsumer pixels(boolean soft) { return buffers.getBuffer(soft ? Sheet.soft() : Sheet.solid()); }
        @Override public void done() { buffers.endBatch(); }
    }

    /** The pose is blocks with y up afterwards, seen from the front and a little from above. */
    private static PoseStack begin(GuiGraphics g, float x, float y, float block, float tilt, float z) {
        g.flush();
        PoseStack ps = g.pose();
        ps.pushPose();
        base = ps.last();
        ps.translate(x, y, z);
        ps.scale(block, -block, block);
        ps.mulPose(Axis.XP.rotationDegrees(tilt));
        RenderSystem.setShaderLights(new Vector3f(-0.35F, -0.55F, 0.8F).normalize(), new Vector3f(0.5F, -0.2F, 0.85F).normalize());
        Glow.faceScreen();
        return ps;
    }

    private static PoseStack.Pose base;

    private static void end(PoseStack ps) {
        Scene.done();
        // Also what is left open when something went wrong.
        while (ps.last() != base && !ps.clear()) ps.popPose();
        ps.popPose();
        Lighting.setupFor3DItems();
    }

    static void stage(GuiGraphics g, float x, float feet, float block, float yaw, PlayerSkin skin, Outfit whole, float at) {
        Outfit o = played(whole, at);
        float ticks = o == whole ? at : at - out(whole);
        // What is wide has to be further away.
        float shown = ticks < 0 || ticks >= length(o) ? 1 : Math.min(1, 5 / o.scene().wide()), k = 1 - (1 - shown) * (o.scene().leaves() ? Flow.smooth(ticks / 8) : 1 - Flow.smooth((ticks - o.scene().before - o.scene().after + 8) / 12));
        PoseStack ps = begin(g, x, feet, block * k, TILT, 300);
        var me = net.minecraft.client.Minecraft.getInstance().player;
        admin = me != null && Admins.KNOWN.contains(me.getUUID());
        who = net.minecraft.client.Minecraft.getInstance().getUser().getName().toUpperCase(java.util.Locale.ROOT);
        try {
            Layers l = new Screen(g.bufferSource(), skin);
            float breath = Mth.sin((float) (Flow.now() / 900));
            Skin.Stance st = Skin.Stance.head(0, 0);
            if (ticks >= o.scene().before || ticks < 0) { st.lift = 3 + breath * 1.5F; st.leftOut = 3 + breath * 1.5F; st.rightSwing = breath * 2; st.leftSwing = -breath * 2; }
            solid(ps, l, Skin.cells(skin), o, ticks, yaw, yaw, Parts.BRIGHT, st);
            float strength = Glow.strength();
            if (strength > 0) {
                RenderType type = o.scene() == Scene.NONE ? Glow.TYPE : Glow.PIXEL;
                light(ps, g.bufferSource().getBuffer(type), Skin.cells(skin), o, ticks, yaw, block * k, strength);
                g.bufferSource().endBatch(type);
                if (o.scene().rays()) for (RenderType ray : new RenderType[] {Glow.TINT, Glow.RAY}) {
                    Glow.tint = ray == Glow.TINT;
                    rays(ps, g.bufferSource().getBuffer(ray), o, ticks, yaw, strength);
                    g.bufferSource().endBatch(ray);
                }
            }
        } finally {
            Glow.tint = false;
            admin = false;
            end(ps);
        }
    }

    static void icon(GuiGraphics g, float x, float y, float size, String id, float ticks) {
        Reveal r = Reveal.find(id);
        Mark m = Mark.find(id);
        Scene scene = Scene.find(id);
        if (scene != Scene.NONE) {
            PoseStack ps = begin(g, x, y, size, 0, 120);
            try {
                Scene.surfaces(ps, Math.max(0, ticks), 0, 0, 0, Tex.DIRT.cell);
                scene.icon(ps, g.bufferSource().getBuffer(Sheet.solid()), ticks);
                g.bufferSource().endBatch();
            } finally {
                Scene.done();
                end(ps);
            }
            return;
        }
        boolean wind = r == Reveal.NONE && m == Mark.NONE;
        if (wind && Style.find(id) == Style.PETALS && !id.equalsIgnoreCase("petals")) return;
        PoseStack ps = begin(g, x, y, size, wind ? 0 : m != Mark.NONE ? 52 : 12, 120);
        try {
            Style s = wind ? Style.find(id) : null;
            VertexConsumer vc = g.bufferSource().getBuffer(m != Mark.NONE ? Parts.soft() : wind ? s.type() : Parts.solid());
            if (wind) picture(ps, vc, s, ticks); else picture(ps, vc, r, m, ticks);
            g.bufferSource().endBatch();
            float strength = Glow.strength();
            if (strength > 0 && wind) {
                shine(ps, g.bufferSource().getBuffer(Glow.TYPE), s, ticks, size, strength);
                g.bufferSource().endBatch(Glow.TYPE);
            }
        } finally {
            end(ps);
        }
    }

    // ---- the small pictures: everything within half a unit around the origin -----------------------------

    /** Three of what flies in this wind: place, size, turn. */
    private static final float[][] THREE = {{-0.02F, 0.02F, 0.3F, 0.15F}, {-0.32F, 0.24F, 0.17F, -0.5F}, {0.31F, -0.24F, 0.19F, 0.6F}};

    static void picture(PoseStack ps, VertexConsumer vc, Style s, float ticks) {
        float t = Math.max(0, ticks);
        if (s == Style.DRAGONFIRE || s == Style.BUBBLES || s == Style.KETUPAT) { Winds.icon(s, ps, vc, t); return; }
        if (s == Style.CODEFALL) {
            for (int i = 0; i < 12; i++) {
                ps.pushPose();
                ps.translate(-0.33F + i % 4 * 0.22F, 0.3F - i / 4 * 0.3F + ((i % 4) % 2 == 0 ? 0 : -0.08F), 0);
                Parts.upright(ps.last(), vc, Parts.GLYPH + (i * 5 + (int) (t * 0.3F + i % 3)) % Parts.GLYPHS, 0.13F, 0.13F, Parts.BRIGHT, 0xFF000000 | (i / 4 == 2 ? 0xE8FFF0 : i / 4 == 1 ? 0x2BFF6E : 0x14A845));
                ps.popPose();
            }
            return;
        }
        for (int i = 2; i >= 0; i--) {
            float[] p = THREE[i];
            float turn = p[3] + 0.25F * Mth.sin(t * 0.25F + i * 2), k = switch (s) { case KITES, PAPERS -> i == 0 ? 1.25F : 0.8F; case THUNDER, FIREFLIES -> i == 0 ? 1.35F : 0.9F; case SANDSTORM -> 1.35F; default -> 1; };
            ps.pushPose();
            ps.translate(p[0], p[1] + 0.03F * Mth.sin(t * 0.2F + i), -0.05F * i);
            ps.mulPose(Axis.ZP.rotation(s == Style.THUNDER ? 0 : turn));
            ps.scale(p[2] * k, p[2] * k, p[2] * k);
            if (s == Style.PETALS) {
                ps.mulPose(Axis.XP.rotation(Mth.HALF_PI - 0.5F));
                Petals.one(ps, vc, i);
            } else {
                int cell = switch (s) { case SANDSTORM -> Parts.SAND; case FIREFLIES -> Parts.FLY; case PAPERS -> Parts.PAPER; case THUNDER -> Parts.CLOUD; case KITES -> Parts.KITE; default -> i == 0 ? Parts.PACKET : Parts.COIN; };
                int c = switch (s) { case SANDSTORM -> i == 1 ? 0xC99A55 : 0xF3DDA8; case FIREFLIES -> 0xE8FF8A; case THUNDER -> i == 0 ? 0x8D97B0 : 0x5E6880; default -> 0xFFFFFF; };
                Parts.upright(ps.last(), vc, cell, s == Style.PAPERS ? 0.76F : 1, 1, Parts.BRIGHT, 0xFF000000 | c);
            }
            ps.popPose();
        }
    }

    static void picture(PoseStack ps, VertexConsumer vc, Reveal r, Mark m, float ticks) {
        if (m != Mark.NONE) {
            float half = switch (m) { case HOPSCOTCH -> 2.75F; case BATIK -> 2.1F; default -> 1.8F; }, k = 0.5F / half;
            ps.scale(k, k, k);
            // One reads it from the other side.
            if (m == Mark.HOPSCOTCH) ps.translate(0, 0, 3.25F);
            m.draw(ps, vc, ticks < 0 ? 60 : ticks % 70, m == Mark.HOPSCOTCH ? 180 : 0, Parts.BRIGHT, 0xFFFFFF, m == Mark.BATIK ? 0xFFC53A : 0xFFD76A);
            return;
        }
        boolean wings = r == Reveal.WINGS, bell = r == Reveal.FIRSTBELL;
        float k = wings ? 0.24F : bell ? 0.42F : r == Reveal.LIONHEAD ? 0.62F : 0.8F, up = wings ? 1.42F : bell ? 2.5F : r == Reveal.LIONHEAD ? 1.82F : 1.85F;
        ps.scale(k, k, k);
        ps.translate(0, -up, 0);
        if (!bell) {
            // A plain head to wear it, from the back for wings.
            ps.pushPose();
            ps.mulPose(Axis.YP.rotationDegrees(wings ? 205 : -25));
            Parts.box(ps, vc, -0.234F, 1.406F, -0.234F, 0.234F, 1.875F, 0.234F, Parts.BRIGHT, 0x8A8F9C);
            Parts.box(ps, vc, -0.234F, 0.7F, -0.117F, 0.234F, 1.406F, 0.117F, Parts.BRIGHT, 0x747986);
            ps.popPose();
        }
        Reveal.few = false;
        r.draw(ps, vc, ticks < 0 ? r == Reveal.HORNS ? 30 : 27 : ticks % Reveal.LIFE, wings ? 155 : 25, 25, 0, Parts.BRIGHT, 0x9CC8FF, 0xFFCB3D);
    }

    static void shine(PoseStack ps, VertexConsumer vc, Style s, float ticks, float unit, float strength) {
        float t = Math.max(0, ticks), beat = 0.85F + 0.15F * Mth.sin(t * 0.3F);
        if (s == Style.THUNDER) {
            Vector3f a = new Vector3f(0.02F, -0.02F, 0.1F), b = new Vector3f();
            for (float[] p : new float[][] {{-0.09F, -0.2F}, {0.05F, -0.22F}, {-0.06F, -0.46F}}) {
                Glow.line(ps, vc, a, b.set(p[0], p[1], 0.1F), 0.1F, 0x86A8FF, 0.6F * beat * strength);
                Glow.line(ps, vc, a, b, 0.035F, 0xFFF6C0, beat * strength);
                a.set(b);
            }
        } else if (s == Style.FIREFLIES) {
            for (float[] p : THREE) { ps.pushPose(); ps.translate(p[0], p[1], 0.1F); Glow.add(ps, vc, unit * p[2] * 1.5F, s.light, 0.7F * beat * strength); ps.popPose(); }
        } else Glow.add(ps, vc, unit * 0.5F, s.light, 0.22F * beat * strength);
    }
}
