package dev.skm4.menu;

import net.minecraft.client.gui.components.toasts.SystemToast;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(value = "skm4menu", dist = Dist.CLIENT)
public final class SKM4Menu {
    public static final Logger LOG = LoggerFactory.getLogger("SKM4 Menu");

    public SKM4Menu() {
        Settings.load();
        Menu.prepare();
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ScreenEvent.Opening e) -> Menu.opening(e));
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Closing e) -> { Pause.hand(false); Joining.closing(e.getScreen()); });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.MouseButtonPressed.Pre e) -> Pause.click(e));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ScreenEvent.Init.Post e) -> Menu.afterInit(e));
        NeoForge.EVENT_BUS.addListener((ScreenEvent.KeyPressed.Pre e) -> Menu.key(e));
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (net.neoforged.neoforge.client.event.RenderGuiEvent.Pre e) -> { if (Pause.hidesHud()) e.setCanceled(true); });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderHandEvent e) -> { if (Pause.hidesHud()) e.setCanceled(true); });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (net.neoforged.neoforge.client.event.RenderTooltipEvent.Color e) -> Wood.tooltip(e));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> Menu.tick());
        // "Chat messages can't be verified" comes up on every join and only worries new players.
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ToastAddEvent e) -> {
            if (e.getToast() instanceof SystemToast t && t.getToken() == SystemToast.SystemToastId.UNSECURE_SERVER_WARNING) e.setCanceled(true);
        });
    }
}
