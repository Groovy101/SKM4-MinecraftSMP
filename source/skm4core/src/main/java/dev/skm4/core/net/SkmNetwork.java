package dev.skm4.core.net;

import dev.skm4.core.SKM4Core;
import dev.skm4.core.courier.CourierManager;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.List;
import java.util.UUID;

public final class SkmNetwork {
    private SkmNetwork() {}

    /** Server -> client: open the courier dialogue + newsletter. */
    public record OpenNewsletter(String newsletterJson, List<String> dialogue, String playerName, int courierId,
                                 boolean preview, int visit) implements CustomPacketPayload {
        public static final Type<OpenNewsletter> TYPE = new Type<>(SKM4Core.id("open_newsletter"));
        public static final StreamCodec<ByteBuf, OpenNewsletter> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(262144), OpenNewsletter::newsletterJson,
                ByteBufCodecs.stringUtf8(4096).apply(ByteBufCodecs.list(64)), OpenNewsletter::dialogue,
                ByteBufCodecs.stringUtf8(64), OpenNewsletter::playerName,
                ByteBufCodecs.VAR_INT, OpenNewsletter::courierId,
                ByteBufCodecs.BOOL, OpenNewsletter::preview,
                ByteBufCodecs.VAR_INT, OpenNewsletter::visit,
                OpenNewsletter::new);

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Client -> server: what the player did ("read", "later", "sign"). */
    public record NewsletterAction(String action, String newsletterId) implements CustomPacketPayload {
        public static final Type<NewsletterAction> TYPE = new Type<>(SKM4Core.id("newsletter_action"));
        public static final StreamCodec<ByteBuf, NewsletterAction> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(16), NewsletterAction::action,
                ByteBufCodecs.stringUtf8(128), NewsletterAction::newsletterId,
                NewsletterAction::new);

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Server -> clients near: how an arrested player looks (JailManager.Phase by number) and who leads them. */
    public record ArrestState(UUID player, int phase, int leader) implements CustomPacketPayload {
        public static final Type<ArrestState> TYPE = new Type<>(SKM4Core.id("arrest_state"));
        public static final StreamCodec<ByteBuf, ArrestState> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, ArrestState::player,
                ByteBufCodecs.VAR_INT, ArrestState::phase,
                ByteBufCodecs.VAR_INT, ArrestState::leader,
                ArrestState::new);

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Server -> prisoner: the bail window. victim is empty when an admin jailed them. */
    public record OpenBail(int ticks, String victim, boolean bail, boolean canPay, Component price) implements CustomPacketPayload {
        public static final Type<OpenBail> TYPE = new Type<>(SKM4Core.id("open_bail"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenBail> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, OpenBail::ticks,
                ByteBufCodecs.stringUtf8(64), OpenBail::victim,
                ByteBufCodecs.BOOL, OpenBail::bail,
                ByteBufCodecs.BOOL, OpenBail::canPay,
                ComponentSerialization.STREAM_CODEC, OpenBail::price,
                OpenBail::new);

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToClient(OpenNewsletter.TYPE, OpenNewsletter.CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> dev.skm4.core.client.ClientBridge.openNewsletter(payload)));
        r.playToClient(ArrestState.TYPE, ArrestState.CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> dev.skm4.core.client.ClientBridge.arrestState(payload)));
        r.playToClient(OpenBail.TYPE, OpenBail.CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> dev.skm4.core.client.ClientBridge.openBail(payload)));
        r.playToServer(NewsletterAction.TYPE, NewsletterAction.CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer sp) CourierManager.onAction(sp, payload);
                }));
    }
}
