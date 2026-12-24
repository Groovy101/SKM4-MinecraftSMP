package dev.skm4.fair;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/** File fingerprints. packwiz lists a file by sha1, sha256 or sha512 depending on where it came from, so we make all three at once. */
public final class Hashes {
    /** Hex digits that are compared. 128 bits are plenty, and a report of 250 files stays small. */
    public static final int LENGTH = 32;

    private static final Set<String> JUNK = Set.of(".DS_Store", "Thumbs.db", "desktop.ini");

    private Hashes() {
    }

    /** sha1 in full, because Modrinth can name a file by it, then sha256 and sha512 cut to {@link #LENGTH}. */
    public static List<String> of(Path file) throws IOException {
        MessageDigest[] all = {digest("SHA-1"), digest("SHA-256"), digest("SHA-512")};
        byte[] buf = new byte[1 << 16];
        try (InputStream in = Files.newInputStream(file)) {
            for (int n; (n = in.read(buf)) > 0; ) {
                for (MessageDigest d : all) {
                    d.update(buf, 0, n);
                }
            }
        }
        return List.of(HexFormat.of().formatHex(all[0].digest()), cut(all[1]), cut(all[2]));
    }

    /** A folder pack: every file in it by path and content, so no single file can be changed unseen. */
    public static List<String> ofFolder(Path dir) throws IOException {
        MessageDigest sum = digest("SHA-256");
        try (Stream<Path> all = Files.walk(dir)) {
            for (Path p : (Iterable<Path>) all.filter(Files::isRegularFile).filter(p -> !JUNK.contains(p.getFileName().toString())).sorted()::iterator) {
                sum.update(dir.relativize(p).toString().replace('\\', '/').getBytes(StandardCharsets.UTF_8));
                sum.update(of(p).get(1).getBytes(StandardCharsets.UTF_8));
            }
        }
        return List.of(cut(sum));
    }

    /** What the approved list is keyed by. */
    public static String key(String hash) {
        return hash.length() > LENGTH ? hash.substring(0, LENGTH) : hash;
    }

    public static String hex(String algorithm, byte[] data) {
        return HexFormat.of().formatHex(digest(algorithm).digest(data));
    }

    private static String cut(MessageDigest d) {
        return HexFormat.of().formatHex(d.digest()).substring(0, LENGTH);
    }

    private static MessageDigest digest(String name) {
        try {
            return MessageDigest.getInstance(name);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
