package dev.skm4.fair.mixin.admin;

import com.google.gson.JsonObject;
import dev.skm4.fair.client.AdminPanel;
import dev.skm4.fair.client.FairPage;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds the fifth page, "Fair play", to the core's /admin panel, and marks flagged players on the pages it already has. */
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
    @Shadow
    private int vw;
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
    private void scrollbar(GuiGraphics g, int x, int y, int h, int pos, int shown, int total) {
        throw new AssertionError();
    }

    @Shadow
    private void drawPlayerList(GuiGraphics g, int x, int y, int w, int h) {
        throw new AssertionError();
    }

    @Shadow
    private List<JsonObject> visiblePlayers() {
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

    // ---- the fifth page ----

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

    /** The "Good to know" note starts one row lower, or the fifth page would sit on top of it. */
    @ModifyConstant(method = "drawLeft", constant = @Constant(intValue = 74))
    private int skm4fair$noteLower(int y) {
        return y + 13;
    }

    @Inject(method = "drawLeft", at = @At("TAIL"))
    private void skm4fair$count(GuiGraphics g, int x, int y, int w, int h, CallbackInfo ci) {
        FairPage.tabCount(g, x, y + 12 + skm4fair$page * 13, w);
    }

    /** The core draws its last page for every number it doesn't know. */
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
        // Left of this line is the player list, which the core scrolls itself.
        int left = (vw - Math.min(vw - 8, 760)) / 2 + 12 + 112 + 8 + 124;
        if (fair$onPage() && x / scale > left) {
            cir.setReturnValue(FairPage.scrolled(sy));
        }
    }

    // ---- marks on the other pages ----

    /** Same rows as the core just drew. */
    @Inject(method = "drawPlayerList", at = @At("TAIL"))
    private void skm4fair$marks(GuiGraphics g, int x, int y, int w, int h, CallbackInfo ci) {
        List<JsonObject> list = visiblePlayers();
        int rows = Math.max(1, (h - 32) / 14);
        for (int i = 0; i < rows && listScroll + i < list.size(); i++) {
            FairPage.rowMark(g, x, y + 12 + i * 14, w, list.get(listScroll + i).get("name").getAsString());
        }
    }

    @Inject(method = "drawPlayers", at = @At("TAIL"))
    private void skm4fair$nameTag(GuiGraphics g, int x, int y, int w, int h, CallbackInfo ci) {
        if (selected != null) {
            int nx = x + 124 + 10 + 30;
            var font = Minecraft.getInstance().font;
            FairPage.nameTag(this, g, nx + font.width(Component.literal(selected).withStyle(net.minecraft.ChatFormatting.BOLD)) + 8, y - 1, selected);
        }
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
