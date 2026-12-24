package dev.skm4.core.courier;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.skm4.core.SKM4Core;
import net.neoforged.fml.loading.FMLPaths;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * config/skm4core/newsletter.json (server only). Change "id" to publish a new issue: every player who
 * has not signed that id gets a courier visit. Text supports &-colour codes (&6 gold, &l bold, &r reset)
 * and the placeholders {player}, {server}, {courier}, {online}.
 */
public class NewsletterConfig {
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public List<String> _help = List.of(
            "Change 'id' to send a new issue to everyone (players sign each issue once). Then run /newsletter reload.",
            "Text can use &-colour codes (&6 gold, &a green, &l bold, &o italic, &r reset) and {player} {server} {courier} {online}.",
            "icon / headerIcon: any item id, drawn from the game's own item art.",
            "rules: one entry per rule, numbered by the game. rulesNote: the line under them. Rules are shown as written, in one language.",
            "signPrompt (Malay) and signPromptEn (English): the consent text. Players switch BM/EN on the letter; BM comes first.",
            "sections: news, shown above the rules. Leave it empty for a rules-only letter. Example entry:",
            "  { \"icon\": \"minecraft:bell\", \"heading\": \"Title\", \"lines\": [ \"First paragraph\", \"Second paragraph\" ] }",
            "Timing: loginDelaySeconds after joining; the courier follows for followSeconds, comes back after snoozeMinutes,",
            "  and gives up for the session after maxVisitsPerSession ignored visits. It only comes by when the player is safe:",
            "  not hurt or attacking recently, no hostile mob or boss nearby, not falling, swimming, burning or gliding.");
    public boolean enabled = true;
    public String id = "skm4-peraturan-1";
    public String courierName = "Pak Suharto";
    public String serverName = "SKM4";
    public String title = "Peraturan SKM";
    public String issue = "Edisi 1";
    public String date = "Februari 2027";
    public String headerIcon = "minecraft:writable_book";
    public List<String> intro = new ArrayList<>(List.of(
            "Para guru minta saya serahkan ini ke setiap murid sebelum mulai.",
            "Ini peraturan sekolah. Tolong dibaca, lalu tanda tangan di bawah."));
    public List<Section> sections = new ArrayList<>();
    public List<String> rules = new ArrayList<>();
    public String rulesNote = "";
    public List<String> terms = new ArrayList<>();
    public String signPrompt = "Saya, {player}, telah membaca semua peraturan di atas dan bersetuju untuk mematuhinya sepanjang berada di Sekolah Kebangsaan Monaz.";
    public String signPromptEn = "I, {player}, have read all the rules above and agree to follow them for as long as I am at Sekolah Kebangsaan Monaz.";
    public boolean keepsakeBook = true;
    public int loginDelaySeconds = 20;
    public int followSeconds = 240;
    public int snoozeMinutes = 15;
    public int maxVisitsPerSession = 3;
    public int reminderSeconds = 30;

    public static class Section {
        public String icon;
        public String heading;
        public List<String> lines = new ArrayList<>();
    }

    static NewsletterConfig defaults() {
        NewsletterConfig c = new NewsletterConfig();
        c.rules.addAll(List.of(
                "Hormat-menghormati hasil kerja kreatif orang sekeliling.",
                "Mencuri atau merosakkan harta rumah pelajar akan dikenakan hukuman.",
                "Dilarang menggunakan sebarang cheat mode atau x-ray mode.",
                "Makanan sekolah tidak dibenarkan dibawa pulang. Hanya dibenarkan makan di dalam sekolah.",
                "Portal Nether hanya dibenarkan di sekolah sahaja dan dilarang dibina secara individu.",
                "Dilarang menukar skin Minecraft anda. Hanya dibenarkan menukar atau mengedit pakaian sahaja.",
                "Wither hanya boleh di-spawn di arena.",
                "Dilarang membina rumah anda berdekatan kawasan sekolah bagi mengelakkan lag.",
                "Pembinaan rumah pelajar hanya di Overworld sahaja.",
                "Player versus Player (PvP) dibenarkan di arena sahaja.",
                "Dilarang mengambil waystone villager, tetapi dibenarkan menamakan semula dan mengambil waystone yang terbiar."));
        c.rulesNote = "Segala pelanggaran 11 akta peraturan Sekolah Kebangsaan Monaz akan dikenakan hukuman yang setimpal.";
        return c;
    }

