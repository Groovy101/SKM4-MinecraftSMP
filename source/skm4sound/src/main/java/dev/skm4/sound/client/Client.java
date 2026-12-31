package dev.skm4.sound.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skm4.sound.MicItem;
import dev.skm4.sound.Net;
import dev.skm4.sound.SKM4Sound;
import dev.skm4.sound.Voice;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = SKM4Sound.MODID, dist = Dist.CLIENT)
public final class Client {
    public Client(IEventBus bus) {
        Voice.game = new Out();
        Net.game = new Net.Game() {
            @Override public void plan(Net.Plan m) { Speakers.plan = m; }
            @Override public void staff(Net.Staff m) { Talk.staff = m.yes(); }
            @Override public void onAir(Net.OnAir m) { Talk.air = m; }
            @Override public void holding(Net.Holding m) { if (m.on()) Talk.HOLDING.add(m.entity()); else Talk.HOLDING.remove(m.entity()); }
            @Override public void chime(Net.Chime m) { Speakers.chime(m.open()); }
            @Override public void playing(Net.Playing m) { Tape.playing(m); }
            @Override public void part(Net.Part m) { Tape.part(m); }
            @Override public void open(Net.Open m) { DeviceScreen.open(m); }
            @Override public void songs(Net.Songs m) { DeviceScreen.songs(m); }
            @Override public void added(Net.Added m) { Adding.answer(m); }
        };
        bus.addListener((RegisterClientExtensionsEvent e) -> e.registerItem(new Hand(), SKM4Sound.MIC.get()));
        bus.addListener((RegisterGuiLayersEvent e) -> e.registerAbove(VanillaGuiLayers.HOTBAR, SKM4Sound.id("on_air"), Talk::draw));
        var game = NeoForge.EVENT_BUS;
        game.addListener((ClientTickEvent.Post e) -> { Minecraft mc = Minecraft.getInstance(); Speakers.tick(mc); Talk.tick(mc); });
        game.addListener((InputEvent.InteractionKeyMappingTriggered e) -> { if (e.isUseItem() && Talk.takes(Minecraft.getInstance())) { e.setCanceled(true); e.setSwingHand(false); } });
        game.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> { Speakers.forget(); Talk.forget(); Tape.forget(); Adding.forget(); });
    }

    /** The arm of others and the own hand while a microphone is at the mouth. */
    private static final class Hand implements IClientItemExtensions {
        @Override public HumanoidModel.ArmPose getArmPose(LivingEntity who, InteractionHand hand, ItemStack s) { return hand == InteractionHand.MAIN_HAND && Talk.HOLDING.contains(who.getId()) ? Pose.MICROPHONE.getValue() : HumanoidModel.ArmPose.ITEM; }
        @Override public boolean applyForgeHandTransform(PoseStack p, LocalPlayer who, HumanoidArm arm, ItemStack s, float part, float equip, float swing) {
            float t = Talk.raised(part);
            if (t > 0) { int side = arm == HumanoidArm.RIGHT ? 1 : -1; p.translate(-.34F * side * t, .10F * t, .12F * t); p.mulPose(Axis.XP.rotationDegrees(22 * t)); }
            return false;
        }
    }
    static boolean holds(LocalPlayer p) { return p.getMainHandItem().getItem() instanceof MicItem; }
}
