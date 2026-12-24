package dev.skm4.props.client;

import dev.skm4.props.PropKind;
import dev.skm4.props.PropNet;
import dev.skm4.props.Props;
import dev.skm4.props.SKM4Props;
import dev.skm4.props.compat.FirstPersonPass;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.util.TriState;

@EventBusSubscriber(modid = SKM4Props.MODID, value = Dist.CLIENT)
public final class PropClient {
    /** Speed at which a hidden prop slides to the middle of its block, in blocks per tick. */
    private static final double SLIDE = 0.03;
    private static final Map<UUID, PropAnim> ANIMS = new HashMap<>();
    /** Ticks since the local player last moved while hidden. */
    private static int still;
    private static final Set<UUID> FLYING = new HashSet<>();

    private PropClient() {
    }

    public static void state(PropNet.State p) {
        PropKind kind = PropKind.byId(p.kind());
        PropKind old = kind == null ? Props.CLIENT.remove(p.player()) : Props.CLIENT.put(p.player(), kind);
        if (kind != null && p.flying()) {
            FLYING.add(p.player());
        } else {
            FLYING.remove(p.player());
        }
        var level = Minecraft.getInstance().level;
        if (old != kind && level != null && level.getPlayerByUUID(p.player()) instanceof AbstractClientPlayer who) {
            who.refreshDimensions();
            if (p.fresh()) {
                PropAnim.smoke(who);
            }
        }
    }

    public static void poke(PropNet.Poke p) {
        PropAnim anim = ANIMS.get(p.player());
        if (anim != null) {
            anim.poke();
        }
    }

    static boolean flying(AbstractClientPlayer p) {
        return FLYING.contains(p.getUUID());
    }

    private static PropKind own() {
        LocalPlayer me = Minecraft.getInstance().player;
        return me == null ? null : Props.of(me);
    }

    public static String adminLabel() {
        PropKind kind = own();
        return "Disguise: " + (kind == null ? "off" : kind.key);
    }

    /** Off, barrel, chest, off. Goes through the command, so the server's operator check applies. */
    public static void adminClick() {
        LocalPlayer me = Minecraft.getInstance().player;
        if (me != null) {
            PropKind next = PropKind.byId((PropKind.id(own()) + 1) % (PropKind.values().length + 1));
            me.connection.sendCommand("prop " + (next == null ? "off" : next.key));
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        for (Iterator<PropAnim> it = ANIMS.values().iterator(); it.hasNext(); ) {
            PropAnim a = it.next();
            if (a.player.isRemoved() || a.player.level() != mc.level || Props.of(a.player) != a.kind) {
                it.remove();
            }
        }
        if (!Props.CLIENT.isEmpty()) {
            for (AbstractClientPlayer p : mc.level.players()) {
                if (Props.of(p) != null && !p.isSpectator()) {
                    anim(p).tick();
                }
            }
            centre(mc.player);
        }
    }

    static PropAnim anim(AbstractClientPlayer p) {
        PropAnim a = ANIMS.get(p.getUUID());
        if (a == null || a.player != p || a.kind != Props.of(p)) {
            a = new PropAnim(p, Props.of(p));
            ANIMS.put(p.getUUID(), a);
        }
        return a;
    }

    /** Opening chat or a panel lets go of all keys. That shouldn't blow your cover. */
    @SubscribeEvent
    public static void input(MovementInputUpdateEvent event) {
        if (Minecraft.getInstance().screen != null && Props.hidden(event.getEntity())) {
            event.getInput().shiftKeyDown = true;
        }
    }

    /** A real barrel stands in the middle of its block: hold still while hidden and you slide there. */
    private static void centre(LocalPlayer me) {
        if (me == null || !Props.hidden(me) || !me.onGround() || me.input.getMoveVector().lengthSquared() > 0F || me.input.jumping || me.isSleeping()) {
            still = 0;
            return;
        }
        if (++still < 5) {
            return;
        }
        Vec3 off = new Vec3(me.getBlockX() + 0.5 - me.getX(), 0, me.getBlockZ() + 0.5 - me.getZ());
        double dist = off.horizontalDistance();
        if (dist < 1.0E-4) {
            return;
        }
        AABB there = me.getBoundingBox().move(off);
        // Only onto solid ground, and never into a wall.
        if (!me.level().noCollision(me, there) || me.level().noCollision(me, there.move(0, -0.1, 0))) {
            return;
        }
        if (dist < 0.03) {
            me.setPos(me.getX() + off.x, me.getY(), me.getZ() + off.z);
            me.setDeltaMovement(0, me.getDeltaMovement().y, 0);
        } else {
            // Slower than walking, so the prop doesn't count as moving and stays shut.
            Vec3 go = off.scale(Math.min(0.35, SLIDE / dist));
            me.setDeltaMovement(go.x, me.getDeltaMovement().y, go.z);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void render(RenderPlayerEvent.Pre event) {
        if (event.getEntity() instanceof AbstractClientPlayer p && Props.of(p) != null && !p.isSpectator()) {
            if (FirstPersonPass.active()) {
                // Popped out: the usual arms and weapon. Hidden: nothing.
                event.setCanceled(Props.hidden(p));
                return;
            }
            event.setCanceled(true);
            PropRenderer.render(p, anim(p), event.getRenderer(), event.getPartialTick(), event.getPoseStack(),
                event.getMultiBufferSource(), event.getPackedLight());
        }
    }

    /** Also stops other mods that hang icons on the name tag. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void nameTag(RenderNameTagEvent event) {
        if (event.getEntity() instanceof AbstractClientPlayer p && Props.hidden(p)) {
            event.setCanRender(TriState.FALSE);
        }
    }

    @SubscribeEvent
    public static void hand(RenderHandEvent event) {
        LocalPlayer me = Minecraft.getInstance().player;
        if (me != null && Props.hidden(me)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        Props.CLIENT.clear();
        ANIMS.clear();
        FLYING.clear();
    }
}
