package dev.skm4.flags.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skm4.flags.*;
import dev.skm4.flags.compat.Craft;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

import java.util.List;

/** What the player does with flags in the hand: the line that is being hung, and pointing at pieces that hang. */
public final class Hands {
    private Hands() {}

    private static Net.Begun begun = new Net.Begun(List.of(), 0, 48, 96);
    private static int slack;
    private static Hung aimed;
    /** The look that was copied last. */
    static Spec copied;
    private static Look preview;
    private static Vec3 previewTo;
    private static int previewSlack, previewPoints;
    private static Spec previewSpec;
    private static Component says;

    public static void begun(Net.Begun m) {
        if (m.points().isEmpty() || begun.points().isEmpty()) slack = m.slack();
        begun = m;
        preview = null;
    }
    static void forget() { begun = new Net.Begun(List.of(), 0, 48, 96); aimed = null; preview = null; }
    static boolean hanging() { return !begun.points().isEmpty(); }
    static Hung aimed() { return aimed; }

    /** Right click into the air: the designer. Not while a line is being hung, or every missed click would open it. */
    public static void open(InteractionHand hand) {
        Minecraft mc = Minecraft.getInstance();
        if (hanging() || mc.player == null) return;
        ItemStack s = mc.player.getItemInHand(hand);
        if (s.getItem() instanceof FlagItem) mc.setScreen(new Designer(FlagItem.spec(s), look -> PacketDistributor.sendToServer(new Net.Dress(hand == InteractionHand.OFF_HAND, look)), !s.has(SKM4Flags.LOOK.get())));
    }

    private static ItemStack held(LocalPlayer p) { return p.getMainHandItem().getItem() instanceof FlagItem ? p.getMainHandItem() : p.getOffhandItem().getItem() instanceof FlagItem ? p.getOffhandItem() : ItemStack.EMPTY; }

    /** Does this hand take pieces down? Tools and weapons go through, so that nobody loses a line while digging or fighting. */
    private static boolean takes(ItemStack s) { return s.isEmpty() || s.getItem() instanceof FlagItem || s.getItem() instanceof ShearsItem; }

