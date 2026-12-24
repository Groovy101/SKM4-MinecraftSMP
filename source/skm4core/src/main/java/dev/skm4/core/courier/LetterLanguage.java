package dev.skm4.core.courier;

import java.util.Locale;

/**
 * Wording of the letter around the rules, in Malay and English. The player switches it on the letter itself, so it
 * does not follow the game's language. The rules are never translated: they come from newsletter.json as written.
 */
public enum LetterLanguage {
    BM("BM", Locale.of("ms", "MY"), "Surat Persetujuan", "Untuk %s", "Tatal ke bawah untuk baca semua",
            "Klik ruang tandatangan di atas", "Tandatangan", "Tarikh", "✎ Klik untuk tandatangan",
            "Baca sampai habis dahulu", "Tutup", "Selesai"),
    EN("EN", Locale.ENGLISH, "Letter of Consent", "For %s", "Scroll to read everything",
            "Click the signature line to sign", "Signature", "Date", "✎ Click here to sign",
            "Read to the end first", "Close", "Done");

    public final String label;
    public final Locale locale;
    public final String consent, forPlayer, scroll, signHint, signature, date, clickToSign, readFirst, close, done;

    LetterLanguage(String label, Locale locale, String consent, String forPlayer, String scroll, String signHint,
                   String signature, String date, String clickToSign, String readFirst, String close, String done) {
        this.label = label;
        this.locale = locale;
        this.consent = consent;
        this.forPlayer = forPlayer;
        this.scroll = scroll;
        this.signHint = signHint;
        this.signature = signature;
        this.date = date;
        this.clickToSign = clickToSign;
        this.readFirst = readFirst;
        this.close = close;
        this.done = done;
    }

    /** The consent sentence from the config. An empty English text falls back to the Malay one. */
    public String prompt(NewsletterConfig c) {
        boolean en = this == EN && c.signPromptEn != null && !c.signPromptEn.isBlank();
        return en ? c.signPromptEn : c.signPrompt;
    }
}