    public static Path path() {
        return FMLPaths.CONFIGDIR.get().resolve("skm4core").resolve("newsletter.json");
    }

    public static NewsletterConfig load() {
        Path p = path();
        try {
            if (!Files.exists(p)) {
                Files.createDirectories(p.getParent());
                NewsletterConfig d = defaults();
                Files.writeString(p, GSON.toJson(d), StandardCharsets.UTF_8);
                return d;
            }
            NewsletterConfig c = GSON.fromJson(Files.readString(p, StandardCharsets.UTF_8), NewsletterConfig.class);
            return sanitize(c);
        } catch (Exception e) {
            SKM4Core.LOG.error("[SKM4] Could not read {}: {}. The courier is paused until it is fixed.", p, e.toString());
            NewsletterConfig off = defaults();
            off.enabled = false;
            return off;
        }
    }

    /** Checks a letter read from the file or sent by the admin editor, and trims it to what the packets can carry. */
    public static NewsletterConfig sanitize(NewsletterConfig c) {
        {
            if (c == null || c.id == null || c.id.isBlank()) throw new IllegalStateException("missing id");
            if (c.sections == null) c.sections = new ArrayList<>();
            if (c.terms == null) c.terms = new ArrayList<>();
            if (c.rules == null) c.rules = new ArrayList<>();
            c.rules.removeIf(java.util.Objects::isNull);
            if (c.intro == null) c.intro = new ArrayList<>();
            // Pak Suharto speaks Indonesian now: swap the old English default lines, keep anything an admin wrote.
            if (c.intro.equals(List.of("The teachers asked me to hand this to every student before you start.",
                    "These are the school rules. Please read them and sign at the bottom."))) c.intro = new ArrayList<>(new NewsletterConfig().intro);
            // Keep within what the network packets can carry.
            if (c.id.length() > 100) c.id = c.id.substring(0, 100);
            c.intro.removeIf(java.util.Objects::isNull);
            c.intro.replaceAll(l -> l.length() > 1000 ? l.substring(0, 1000) : l);
            if (c.intro.size() > 40) c.intro = new ArrayList<>(c.intro.subList(0, 40));
            if (c.sections.removeIf(java.util.Objects::isNull) | c.terms.removeIf(java.util.Objects::isNull)) {
                SKM4Core.LOG.warn("[SKM4] Ignored empty entries in newsletter.json");
            }
            for (Section sec : c.sections) {
                if (sec.lines == null) sec.lines = new ArrayList<>();
                sec.lines.removeIf(java.util.Objects::isNull);
                if (sec.heading == null) sec.heading = "";
            }
            if (c.sections.size() > 20) c.sections = new ArrayList<>(c.sections.subList(0, 20));
            if (c.rules.size() > 60) c.rules = new ArrayList<>(c.rules.subList(0, 60));
            for (String f : new String[]{"title", "issue", "date"}) {
                try {
                    var field = NewsletterConfig.class.getField(f);
                    if (field.get(c) == null) field.set(c, "");
                } catch (ReflectiveOperationException ignored) {}
            }
            if (c.signPrompt == null) c.signPrompt = "";
            if (c.signPromptEn == null) c.signPromptEn = "";
            if (c.rulesNote == null) c.rulesNote = "";
            if (c.courierName == null || c.courierName.isBlank()) c.courierName = "Pak Suharto";
            if (c.serverName == null) c.serverName = "SKM4";
            if (GSON.toJson(c).length() > 200_000) throw new IllegalStateException("the letter is too long");
            return c;
        }
    }

    /** Writes the letter to newsletter.json. The old file is kept as newsletter.json.bak. */
    public static void save(NewsletterConfig c) throws java.io.IOException {
        Path p = path();
        Files.createDirectories(p.getParent());
        if (Files.exists(p)) Files.copy(p, p.resolveSibling("newsletter.json.bak"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        Files.writeString(p, GSON.toJson(c), StandardCharsets.UTF_8);
    }
}
