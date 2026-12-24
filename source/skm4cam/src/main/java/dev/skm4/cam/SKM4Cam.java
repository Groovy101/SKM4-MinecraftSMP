package dev.skm4.cam;

import com.mojang.logging.LogUtils;
import dev.skm4.cam.client.CamClient;
import io.netty.buffer.ByteBuf;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.slf4j.Logger;

/**
 * Server side. The key only sends /freecam, and the camera only starts when the server answers, so the server's
 * operator check decides who gets it.
 */
@Mod(SKM4Cam.MODID)
public final class SKM4Cam {
    public static final String MODID = "skm4cam";
    /** Same operator level as the core's /admin. */
    public static final int LEVEL = 2;
    private static final Logger LOG = LogUtils.getLogger();

    public SKM4Cam(IEventBus modBus) {
        // Optional: a player whose pack is older or newer than the server can still join.
        modBus.addListener((RegisterPayloadHandlersEvent e) ->
            e.registrar("1").optional().playToClient(Toggle.TYPE, Toggle.CODEC, (p, ctx) -> CamClient.toggle()));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(
            Commands.literal("freecam").requires(s -> s.hasPermission(LEVEL)).executes(c -> freecam(c.getSource()))));
    }

    private static int freecam(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = source.getPlayerOrException();
        // "/execute as somebody" keeps the admin's level, so look at the player too.
        if (!p.hasPermissions(LEVEL)) {
            source.sendFailure(Component.literal("Freecam is for admins only."));
            return 0;
        }
        if (!p.connection.hasChannel(Toggle.TYPE)) {
            source.sendFailure(Component.literal("Your game doesn't have SKM4 Freecam yet. Restart it to update the pack."));
            return 0;
        }
        PacketDistributor.sendToPlayer(p, Toggle.INSTANCE);
        LOG.info("[SKM4 cam] {} used /freecam at {} in {}", p.getGameProfile().getName(), p.blockPosition().toShortString(),
            p.level().dimension().location());
        return 1;
    }

    /** "You may": switches the receiver's free camera on or off. */
    public record Toggle() implements CustomPacketPayload {
        static final Toggle INSTANCE = new Toggle();
        static final Type<Toggle> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MODID, "toggle"));
        static final StreamCodec<ByteBuf, Toggle> CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<Toggle> type() {
            return TYPE;
        }
    }
}