    static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (!mc.options.keyAttack.isDown()) pressed = false;
        aimed = null;
        says = null;
        if (p == null || mc.screen != null || p.isSpectator()) return;
        Item i = p.getMainHandItem().getItem();
        boolean kit = i instanceof KitItem;
        if (!hanging() && (kit || takes(p.getMainHandItem()))) aimed = aim(mc, 1);
        if (aimed != null && kit) {
            Component who = Component.translatable("item.skm4flags." + aimed.spec().kind().item).append(aimed.ownerName().isEmpty() ? "" : " (" + aimed.ownerName() + ")");
            says = Component.translatable("msg.skm4flags.kit", who).withStyle(ChatFormatting.YELLOW);
        }
        if (hanging()) says = measure(mc, p);
    }

    /** Under the crosshair, because the line above the hotbar belongs to what the server says. */
    static void hint(net.minecraft.client.gui.GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (says == null || mc.options.hideGui || mc.screen != null) return;
        int y = g.guiHeight() / 2 + 14;
        for (var l : mc.font.split(says, Math.min(230, g.guiWidth() - 20))) {
            int w = mc.font.width(l), x = (g.guiWidth() - w) / 2;
            g.fill(x - 3, y - 2, x + w + 3, y + 9, 0x70000000);
            g.drawString(mc.font, l, x, y, 0xFFFFFFFF);
            y += 11;
        }
    }

    private static Component measure(Minecraft mc, LocalPlayer p) {
        ItemStack s = held(p);
        if (s.isEmpty()) return null;
        BlockHitResult h = target(mc);
        if (h == null && tooFar(p)) return Component.translatable("msg.skm4flags.go_back", begun.stretch()).withStyle(ChatFormatting.RED);
        if (h == null) return Component.translatable("msg.skm4flags.next_point");
        Vec3 to = Point.clicked(p.level(), h.getBlockPos(), h.getLocation(), h.getDirection(), false).at(), from = begun.points().getLast().at();
        if (from.distanceTo(to) < 0.4) return Component.translatable("msg.skm4flags.next_point");
        double d = from.distanceTo(to), all = d + Curve.length(begun.points().stream().map(Point::at).toList());
        boolean ok = Craft.together(p.level(), from, to) && d <= begun.stretch() && all <= begun.length();
        String text = String.format(java.util.Locale.ROOT, "%.1f / %d", d, begun.stretch());
        return Component.translatable(ok ? "msg.skm4flags.measure" : "msg.skm4flags.measure_long", text, slack).withStyle(ok ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    /** Has the player walked further away than a line can reach? */
    private static boolean tooFar(LocalPlayer p) {
        Vec3 last = begun.points().getLast().at();
        return Craft.into(p.level(), last, p.getEyePosition()).distanceTo(last) > begun.stretch() + 4;
    }

    private static BlockHitResult target(Minecraft mc) { return mc.hitResult instanceof BlockHitResult h && h.getType() == HitResult.Type.BLOCK ? h : null; }

    /** The piece that the crosshair points at, if no block is in front of it. */
    static Hung aim(Minecraft mc, float part) {
        LocalPlayer p = mc.player;
        Vec3 eye = p.getEyePosition(part), dir = p.getViewVector(part);
        double far = p.blockInteractionRange();
        if (mc.hitResult != null && mc.hitResult.getType() != HitResult.Type.MISS) far = Math.min(far, Craft.toWorld(p.level(), mc.hitResult.getLocation()).distanceTo(eye) + 0.35);
        Hung best = null;
        double at = far;
        for (net.minecraft.world.entity.Entity e : ((ClientLevel) p.level()).entitiesForRendering()) {
            if (!(e instanceof Hung h)) continue;
            Vec3 a = Craft.into(p.level(), h.position(), eye), t = Craft.into(p.level(), h.position(), eye.add(dir));
            if (h.getBoundingBoxForCulling().distanceToSqr(a) > far * far) continue;
            double d = hit(h, a, t.subtract(a).normalize(), at);
            if (d < at) { at = d; best = h; }
        }
        return best;
    }

    /** How far along the ray it meets the piece, or a very large number. */
    private static double hit(Hung h, Vec3 eye, Vec3 dir, double far) {
        Spec s = h.spec();
        double best = Double.MAX_VALUE;
        List<Vec3> l = h.places();
        if (l.size() > 1) {
            double drop = s.kind() == Kind.CORD ? 0.05 : s.kind() == Kind.BULBS || s.kind() == Kind.CHAIN ? s.blocks(Dial.WIDTH) : s.kind() == Kind.LANTERNS ? s.blocks(Dial.HEIGHT) * 1.5 : s.blocks(Dial.HEIGHT);
            for (int i = 1; i < l.size(); i++) {
                Vec3 a = l.get(i - 1), b = l.get(i);
                double sag = Curve.sag(a, b, s.get(Dial.SLACK));
                int n = Math.max(2, (int) (a.distanceTo(b) * 3));
                for (int k = 0; k <= n; k++) best = Math.min(best, near(eye, dir, Curve.at(a, b, sag, k / (double) n), drop, 0.2, far));
            }
            return best;
        }
        double yaw = Math.toRadians(h.turn()), w = s.blocks(Dial.WIDTH), high = s.blocks(Dial.HEIGHT), pole = s.blocks(Dial.POLE);
        Vec3 at = l.getFirst(), front = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)), right = new Vec3(front.z, 0, -front.x);
        switch (s.kind()) {
            case POLE, SMALL -> {
                double up = s.kind() == Kind.POLE ? pole * s.get(Dial.HOIST) / 100.0 : pole;
                best = near(eye, dir, at.add(0, pole, 0), pole, 0.15, far);
                for (double x = 0.1; x <= w; x += 0.2) best = Math.min(best, near(eye, dir, at.add(right.scale(x)).add(0, up, 0), high, 0.2, far));
            }
            case WALL -> {
                double a = Math.toRadians(s.get(Dial.ANGLE));
                for (double x = 0; x <= pole; x += 0.15) best = Math.min(best, near(eye, dir, at.add(front.scale(Math.cos(a) * x)).add(0, Math.sin(a) * x, 0), x > pole - w ? high : 0.05, 0.15, far));
            }
            case HANGING -> { for (double x = -w / 2; x <= w / 2; x += 0.2) best = Math.min(best, near(eye, dir, at.add(right.scale(x)), high + (h.points().getFirst().face().getAxis().isVertical() ? 0.3 : 0), 0.2, far)); }
            default -> best = near(eye, dir, at, high, 0.35, far);
        }
        return best;
    }
    /** Where the ray passes a rod that hangs down from a place. */
    private static double near(Vec3 eye, Vec3 dir, Vec3 top, double drop, double wide, double far) {
        double hx = dir.x, hz = dir.z, q = hx * hx + hz * hz;
        double t = q < 1e-6 ? Math.max(0, top.subtract(eye).dot(dir)) : Mth.clamp(((top.x - eye.x) * hx + (top.z - eye.z) * hz) / q, 0, far);
        Vec3 p = eye.add(dir.scale(t));
        double y = Mth.clamp(p.y, top.y - drop, top.y);
        return p.distanceToSqr(top.x, y, top.z) <= wide * wide ? t : Double.MAX_VALUE;
    }

    /** The attack button has done its work and is still down. The game reports it again in every tick, and that must not count as another hit. */
    private static boolean pressed;

    static void click(InputEvent.InteractionKeyMappingTriggered e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || p.isSpectator()) return;
        if (e.isAttack() && pressed) { e.setCanceled(true); e.setSwingHand(false); return; }
        if (hanging() && e.isAttack()) {
            // One step back.
            pressed = true;
            PacketDistributor.sendToServer(new Net.Slack(-1));
            e.setCanceled(true);
            e.setSwingHand(false);
            return;
        }
        if (hanging()) return;
        ItemStack main = p.getMainHandItem();
        boolean kit = main.getItem() instanceof KitItem;
        if (e.isPickBlock()) {
            Hung h = aim(mc, 1);
            if (h == null || !p.hasInfiniteMaterials()) return;
            p.getInventory().setPickedItem(h.item());
            mc.gameMode.handleCreativeModeItemAdd(p.getInventory().getSelected(), 36 + p.getInventory().selected);
            e.setCanceled(true);
            return;
        }
        if (!kit && !(e.isAttack() && takes(main))) return;
        if (e.isUseItem() && e.getHand() != InteractionHand.MAIN_HAND) return;
        Hung h = aim(mc, 1);
        if (h == null) return;
        e.setCanceled(true);
        e.setSwingHand(true);
        if (e.isAttack()) pressed = true;
        if (!kit) { PacketDistributor.sendToServer(new Net.Hit(h.getId())); return; }
        if (e.isAttack()) {
            if (copied == null) say("nothing_copied"); else PacketDistributor.sendToServer(new Net.Paint(h.getId(), copied));
        } else if (p.isSecondaryUseActive()) { copied = h.spec(); say("copied"); }
        else mc.setScreen(new Designer(h.spec(), look -> PacketDistributor.sendToServer(new Net.Paint(h.getId(), look)), false));
    }
    static void say(String key) { Minecraft.getInstance().gui.setOverlayMessage(Component.translatable("msg.skm4flags." + key), false); }

    /** Sneak and wheel: how deep the line hangs. */
    static void wheel(InputEvent.MouseScrollingEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (!hanging() || mc.player == null || !mc.player.isShiftKeyDown() || e.getScrollDeltaY() == 0) return;
        slack = Mth.clamp(slack + (e.getScrollDeltaY() > 0 ? 2 : -2), 0, 100);
        PacketDistributor.sendToServer(new Net.Slack(slack));
        preview = null;
        e.setCanceled(true);
    }

    /** The line as it would hang if the next click came now. */
    static void draw(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return;
        ItemStack s = held(p);
        if (s.isEmpty()) return;
        Camera cam = e.getCamera();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        if (!hanging()) return;
        BlockHitResult h = target(mc);
        List<Point> points = new java.util.ArrayList<>(begun.points());
        Vec3 first = points.getFirst().at(), last = points.getLast().at();
        Point to;
        if (h != null) to = Point.clicked(p.level(), h.getBlockPos(), h.getLocation(), h.getDirection(), false);
        else { Vec3 v = Craft.into(p.level(), last, p.getEyePosition(e.getPartialTick().getGameTimeDeltaPartialTick(true)).add(p.getViewVector(e.getPartialTick().getGameTimeDeltaPartialTick(true)).scale(3))); to = new Point(v, v, net.minecraft.core.Direction.UP); }
        if (!Craft.together(p.level(), last, to.at())) return;
        double d = last.distanceTo(to.at());
        boolean near = d < 0.4, ok = h != null && near ? points.size() > 1 : h != null && d <= begun.stretch() && d + Curve.length(points.stream().map(Point::at).toList()) <= begun.length();
        if (d > 160) return;
        Spec spec = FlagItem.spec(s).with(Dial.SLACK, slack);
        if (!ok && spec.kind() != Kind.CORD) spec = Spec.of(Kind.CORD).with(Dial.SLACK, slack);
        if (!ok) spec = spec.with(Dial.CORD, near || h == null && !tooFar(p) ? 0xF4EAD0 : 0xE03A2E);
        if (near && points.size() < 2) return;
        if (preview == null || !spec.equals(previewSpec) || !to.at().equals(previewTo) || previewPoints != points.size()) {
            if (!near) points.add(to);
            preview = new Look(spec, points.stream().map(x -> x.moved(first.scale(-1))).toList(), 0, 0);
            previewSpec = spec; previewTo = to.at(); previewPoints = begun.points().size();
        }
        Vec3 at = Craft.toWorld(p.level(), first), eye = Craft.into(p.level(), first, cam.getPosition()).subtract(first);
        if (Craft.aboard(p.level(), first)) return;
        int light = LevelRenderer.getLightColor(p.level(), BlockPos.containing(at));
        light = Math.max(light, 0xA000A0);
        preview.lit(light);
        PoseStack pose = e.getPoseStack();
        pose.pushPose();
        pose.translate(at.x - cam.getPosition().x, at.y - cam.getPosition().y, at.z - cam.getPosition().z);
        // Every new length of a wide banner is a new picture. They must not fill up the pages of what hangs in the world.
        Atlas.draft = true;
        try { Draw.piece(preview, pose, buffers, eye.toVector3f(), light, Wind.now, 0.1F, Wind.x, Wind.z, 0); } finally { Atlas.draft = false; }
        pose.popPose();
        buffers.endBatch();
    }
}
