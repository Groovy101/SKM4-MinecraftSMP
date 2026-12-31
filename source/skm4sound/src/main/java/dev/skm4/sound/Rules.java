package dev.skm4.sound;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** The settings of the server (config/skm4sound-common.toml) and who may use the devices. */
public final class Rules {
    private Rules() {}
    static final ModConfigSpec SPEC;
    static final ModConfigSpec.IntValue TALKERS, PA_SECONDS;
    static {
        var b = new ModConfigSpec.Builder();
        TALKERS = b.comment("How many people may talk through the speakers of one zone at the same time.").defineInRange("talkers", 2, 1, 6);
        PA_SECONDS = b.comment("After so many seconds an announcement of the PA device ends by itself.").defineInRange("announcementSeconds", 180, 10, 1800);
        SPEC = b.build();
    }

    /** Staff: operators, and everybody added with /sound allow. Only they use the console, change settings, and place or break devices. */
    public static boolean may(ServerPlayer p) { return p.hasPermissions(2) || Zones.of(p.server).allowed.containsKey(p.getUUID()); }

    /** Who may talk through a wireless microphone, a stand and the PA device: everybody, until /sound microphones staff. */
    public static boolean mayTalk(ServerPlayer p) { return !Zones.of(p.server).staffOnly || may(p); }

    /** What each game was told last about being staff. */
    static final Map<UUID, Boolean> told = new ConcurrentHashMap<>();
}
