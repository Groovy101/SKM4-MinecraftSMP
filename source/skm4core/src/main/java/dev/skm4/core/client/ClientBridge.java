package dev.skm4.core.client;

import dev.skm4.core.net.SkmNetwork;
import net.minecraft.client.Minecraft;

/** Only ever loaded on the client (called from a network handler that only runs there). */
public final class ClientBridge {
    private ClientBridge() {}

    public static void openNewsletter(SkmNetwork.OpenNewsletter payload) {
        Minecraft.getInstance().setScreen(new NewsletterScreen(payload));
    }

    public static void arrestState(SkmNetwork.ArrestState payload) {
        ArrestClient.handle(payload);
    }

    public static void openBail(SkmNetwork.OpenBail payload) {
        var screen = Minecraft.getInstance().screen;
        if (screen == null || screen instanceof BailScreen) Minecraft.getInstance().setScreen(new BailScreen(payload));
    }
}
