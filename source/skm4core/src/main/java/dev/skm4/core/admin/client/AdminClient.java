package dev.skm4.core.admin.client;

import com.google.gson.JsonParser;
import dev.skm4.core.admin.AdminNet;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/** Client end of the /admin packets. Only loaded on the client (called from handlers that run there). */
public final class AdminClient {
    private AdminClient() {}

    private static int nextId = 1;

    public static void open(AdminNet.Open p) {
        Minecraft.getInstance().setScreen(new AdminScreen(JsonParser.parseString(p.json()).getAsJsonObject()));
    }

    public static void data(AdminNet.Data p) {
        if (Minecraft.getInstance().screen instanceof AdminScreen s) s.onData(p);
        else if (Minecraft.getInstance().screen instanceof NewsletterEditorScreen e) e.onData(p);
    }

    public static void result(AdminNet.Result p) {
        if (Minecraft.getInstance().screen instanceof AdminScreen s) s.onResult(p);
        else if (Minecraft.getInstance().screen instanceof NewsletterEditorScreen e) e.onResult(p);
        else if (Minecraft.getInstance().player != null && !p.ok()) Minecraft.getInstance().gui.setOverlayMessage(Component.literal(p.text()), false);
    }

    static int query(String kind, String... args) {
        int id = nextId++;
        PacketDistributor.sendToServer(new AdminNet.Query(id, kind, List.of(args)));
        return id;
    }

    static void act(String action, String... args) {
        PacketDistributor.sendToServer(new AdminNet.Act(nextId++, action, List.of(args)));
    }
}
