package dev.skm4.core.admin;

import dev.skm4.core.SKM4Core;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.List;

/**
 * Packets of the /admin window. The client only asks; the server checks the operator level of the sender for every packet
 * ({@link AdminServer}), so a normal player who sends these gets nothing done.
 */
@EventBusSubscriber(modid = SKM4Core.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class AdminNet {
    private AdminNet() {}

    private static final StreamCodec<ByteBuf, List<String>> ARGS = ByteBufCodecs.stringUtf8(256).apply(ByteBufCodecs.list(12));

    /** Server -> client: open the window. json: operator level and which mods are there. */
    public record Open(String json) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(SKM4Core.id("admin_open"));
        public static final StreamCodec<ByteBuf, Open> CODEC = ByteBufCodecs.stringUtf8(8192).map(Open::new, Open::json);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Client -> server: ask for data of one page (players, player, deaths, death, blocks, tools). */
    public record Query(int id, String kind, List<String> args) implements CustomPacketPayload {
        public static final Type<Query> TYPE = new Type<>(SKM4Core.id("admin_query"));
        public static final StreamCodec<ByteBuf, Query> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Query::id, ByteBufCodecs.stringUtf8(32), Query::kind, ARGS, Query::args, Query::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Server -> client: the answer to a {@link Query}; items only for a death. */
    public record Data(int id, String kind, String json, List<ItemStack> items) implements CustomPacketPayload {
        public static final Type<Data> TYPE = new Type<>(SKM4Core.id("admin_data"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Data> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Data::id, ByteBufCodecs.stringUtf8(32), Data::kind, ByteBufCodecs.stringUtf8(262144), Data::json,
                ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list(160)), Data::items, Data::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Client -> server: press a button. */
    public record Act(int id, String action, List<String> args) implements CustomPacketPayload {
        public static final Type<Act> TYPE = new Type<>(SKM4Core.id("admin_act"));
        public static final StreamCodec<ByteBuf, Act> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Act::id, ByteBufCodecs.stringUtf8(32), Act::action, ARGS, Act::args, Act::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Server -> client: what a button did. extra: json for follow-up cards (the grave warning). */
    public record Result(int id, boolean ok, String text, String extra) implements CustomPacketPayload {
        public static final Type<Result> TYPE = new Type<>(SKM4Core.id("admin_result"));
        public static final StreamCodec<ByteBuf, Result> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Result::id, ByteBufCodecs.BOOL, Result::ok, ByteBufCodecs.stringUtf8(4096), Result::text,
                ByteBufCodecs.stringUtf8(4096), Result::extra, Result::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Client -> server: the newsletter editor. mode: save (same issue), publish (new issue), deliver (new issue, Pak Suharto goes now). */
    public record NewsSave(int id, String mode, String json) implements CustomPacketPayload {
        public static final Type<NewsSave> TYPE = new Type<>(SKM4Core.id("admin_news_save"));
        public static final StreamCodec<ByteBuf, NewsSave> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, NewsSave::id, ByteBufCodecs.stringUtf8(16), NewsSave::mode, ByteBufCodecs.stringUtf8(30000), NewsSave::json, NewsSave::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1").optional();
        r.playToClient(Open.TYPE, Open.CODEC, (p, ctx) -> ctx.enqueueWork(() -> dev.skm4.core.admin.client.AdminClient.open(p)));
        r.playToClient(Data.TYPE, Data.CODEC, (p, ctx) -> ctx.enqueueWork(() -> dev.skm4.core.admin.client.AdminClient.data(p)));
        r.playToClient(Result.TYPE, Result.CODEC, (p, ctx) -> ctx.enqueueWork(() -> dev.skm4.core.admin.client.AdminClient.result(p)));
        r.playToServer(Query.TYPE, Query.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) AdminServer.query(sp, p);
        }));
        r.playToServer(NewsSave.TYPE, NewsSave.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) AdminServer.newsSave(sp, p);
        }));
        r.playToServer(Act.TYPE, Act.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) AdminServer.act(sp, p);
        }));
    }
}
