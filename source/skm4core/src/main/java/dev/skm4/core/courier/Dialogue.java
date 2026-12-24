package dev.skm4.core.courier;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.core.Holder;
import net.neoforged.neoforge.common.Tags;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Builds the courier's opening lines from the player's situation, so the greeting changes with the
 * time of day, weather, place, how often the courier has had to chase them, and whether it's their
 * first issue.
 */
public final class Dialogue {
    private Dialogue() {}

    public static List<String> build(ServerPlayer p, NewsletterConfig cfg, NewsletterData data, int sessionVisits, boolean preview) {
        List<String> lines = new ArrayList<>();
        Random r = new Random();
        ServerLevel level = p.serverLevel();
        String name = "&4" + p.getGameProfile().getName() + "&r";
        boolean firstIssue = !data.signed.containsKey(p.getUUID());
        int lifetimeVisits = data.visits.getOrDefault(p.getUUID(), 0);

        long time = level.getDayTime() % 24000L;
        String greet = time < 6000 ? "Selamat pagi" : time < 9000 ? "Selamat siang" : time < 12000 ? "Selamat sore"
                : time < 13500 ? "Selamat malam" : "Wah, belum tidur";

        // 1. Greeting
        if (preview) {
            lines.add(greet + ", " + name + "! Ini cuma &opratinjau&r surat, jadi tidak ada yang dicatat.");
        } else if (sessionVisits >= 3) {
            lines.add(pick(r, "Akhirnya! " + name + ", saya kejar kamu ke mana-mana!",
                    "Ketiga kalinya, akhirnya ketemu! Susah sekali dicari, " + name + "."));
        } else if (sessionVisits == 2) {
            lines.add(pick(r, "Nah, kali ini ketemu juga, " + name + "!",
                    "Saya lagi, " + name + "! Yang ini penting, janji."));
        } else if (firstIssue && lifetimeVisits <= 1) {
            lines.add(greet + ", " + name + "! Saya &6{courier}&r, kurir {server}.");
            lines.add("Kalau sekolah ada surat untukmu, saya antar langsung. Di mana pun kamu berada.");
        } else {
            lines.add(pick(r, greet + ", " + name + "! {courier} di sini, bawa surat untukmu.",
                    greet + "! Kiriman khusus untuk " + name + "!",
                    "Nah, itu dia " + name + "! Saya bawa sesuatu untukmu."));
        }

        // 2. Something about where they are
        String flavour = flavour(p, level, r);
        if (flavour != null) lines.add(flavour);

        // 3. Who else is around
        int online = p.server.getPlayerCount();
        if (online > 1) lines.add(pick(r, "Ada {online} petualang yang online sekarang. Semua dapat salinannya.",
                "{online} pemain sedang online, jadi saya sibuk sekali!"));

        // 4. The admins' own lines from the config
        lines.addAll(cfg.intro);

        // 5. The offer
        lines.add("Ini dia: &6" + cfg.title + "&r. Mau dibaca?");

        List<String> out = new ArrayList<>();
        for (String l : lines) out.add(CourierManager.fill(l, p));
        return out;
    }

    private static String flavour(ServerPlayer p, ServerLevel level, Random r) {
        Holder<Biome> biome = level.getBiome(p.blockPosition());
        if (level.dimension() == Level.NETHER) return pick(r, "Aduh, panas sekali di sini! Cepat-cepat saja, ya.",
                "Kumis saya hampir terbakar jalan ke Nether demi kamu!");
        if (level.dimension() == Level.END) return "Tempat ini bikin merinding. Tidak ada satu kursi pun buat duduk!";
        if (!level.dimension().location().getNamespace().equals("minecraft")) return pick(r,
                "Jauh sekali kamu mainnya! Lama saya cari dimensi ini.",
                "Dunia baru, kurir yang sama. Lama juga saya cari jalannya!");
        if (level.isThundering()) return "Dengar petir tadi? Hampir saja suratmu jatuh!";
        if (level.isRaining() && biome.value().hasPrecipitation()) {
            if (biome.is(Tags.Biomes.IS_SNOWY)) return "Brr! Topi saya kena salju, tapi suratmu tetap kering.";
            return "Maaf seragam saya basah. Suratmu tetap kering, sumpah!";
        }
        if (!level.canSeeSky(p.blockPosition()) && p.getY() < 40) return pick(r,
                "Lama sekali saya cari kamu di bawah sini, gelap!",
                "Kurir bukan untuk masuk gua, tahu. Tapi saya tetap datang!");
        if (biome.is(Tags.Biomes.IS_SNOWY)) return "Brr! Kumis saya sampai beku. Untung saya cepat.";
        if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH)) return "Angin lautnya enak. Cocok sambil ngopi!";
        if (biome.is(Tags.Biomes.IS_DESERT)) return "Pasir panas, tidak ada teduh... demi berita, apa sih yang tidak.";
        if (biome.is(BiomeTags.IS_JUNGLE)) return "Wah, hutan! Jadi ingat kampung saya.";
        if (biome.is(BiomeTags.IS_MOUNTAIN) || p.getY() > 140) return "Fiuh, tinggi sekali kamu! Tapi pemandangannya sepadan.";
        if (p.getY() > 100 && p.getAbilities().flying) return "Wah, kamu bisa terbang! Saya harus jalan kaki.";
        return null;
    }

    private static String pick(Random r, String... options) {
        return options[r.nextInt(options.length)];
    }
}
