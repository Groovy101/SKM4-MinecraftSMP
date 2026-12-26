package dev.skm4.menu;

public interface Reload {
    net.minecraft.server.packs.resources.ReloadInstance skm4menu$reload();
    /** The game waits two seconds after loading for its own fade, and takes no clicks meanwhile. The school does not need that. */
    void skm4menu$hurry();
}
