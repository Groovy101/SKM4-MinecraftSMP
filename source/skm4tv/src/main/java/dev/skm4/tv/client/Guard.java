package dev.skm4.tv.client;

import com.cinemamod.mcef.MCEFClient;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.callback.CefBeforeDownloadCallback;
import org.cef.callback.CefDownloadItem;
import org.cef.callback.CefDownloadItemCallback;
import org.cef.callback.CefFileDialogCallback;
import org.cef.callback.CefJSDialogCallback;
import org.cef.handler.*;
import org.cef.misc.BoolRef;
import org.cef.network.CefRequest;

import java.util.Vector;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The fence around a CEF client that belongs to the TV alone, so every browser of it is a browser of the TV. No other mod can take the places of the handlers there: each
 * kind is only taken once. No Minecraft in here, so that the try-out in a folder beside the source uses the very same code.
 */
public final class Guard {
    private Guard() {}

    /** said: what a page reports about itself. born: Chromium has really made the browser. */
    public static void set(MCEFClient client, BiConsumer<CefBrowser, String> said, Consumer<CefBrowser> born) {
        var cef = client.getHandle();
        cef.addRequestHandler(new CefRequestHandlerAdapter() {
            @Override public boolean onBeforeBrowse(CefBrowser b, CefFrame f, CefRequest r, boolean gesture, boolean redirect) {
                return !(f.isMain() ? Fence.page(r.getURL()) : Fence.load(r.getURL()));
            }
            @Override public boolean onOpenURLFromTab(CefBrowser b, CefFrame f, String url, boolean gesture) { return true; }
            @Override public CefResourceRequestHandler getResourceRequestHandler(CefBrowser b, CefFrame f, CefRequest r, boolean navigation, boolean download, String by, BoolRef off) {
                return new CefResourceRequestHandlerAdapter() {
                    @Override public boolean onBeforeResourceLoad(CefBrowser b, CefFrame f, CefRequest r) {
                        if (!Fence.load(r.getURL())) return true;
                        if (r.getResourceType() == CefRequest.ResourceType.RT_MAIN_FRAME) r.setReferrer(Fence.REFERER, CefRequest.ReferrerPolicy.REFERRER_POLICY_DEFAULT);
                        return false;
                    }
                    @Override public void onProtocolExecution(CefBrowser b, CefFrame f, CefRequest r, BoolRef allow) { allow.set(false); }
                };
            }
            @Override public void onRenderProcessTerminated(CefBrowser b, TerminationStatus status) { said.accept(b, "error"); }
        });
        cef.addLifeSpanHandler(new CefLifeSpanHandlerAdapter() {
            @Override public boolean onBeforePopup(CefBrowser b, CefFrame f, String url, String name) { return true; }
            @Override public void onAfterCreated(CefBrowser b) { born.accept(b); }
        });
        cef.addDownloadHandler(new CefDownloadHandler() {
            // A download only starts when somebody says so.
            @Override public void onBeforeDownload(CefBrowser b, CefDownloadItem item, String name, CefBeforeDownloadCallback go) {}
            @Override public void onDownloadUpdated(CefBrowser b, CefDownloadItem item, CefDownloadItemCallback c) { c.cancel(); }
        });
        cef.addJSDialogHandler(new CefJSDialogHandlerAdapter() {
            @Override public boolean onJSDialog(CefBrowser b, String origin, JSDialogType type, String message, String text, CefJSDialogCallback c, BoolRef quiet) {
                quiet.set(true);
                return false;
            }
        });
        cef.addDialogHandler(new CefDialogHandler() {
            @Override public boolean onFileDialog(CefBrowser b, FileDialogMode mode, String title, String path, Vector<String> filters, CefFileDialogCallback c) {
                c.Cancel();
                return true;
            }
        });
        client.addDisplayHandler(new CefDisplayHandlerAdapter() {
            @Override public boolean onConsoleMessage(CefBrowser b, org.cef.CefSettings.LogSeverity level, String message, String source, int line) {
                if (message.startsWith("SKM4TV ")) said.accept(b, message.substring(7));
                return true;
            }
        });
    }
}
