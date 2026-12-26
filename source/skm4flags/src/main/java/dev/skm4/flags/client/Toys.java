package dev.skm4.flags.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skm4.flags.Dial;
import dev.skm4.flags.FlagItem;
import dev.skm4.flags.Kind;
import dev.skm4.flags.Point;
import dev.skm4.flags.Spec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Items show their own design: in the inventory, on the ground and in the hand. Also the model in the designer. */
public final class Toys extends BlockEntityWithoutLevelRenderer {
    private static final Map<Spec, Toy> KNOWN = new LinkedHashMap<>(64, 0.75F, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Spec, Toy> e) { return size() > 256; }
    };

    /** A small piece without a world. middle and size: the box that it fills. */
    public record Toy(Look look, Vector3f middle, float wide, float high) {}

    Toys() { super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels()); }

    public static Toy toy(Spec s) { return KNOWN.computeIfAbsent(s, x -> make(x, 0)); }

    /** length: how long a line shall be, 0 for just enough to see what it is. */
    public static Toy make(Spec s, double length) {
        Kind k = s.kind();
        float w = s.blocks(Dial.WIDTH), h = s.blocks(Dial.HEIGHT);
        if (k.line) {
            double l = length > 0 ? length : switch (k) {
                case LETTERS -> Math.max(2, s.word().codePointCount(0, s.word().length()) > 4 ? 4 : Math.max(1, s.word().codePointCount(0, s.word().length()))) * (w + s.blocks(Dial.GAP)) + 0.15;
                case WIDE -> h * 2.2;
                case CORD -> 1.5;
                case LANTERNS -> 2 * w + Math.min(0.4F, s.blocks(Dial.GAP)) + 0.15;
                case CHAIN -> w * 4.6;
                default -> 3 * (w + Math.min(s.blocks(Dial.GAP), w)) + 0.15;
            };
            Spec t = length > 0 ? s : s.with(Dial.GAP, Math.min(s.get(Dial.GAP), k == Kind.LANTERNS ? 6 : s.get(Dial.WIDTH))).with(Dial.SLACK, k == Kind.WIDE ? 0 : k == Kind.CORD ? 60 : 22);
            if (length <= 0 && k == Kind.LETTERS && s.word().codePointCount(0, s.word().length()) > 4) t = t.with(s.word().substring(0, s.word().offsetByCodePoints(0, 4)));
            Vec3 a = new Vec3(0, 0, 0), b = new Vec3(l, 0, 0);
            float sag = (float) dev.skm4.flags.Curve.sag(a, b, t.get(Dial.SLACK)), drop = k == Kind.CORD ? 0 : k == Kind.CHAIN || k == Kind.BULBS ? w : k == Kind.LANTERNS ? h * 1.5F : h;
            return new Toy(new Look(t, List.of(new Point(a, a, Direction.UP), new Point(b, b, Direction.UP)), 0, 0), new Vector3f((float) l / 2, -(sag + drop) / 2, 0), (float) l, sag + drop);
        }
        Direction face = switch (k) { case HANGING -> Direction.SOUTH; case WALL -> Direction.EAST; case STREAMER -> Direction.DOWN; default -> Direction.UP; };
        Vec3 out = Vec3.atLowerCornerOf(face.getNormal());
        Point p = new Point(Vec3.ZERO, out.scale(-0.2), face);
        // For the picture of an item the pole is not taller than it needs to be.
        Spec t = length > 0 || k != Kind.POLE ? s : s.with(Dial.POLE, Math.min(s.get(Dial.POLE), s.get(Dial.HEIGHT) * 2 + 8)).with(Dial.HOIST, 100);
        float pole = t.blocks(Dial.POLE);
        return switch (k) {
            case POLE -> new Toy(new Look(t, List.of(p), 0, 0), new Vector3f(w / 2, pole / 2, 0), w + 0.2F, pole + 0.2F);
            case SMALL -> new Toy(new Look(t, List.of(p), 0, 0), new Vector3f(w / 2 - 0.03F, pole / 2, 0), w + 0.1F, pole + 0.05F);
            case WALL -> { float a = t.get(Dial.ANGLE) * Mth.DEG_TO_RAD, x = pole * Mth.cos(a), y = pole * Mth.sin(a); yield new Toy(new Look(t, List.of(p), -90, 0), new Vector3f(x / 2, (y - Math.max(0, h - y * 0.4F)) / 2, 0), x + 0.2F, y + Math.max(0, h - y * 0.4F) + 0.2F); }
            case HANGING -> new Toy(new Look(t, List.of(p), 0, 0), new Vector3f(0, -h / 2, 0), w + 0.25F, h + 0.15F);
            default -> new Toy(new Look(t, List.of(p), 0, 0), new Vector3f(0, -h / 2, 0), h * 0.5F, h);
        };
    }

    @Override public void renderByItem(ItemStack s, ItemDisplayContext c, PoseStack p, MultiBufferSource b, int light, int overlay) {
        if (!(s.getItem() instanceof FlagItem f)) return;
        Toy t = toy(FlagItem.spec(s));
        boolean gui = c == ItemDisplayContext.GUI, hand = c.firstPerson() || c == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || c == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        p.pushPose();
        p.translate(0.5F, 0.5F, 0.5F);
        if (hand && (f.kind == Kind.SMALL || f.kind == Kind.POLE)) {
            // Held by its pole, as somebody who waves it would.
            float k = f.kind == Kind.SMALL ? c.firstPerson() ? 0.75F : 1 : Math.min(1, 1.6F / t.high) * (c.firstPerson() ? 0.5F : 1);
            p.scale(k, k, k);
            if (c.firstPerson()) p.mulPose(Axis.YP.rotationDegrees(c == ItemDisplayContext.FIRST_PERSON_LEFT_HAND ? -15 : -20)); else { p.mulPose(Axis.XP.rotationDegrees(112)); p.mulPose(Axis.YP.rotationDegrees(90)); }
        } else {
            float k = (gui ? 0.96F : 0.9F) / Math.max(t.wide, t.high);
            if (hand && !c.firstPerson()) p.mulPose(Axis.YP.rotationDegrees(90));
            p.scale(k, k, k);
            p.translate(-t.middle.x, -t.middle.y, -t.middle.z);
        }
        if (hand && (f.kind == Kind.SMALL || f.kind == Kind.POLE)) p.translate(0, c.firstPerson() ? -0.3F : -0.35F, 0);
        // From the front, always.
        Vector3f eye = new Vector3f(t.middle).add(0, 0, 30);
        if (hand) eye = p.last().pose().invert(new org.joml.Matrix4f()).transformPosition(new Vector3f());
        float wind = gui ? 0.12F : 0.32F;
        Draw.piece(t.look.lit(light), p, b, eye, light, gui ? 0 : Wind.now, wind, 0.4F, 0.9F, gui ? 1 : 0);
        p.popPose();
    }
}
