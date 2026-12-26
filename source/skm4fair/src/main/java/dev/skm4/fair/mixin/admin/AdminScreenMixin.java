package dev.skm4.fair.mixin.admin;

import com.google.gson.JsonObject;
import dev.skm4.fair.client.AdminPanel;
import dev.skm4.fair.client.FairPage;
import java.util.Arrays;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.PlayerSkin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds one more page, "Fair play", to the core's /admin panel, and marks flagged players on the pages it already has. */
@Pseudo
@Mixin(targets = "dev.skm4.core.admin.client.AdminScreen", remap = false)
public abstract class AdminScreenMixin implements AdminPanel {
    @Shadow
    @Final
    @Mutable
    private static String[] PAGES;
    @Shadow
    @Final
    @Mutable
    private static int[] PAGE_COL;
    @Shadow
    @Final
    @Mutable
    private static String[][] NOTES;
    @Unique
    private static int skm4fair$page = -1;

    @Shadow
    private int page;
    @Shadow
    private int listScroll;
    /** Right end of the list on the left; the core scrolls that itself. */
    @Shadow
    private int listRight;
    @Shadow
    private float scale;
    @Shadow
    private String selected;
    @Shadow
    private String last;
    @Shadow
    private boolean lastOk;

    @Shadow
    private int button(GuiGraphics g, int x, int y, String label, int face, boolean enabled, Runnable run) {
        throw new AssertionError();
    }

    @Shadow
    private void panel(GuiGraphics g, int x, int y, int w, int h) {
        throw new AssertionError();
    }

    @Shadow
    private void scrollbar(GuiGraphics g, int x, int y, int h, int pos, int shown, int total) {
        throw new AssertionError();
    }

    @Shadow
    private void drawPlayerList(GuiGraphics g, int x, int y, int w, int h) {
        throw new AssertionError();
    }

    @Shadow
    private void hit(int x, int y, int w, int h, Runnable run) {
        throw new AssertionError();
    }

    @Shadow
    private boolean in(int x, int y, int w, int h) {
        throw new AssertionError();
    }

    @Shadow
    private String clip(String s, int w) {
        throw new AssertionError();
    }

    @Shadow
    private PlayerSkin skin(String uuid) {
        throw new AssertionError();
    }

    @Shadow
    private void ask(String title, String text, String button, Runnable then) {
        throw new AssertionError();
    }

    @Shadow
    private void select(String name) {
        throw new AssertionError();
    }

    @Shadow
    private void setPage(int p) {
        throw new AssertionError();
    }

    // ---- the page ----

    @Inject(method = "<clinit>", at = @At("TAIL"))
    private static void skm4fair$addPage(CallbackInfo ci) {
        int n = PAGES.length;
        PAGES = Arrays.copyOf(PAGES, n + 1);
        PAGES[n] = FairPage.TITLE;
        PAGE_COL = Arrays.copyOf(PAGE_COL, n + 1);
        PAGE_COL[n] = FairPage.TAB;
        NOTES = Arrays.copyOf(NOTES, n + 1);
        NOTES[n] = FairPage.NOTES;
        skm4fair$page = n;
    }

    @Inject(method = "tab", at = @At("TAIL"))
    private void skm4fair$count(GuiGraphics g, int i, int x, int y, int w, int h, CallbackInfo ci) {
        if (i == skm4fair$page) {
            FairPage.tabCount(g, x, y, w);
        }
    }

    /** The core draws the server tools for every page number it doesn't know. */
    @Inject(method = "drawTools", at = @At("HEAD"), cancellable = true)
    private void skm4fair$draw(GuiGraphics g, int x, int y, int w, int h, CallbackInfo ci) {
        if (fair$onPage()) {
            FairPage.draw(this, g, x, y, w, h);
            ci.cancel();
        }
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void skm4fair$fresh(JsonObject info, CallbackInfo ci) {
        FairPage.fresh();
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void skm4fair$tick(CallbackInfo ci) {
        FairPage.tick(this);
    }

    @Inject(method = "select", at = @At("TAIL"))
    private void skm4fair$select(String name, CallbackInfo ci) {
        if (fair$onPage()) {
            FairPage.selected(name);
        }
    }

    /** A click on the tab that is already open leads back to the list of everybody. */
    @Inject(method = "setPage", at = @At("HEAD"))
    private void skm4fair$back(int p, CallbackInfo ci) {
        if (fair$onPage() && p == page) {
            selected = null;
        }
    }

    @Inject(method = "setPage", at = @At("TAIL"))
    private void skm4fair$setPage(int p, CallbackInfo ci) {
        if (fair$onPage()) {
            FairPage.selected(selected == null ? "" : selected);
        }
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void skm4fair$scroll(double x, double y, double sx, double sy, CallbackInfoReturnable<Boolean> cir) {
        if (fair$onPage() && x / scale > listRight) {
            cir.setReturnValue(FairPage.scrolled(sy));
        }
    }

    // ---- marks on the other pages ----

    @Inject(method = "playerRow", at = @At("TAIL"))
    private void skm4fair$mark(GuiGraphics g, JsonObject player, int x, int y, int w, int h, CallbackInfo ci) {
        FairPage.rowMark(g, x, y, w, h, player.get("name").getAsString());
    }

    @Inject(method = "tags", at = @At("RETURN"))
    private void skm4fair$nameTag(GuiGraphics g, String name, int x, int y, CallbackInfoReturnable<Integer> cir) {
        FairPage.nameTag(this, g, cir.getReturnValue(), y, name);
    }

    // ---- AdminPanel ----

    @Override
    public int fair$button(GuiGraphics g, int x, int y, String label, int face, boolean enabled, Runnable run) {
        return button(g, x, y, label, face, enabled, run);
    }

    @Override
    public void fair$scrollbar(GuiGraphics g, int x, int y, int h, int pos, int shown, int total) {
        scrollbar(g, x, y, h, pos, shown, total);
    }

    @Override
    public void fair$panel(GuiGraphics g, int x, int y, int w, int h) {
        panel(g, x, y, w, h);
    }

    @Override
    public void fair$playerList(GuiGraphics g, int x, int y, int w, int h) {
        drawPlayerList(g, x, y, w, h);
    }

    @Override
    public void fair$hit(int x, int y, int w, int h, Runnable run) {
        hit(x, y, w, h, run);
    }

    @Override
    public boolean fair$in(int x, int y, int w, int h) {
        return in(x, y, w, h);
    }

    @Override
    public String fair$clip(String s, int w) {
        return clip(s, w);
    }

    @Override
    public PlayerSkin fair$skin(String uuid) {
        return skin(uuid);
    }

    @Override
    public void fair$confirm(String title, String text, String button, Runnable then) {
        ask(title, text, button, then);
    }

    @Override
    public String fair$selected() {
        return selected;
    }

    @Override
    public void fair$select(String name) {
        select(name);
    }

    @Override
    public void fair$clear() {
        selected = null;
        FairPage.selected("");
    }

    @Override
    public boolean fair$onPage() {
        return skm4fair$page >= 0 && page == skm4fair$page;
    }

    @Override
    public void fair$openPage() {
        if (skm4fair$page >= 0) {
            setPage(skm4fair$page);
        }
    }

    @Override
    public void fair$say(String text, boolean ok) {
        last = text;
        lastOk = ok;
    }
}
