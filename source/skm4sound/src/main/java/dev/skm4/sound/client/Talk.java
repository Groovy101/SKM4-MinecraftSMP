package dev.skm4.sound.client;

import de.maxhenkel.voicechat.api.VoicechatClientApi;
import dev.skm4.sound.DeviceBlock;
import dev.skm4.sound.Kind;
import dev.skm4.sound.Net;
import dev.skm4.sound.SKM4Sound;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashSet;
import java.util.Set;

/** The own microphone: the held use key, the open talk key of the voice chat, and the sign on the screen. */
public final class Talk {
    private Talk() {}
    /** Read by the voice chat's thread: talk as if its key were pressed. Only for the wireless microphone and the PA device; at a stand the player's own key decides. */
    public static volatile boolean open;
    static boolean staff;
    static Net.OnAir air = new Net.OnAir(0, "", false);
    /** Everybody who holds a microphone to the mouth, by entity number. */
    static final Set<Integer> HOLDING = new HashSet<>();
    private static boolean pressed;
    private static int held;
    private static float up, was;

    static void forget() { open = false; staff = false; pressed = false; held = 0; up = was = 0; air = new Net.OnAir(0, "", false); HOLDING.clear(); }

    /** Does the microphone take the right-click? Not when it is to be paired, and not at a PA device or a console. Once it is at the mouth it stays there until the key is let go. */
    static boolean takes(Minecraft mc) {
        if (mc.player == null || !Client.holds(mc.player)) return false;
        if (pressed && mc.options.keyUse.isDown()) return true;
        return !(mc.hitResult instanceof BlockHitResult h && h.getType() == HitResult.Type.BLOCK && mc.player.level().getBlockState(h.getBlockPos()).getBlock() instanceof DeviceBlock d && (mc.player.isSecondaryUseActive() || d.kind == Kind.PA || d.kind == Kind.CONSOLE));
    }

    static void tick(Minecraft mc) {
        if (mc.player == null) return;
        boolean want = takes(mc) && mc.screen == null && mc.options.keyUse.isDown() && mc.player.isAlive() && !mc.player.isSpectator();
        // Two ticks: the server hears of a change of the slot only after this one.
        held = want ? held + 1 : 0;
        if (want && held < 2) return;
        if (want != pressed) { pressed = want; PacketDistributor.sendToServer(new Net.Talk(want)); }
        // The server decides whether it is on; without its yes the voice chat's key stays as it is.
        open = air.open() && (air.how() == 3 || air.how() == 1 && pressed);
        was = up;
        up = Mth.clamp(up + (HOLDING.contains(mc.player.getId()) ? .25F : -.25F), 0, 1);
    }
    static float raised(float part) { float t = Mth.lerp(part, was, up); return t * t * (3 - 2 * t); }

    /** The voice chat's mute switch only counts for those who talk without a key. With push to talk it does nothing, but it is on from the start and the api reports it all the same. */
    static boolean muted(VoicechatClientApi api) {
        return api.isMuted() && "VOICE".equalsIgnoreCase(api.getClientConfig().getString("microphone_activation_type", "VOICE"));
    }

    static void draw(GuiGraphics g, DeltaTracker d) {
        Minecraft mc = Minecraft.getInstance();
        if (air.how() == 0 || mc.player == null || mc.options.hideGui) return;
        VoicechatClientApi api = Out.api();
        Component trouble = api == null || api.isDisconnected() ? Net.msg("voice_gone") : api.isDisabled() ? Net.msg("voice_off") : muted(api) ? Net.msg("voice_muted") : null;
        boolean blink = air.open() && (mc.player.tickCount / 10 & 1) == 0;
        Component sign = Net.msg(air.open() ? "on_air" : "wait"), where = trouble != null ? trouble : air.how() == 3 ? Net.msg(air.open() ? "everywhere" : "chime") : Component.literal(air.zone());
        int w = Math.max(mc.font.width(sign) + 16, mc.font.width(where)) + 14, x = (g.guiWidth() - w) / 2, y = 44;           // below the box that names the block one looks at
        g.fill(x - 1, y - 1, x + w + 1, y + 27, 0xFF000000);
        g.fill(x, y, x + w, y + 26, trouble != null ? 0xFF7A5200 : air.open() ? 0xFFB01818 : 0xFF6E5A1A);
        g.fill(x + 7, y + 6, x + 13, y + 12, blink ? 0xFFFFFFFF : 0xFFE8A0A0);
        g.drawString(mc.font, sign, x + 18, y + 5, 0xFFFFFFFF, false);
        g.drawString(mc.font, where, x + 7, y + 15, 0xFFFFE9C8, false);
    }
}
