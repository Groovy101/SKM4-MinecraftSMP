package dev.skm4.core.guard;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.skm4.core.SKM4Core;
import net.neoforged.fml.loading.FMLPaths;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** config/skm4core/guard.json (server only). Written on first use; /guard reload reads it again. */
public class GuardConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static GuardConfig current;

    public List<String> _help = List.of(
            "Pak Suharto, the gate guard. Place him with /guard place, then run /guard reload after changing this file.",
            "warnings: one line per punch. The punch after the last one brings out the rifle (rifleOutLine), the next one",
            "  gets finalLine, and the one after that is the shot. {player} is the player's name.",
            "talkBlocks: who else gets his lines. Players further away see and hear nothing of it.",
            "neverShoot: ids of mobs he leaves alone, for example \"minecraft:slime\".",
            "Fights between players near him: whoever hit first gets fightWarningLine, then fightAimLine, then is arrested",
            "  (arrestLine, cuffLine) and spends jailMinutes in the cell, times the number of arrests in forgetArrestsAfterDays,",
            "  at most jailMaxMinutes. Bail: bailCoins, doubled for every earlier arrest up to bailMaxCoins; victimShare of it goes to the victim.",
            "  Money is in sen, Lightman's Currency's smallest coin (copper): 100 = RM1 = 1 gold coin, 1000 = RM10 = 1 emerald coin.",
            "  Without a cell (/guard jail set) he only warns. cellBlocks: how far from that spot prisoners can go.",
            "huntBlocksPerSecond: walking is 4.3, sprinting 5.6. Keep it under 5.6 or nobody can get away.",
            "Right-clicking him: the first friendlyClicks get a chatLines line ({greeting} = selamat pagi/siang/sore/malam), the next",
            "  annoyedClicks an annoyedLines line, then lastStrawLine, and after that he only shakes his head. Clicks count as one",
            "  run while they come less than pesterSeconds apart; once ignoring, he needs calmDownSeconds without clicks.",
            "clickCooldownSeconds: clicks closer together than this are ignored (no line, not counted).");
    private transient boolean dirty;
    public double wanderBlocks = 6;
    public double shootRange = 16;
    public double secondsBetweenShots = 1.5;
    public float mobDamage = 11;
    public List<String> neverShoot = new ArrayList<>();
    public List<String> warnings = new ArrayList<>(List.of(
            "Eh! Kamu ngapain?",
            "Saya bilang berhenti. Ini sekolah, bukan ring tinju.",
            "Jangan uji kesabaran saya, {player}."));
    /** Only players this close to him get his lines and his voice, and the player he is talking to. */
    public double talkBlocks = 10;
    public String rifleOutLine = "Peringatan terakhir, {player}. Turunkan tangan.";
    public String finalLine = "Sekali lagi, kamu pulang lebih awal.";
    public double secondsBetweenPunches = 0.5;
    public double lowerRifleAfterSeconds = 10;
    public double forgetAfterSeconds = 30;
    public double escapeBlocks = 24;
    public double huntBlocksPerSecond = 5;
    public double maxBlocksFromPost = 48;
    /** He gives up the hunt after this long without getting a shot at the player. */
    public double giveUpAfterSeconds = 15;

    public double fightRange = 16;
    public double secondsBetweenFightWarnings = 2;
    /** Hits in a fight count up over this long, so slow harassment still gets past the first warning. */
    public double forgetFightsAfterSeconds = 120;
    public String fightWarningLine = "Woi! Jangan berkelahi di depan gerbang saya, {player}.";
    public String fightAimLine = "{player}, berhenti sekarang atau ikut saya.";
    public String arrestLine = "Cukup. Angkat tangan, {player}!";
    public String cuffLine = "Silakan tenangkan diri di sel.";
    public String bribedLine = "Hmm. Saya tidak lihat apa-apa. Pulang sana, {player}.";
    public List<String> chatLines = new ArrayList<>(List.of(
            "{greeting}, Dik {player}. Ada perlu apa?",
            "Gerbang aman. Tenang saja, Dik.",
            "Jangan lupa kerjakan PR-nya, ya.",
            "Hati-hati di luar sana. Kalau malam banyak zombie.",
            "Saya sudah jaga gerbang ini dari sebelum kamu lahir.",
            "Kopi saya sudah dingin... ya sudah, tugas tetap tugas.",
            "Kalau ada yang berkelahi di sini, saya yang urus.",
            "Seragamnya dirapikan, Dik. Ini sekolah."));
    public List<String> annoyedLines = new ArrayList<>(List.of(
            "Iya, iya. Ada apa lagi?",
            "Dik, saya lagi bertugas. Jangan ganggu terus.",
            "Kamu tidak ada kerjaan lain, ya?"));
    public String lastStrawLine = "Sudah. Saya tidak mau ngobrol lagi.";
    public int friendlyClicks = 3;
    public int annoyedClicks = 2;
    public double pesterSeconds = 45;
    /** Right-clicks on him closer together than this are ignored, so spamming does nothing. */
    public double clickCooldownSeconds = 2;
    public double calmDownSeconds = 120;
    /** Bumped when the built-in lines change; older files (no number) get the new defaults where they still have the old ones. */
    public int linesVersion;

    public double jailMinutes = 3;
    public double jailMaxMinutes = 15;
    public double forgetArrestsAfterDays = 7;
    public long bailCoins = 100;
    public long bailMaxCoins = 6400;
    public double victimShare = 0.5;
    public double cellBlocks = 4;

    public static GuardConfig get() {
        if (current == null) reload();
        return current;
    }

    /** False if the file could not be read; he then works with the built-in settings. */
    public static boolean reload() {
        Path p = FMLPaths.CONFIGDIR.get().resolve("skm4core").resolve("guard.json");
        try {
            if (Files.exists(p)) {
                GuardConfig c = GSON.fromJson(Files.readString(p, StandardCharsets.UTF_8), GuardConfig.class);
                if (c == null) throw new IllegalStateException("empty file");
                c.clean();
                current = c;
                if (c.dirty) {
                    try {
                        Files.writeString(p, GSON.toJson(c), StandardCharsets.UTF_8);
                    } catch (Exception e) {
                        SKM4Core.LOG.warn("[SKM4] Could not update {} with the new lines: {}", p, e.toString());
                    }
                }
            } else {
                current = new GuardConfig();
                current.linesVersion = 2;
                Files.createDirectories(p.getParent());
                Files.writeString(p, GSON.toJson(current), StandardCharsets.UTF_8);
            }
            return true;
        } catch (Exception e) {
            SKM4Core.LOG.error("[SKM4] Could not read {}: {}. The guard uses the built-in settings.", p, e.toString());
            current = new GuardConfig();
            return false;
        }
    }

    private void clean() {
        if (warnings == null) warnings = new ArrayList<>();
        if (neverShoot == null) neverShoot = new ArrayList<>();
        warnings.removeIf(Objects::isNull);
        if (linesVersion < 2) {
            // Pak Suharto speaks Indonesian since lines version 2. Lines an admin changed stay as they are.
            GuardConfig d = new GuardConfig();
            if (warnings.equals(List.of("Eh! What are you doing?", "I said stop. This is a school, not a boxing ring.", "Don't test my patience, {player}."))) warnings = d.warnings;
            if ("Last warning, {player}. Hands down.".equals(rifleOutLine)) rifleOutLine = d.rifleOutLine;
            if ("One more and you're going home early.".equals(finalLine)) finalLine = d.finalLine;
            if ("Oi! No fighting at my gate, {player}.".equals(fightWarningLine)) fightWarningLine = d.fightWarningLine;
            if ("{player}, stop it now or you're coming with me.".equals(fightAimLine)) fightAimLine = d.fightAimLine;
            if ("That's it. Hands up, {player}!".equals(arrestLine)) arrestLine = d.arrestLine;
            if ("You can cool off in the cell.".equals(cuffLine)) cuffLine = d.cuffLine;
            if ("Hmm. I saw nothing. Go home, {player}.".equals(bribedLine)) bribedLine = d.bribedLine;
            linesVersion = 2;
            dirty = true;
        }
        if (chatLines == null) chatLines = new ArrayList<>();
        if (annoyedLines == null) annoyedLines = new ArrayList<>();
        chatLines.removeIf(Objects::isNull);
        annoyedLines.removeIf(Objects::isNull);
        if (lastStrawLine == null) lastStrawLine = "";
        friendlyClicks = (int) limit(friendlyClicks, 0, 50);
        annoyedClicks = (int) limit(annoyedClicks, 0, 50);
        pesterSeconds = limit(pesterSeconds, 2, 3600);
        clickCooldownSeconds = limit(clickCooldownSeconds, 0.5, 30);
        calmDownSeconds = limit(calmDownSeconds, 2, 3600);
        if (rifleOutLine == null) rifleOutLine = "";
        if (finalLine == null) finalLine = "";
        if (fightWarningLine == null) fightWarningLine = "";
        if (fightAimLine == null) fightAimLine = "";
        if (arrestLine == null) arrestLine = "";
        if (cuffLine == null) cuffLine = "";
        if (bribedLine == null) bribedLine = "";
        fightRange = limit(fightRange, 2, 48);
        secondsBetweenFightWarnings = limit(secondsBetweenFightWarnings, 0, 30);
        forgetFightsAfterSeconds = limit(forgetFightsAfterSeconds, 5, 3600);
        jailMinutes = limit(jailMinutes, 0.1, 1440);
        jailMaxMinutes = limit(jailMaxMinutes, jailMinutes, 1440);
        forgetArrestsAfterDays = limit(forgetArrestsAfterDays, 0, 3650);
        bailCoins = (long) limit(bailCoins, 0, 1e12);
        bailMaxCoins = (long) limit(bailMaxCoins, bailCoins, 1e12);
        victimShare = limit(victimShare, 0, 1);
        cellBlocks = limit(cellBlocks, 1, 32);
        talkBlocks = limit(talkBlocks, 0, 64);
        wanderBlocks = limit(wanderBlocks, 0, 32);
        shootRange = limit(shootRange, 2, 48);
        secondsBetweenShots = limit(secondsBetweenShots, 0.25, 60);
        mobDamage = (float) limit(mobDamage, 0, 10000);
        secondsBetweenPunches = limit(secondsBetweenPunches, 0, 10);
        lowerRifleAfterSeconds = limit(lowerRifleAfterSeconds, 1, 600);
        forgetAfterSeconds = limit(forgetAfterSeconds, 1, 3600);
        escapeBlocks = limit(escapeBlocks, 4, 64);
        huntBlocksPerSecond = limit(huntBlocksPerSecond, 1, 10);
        giveUpAfterSeconds = limit(giveUpAfterSeconds, 2, 600);
        maxBlocksFromPost = limit(maxBlocksFromPost, 4, 128);
    }

    private static double limit(double v, double min, double max) {
        return Double.isNaN(v) ? min : Math.max(min, Math.min(max, v));
    }
}
