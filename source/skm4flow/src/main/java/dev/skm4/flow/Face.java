package dev.skm4.flow;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.neoforged.fml.loading.FMLPaths;

/**
 * The own skin while no world is there. A server can give players a skin the account does not have, so the one worn last is
 * kept in a small file of this mod and worn again after the next start.
 */
final class Face {
    private static PlayerSkin worn;
    private static CompletableFuture<PlayerSkin> loading;
    private static double asked;

    private Face() {}

    private static Path file() { return FMLPaths.CONFIGDIR.get().resolve("skm4flow-skin.json"); }

    static void set(PlayerSkin s) { if (s != null) worn = s; }

    static boolean ready() { return worn != null || load().isDone(); }

    static double waited() { return Flow.now() - asked; }

    static PlayerSkin skin() {
        if (worn != null) return worn;
        PlayerSkin s = null;
        try { if (load().isDone()) s = load().getNow(null); } catch (RuntimeException e) { Flow.LOG.debug("[SKM4 Flow] no skin for the menu", e); }
        if (s == null) return DefaultPlayerSkin.get(Minecraft.getInstance().getUser().getProfileId());
        return worn = s;
    }

    private static CompletableFuture<PlayerSkin> load() {
        if (loading != null) return loading;
        asked = Flow.now();
        Minecraft mc = Minecraft.getInstance();
        var user = mc.getUser();
        return loading = CompletableFuture.supplyAsync(() -> {
            GameProfile kept = read(new GameProfile(user.getProfileId(), user.getName()));
            // The game itself asks for the profile when it starts. This only waits for that answer, away from the main thread.
            return kept != null ? kept : mc.getGameProfile();
        }, Util.ioPool()).thenComposeAsync(p -> mc.getSkinManager().getOrLoad(p), mc);
    }

    private static GameProfile read(GameProfile own) {
        try {
            if (!Files.exists(file())) return null;
            JsonObject o = JsonParser.parseString(Files.readString(file())).getAsJsonObject();
            if (!own.getName().equals(o.get("name").getAsString())) return null;
            String signature = o.has("signature") ? o.get("signature").getAsString() : null;
            own.getProperties().put("textures", new Property("textures", o.get("value").getAsString(), signature));
            return own;
        } catch (Exception e) {
            Flow.LOG.debug("[SKM4 Flow] The kept skin could not be read", e);
            return null;
        }
    }

    /** Called when leaving, while the game still knows what the server said about this player. */
    static void remember(LocalPlayer me) {
        Flow.guard("Keeping the skin", () -> {
            set(me.getSkin());
            var info = me.connection.getPlayerInfo(me.getUUID());
            if (info == null) return;
            Property p = info.getProfile().getProperties().get("textures").stream().findFirst().orElse(null);
            String name = Minecraft.getInstance().getUser().getName();
            Util.ioPool().execute(() -> {
                try {
                    if (p == null) { Files.deleteIfExists(file()); return; }
                    JsonObject o = new JsonObject();
                    o.addProperty("name", name);
                    o.addProperty("value", p.value());
                    if (p.signature() != null) o.addProperty("signature", p.signature());
                    Files.writeString(file(), o.toString());
                } catch (Exception e) {
                    Flow.LOG.debug("[SKM4 Flow] The skin could not be kept", e);
                }
            });
        });
    }
}
