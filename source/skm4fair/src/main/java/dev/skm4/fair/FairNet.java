package dev.skm4.fair;

import com.google.gson.Gson;
import dev.skm4.fair.client.Checker;
import dev.skm4.fair.client.FairPage;
import dev.skm4.fair.server.FairAdmin;
import dev.skm4.fair.server.FairServer;
import io.netty.buffer.ByteBuf;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * The packets are not optional: a game without this mod can't join, so nobody gets around the check by deleting the jar.
 */
public final class FairNet {
    private static final Gson GSON = new Gson();
    private static final int MAX_REPORT = 128 * 1024;
    private static final int MAX_REPORT_TEXT = 384 * 1024;

    private FairNet() {
    }

    static void register(RegisterPayloadHandlersEvent event) {
        var r = event.registrar("1");
        r.playToClient(Ask.TYPE, Ask.CODEC, (p, ctx) -> Checker.asked(p.nonce()));
        r.playToServer(Report.TYPE, Report.CODEC, (p, ctx) -> from(ctx, sp -> FairServer.report(sp, p)));
        r.playToServer(PageAsk.TYPE, PageAsk.CODEC, (p, ctx) -> from(ctx, sp -> FairAdmin.page(sp, p.player())));
        r.playToServer(PageAct.TYPE, PageAct.CODEC, (p, ctx) -> from(ctx, sp -> FairAdmin.act(sp, p)));
        r.playToClient(PageData.TYPE, PageData.CODEC, (p, ctx) -> FairPage.data(p.json()));
        r.playToClient(PageOpen.TYPE, PageOpen.CODEC, (p, ctx) -> FairPage.open(p.player()));
    }

    private static void from(IPayloadContext ctx, java.util.function.Consumer<ServerPlayer> run) {
        if (ctx.player() instanceof ServerPlayer sp) {
            run.accept(sp);
        }
    }

    public static byte[] pack(Object what) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream z = new GZIPOutputStream(out)) {
            z.write(GSON.toJson(what).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return out.toByteArray();
    }

    /** Reads what a client sent. Never trust the size it claims: a small gzip can unpack to gigabytes. */
    public static <T> T unpack(byte[] data, Class<T> type) throws IOException {
        try (GZIPInputStream z = new GZIPInputStream(new ByteArrayInputStream(data))) {
            byte[] raw = z.readNBytes(MAX_REPORT_TEXT + 1);
            if (raw.length > MAX_REPORT_TEXT) {
                throw new IOException("report too long");
            }
            T t = GSON.fromJson(new String(raw, StandardCharsets.UTF_8), type);
            if (t == null) {
                throw new IOException("empty report");
            }
            return t;
        } catch (RuntimeException e) {
            throw new IOException("unreadable report", e);
        }
    }

    /** Server to client: check yourself now. The number has to come back, so an old answer can't be sent again. */
    public record Ask(long nonce) implements CustomPacketPayload {
        public static final Type<Ask> TYPE = new Type<>(SKM4Fair.id("ask"));
        public static final StreamCodec<ByteBuf, Ask> CODEC = ByteBufCodecs.VAR_LONG.map(Ask::new, Ask::nonce);

        @Override
        public Type<Ask> type() {
            return TYPE;
        }
    }

    /** Client to server: a packed {@link Findings}. */
    public record Report(long nonce, byte[] data) implements CustomPacketPayload {
        public static final Type<Report> TYPE = new Type<>(SKM4Fair.id("report"));
        public static final StreamCodec<ByteBuf, Report> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, Report::nonce, ByteBufCodecs.byteArray(MAX_REPORT), Report::data, Report::new);

        @Override
        public Type<Report> type() {
            return TYPE;
        }
    }

    /** An admin's screen wants the page; with a player's name also what was found on that player. */
    public record PageAsk(String player) implements CustomPacketPayload {
        public static final Type<PageAsk> TYPE = new Type<>(SKM4Fair.id("page_ask"));
        public static final StreamCodec<ByteBuf, PageAsk> CODEC = ByteBufCodecs.stringUtf8(16).map(PageAsk::new, PageAsk::player);

        @Override
        public Type<PageAsk> type() {
            return TYPE;
        }
    }

    public record PageAct(String action, String player, String key) implements CustomPacketPayload {
        public static final Type<PageAct> TYPE = new Type<>(SKM4Fair.id("page_act"));
        public static final StreamCodec<ByteBuf, PageAct> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(16), PageAct::action, ByteBufCodecs.stringUtf8(16), PageAct::player,
            ByteBufCodecs.stringUtf8(256), PageAct::key, PageAct::new);

        @Override
        public Type<PageAct> type() {
            return TYPE;
        }
    }

    public record PageData(String json) implements CustomPacketPayload {
        public static final Type<PageData> TYPE = new Type<>(SKM4Fair.id("page_data"));
        public static final StreamCodec<ByteBuf, PageData> CODEC = ByteBufCodecs.stringUtf8(262144).map(PageData::new, PageData::json);

        @Override
        public Type<PageData> type() {
            return TYPE;
        }
    }

    /** Opens the page on a player; sent right after the core opened its panel. */
    public record PageOpen(String player) implements CustomPacketPayload {
        public static final Type<PageOpen> TYPE = new Type<>(SKM4Fair.id("page_open"));
        public static final StreamCodec<ByteBuf, PageOpen> CODEC = ByteBufCodecs.stringUtf8(16).map(PageOpen::new, PageOpen::player);

        @Override
        public Type<PageOpen> type() {
            return TYPE;
        }
    }
}
