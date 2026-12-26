package dev.skm4.flags.client;

import dev.skm4.flags.SKM4Flags;
import dev.skm4.flags.Spec;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** A look as a short line of text, to send it to somebody, and the looks that a player has saved: files with such a line on their own PC. */
final class Codes {
    private Codes() {}
    private static final String HEAD = "SKM4F1:";

    static String write(Spec s) {
        ByteBuf b = Unpooled.buffer();
        Spec.STREAM.encode(b, s);
        byte[] raw = new byte[b.readableBytes()];
        b.readBytes(raw);
        b.release();
        Deflater d = new Deflater(9, true);
        d.setInput(raw);
        d.finish();
        byte[] o = new byte[raw.length + 64];
        int n = d.deflate(o);
        d.end();
        return HEAD + Base64.getUrlEncoder().withoutPadding().encodeToString(java.util.Arrays.copyOf(o, n));
    }

    /** null if this is no such code. */
    static Spec read(String t) {
        int at = t == null ? -1 : t.indexOf(HEAD);
        if (at < 0) return null;
        t = t.substring(at + HEAD.length()).split("[^A-Za-z0-9_-]", 2)[0];
        if (t.length() > 8192) return null;
        try {
            Inflater f = new Inflater(true);
            f.setInput(Base64.getUrlDecoder().decode(t));
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[1024];
            for (int n; (n = f.inflate(b)) > 0 && o.size() < 32768; ) o.write(b, 0, n);
            f.end();
            return Spec.STREAM.decode(Unpooled.wrappedBuffer(o.toByteArray())).clean();
        } catch (Exception e) { return null; }
    }

    record Saved(String name, Spec look, Path file) {}
    private static Path folder() { return Minecraft.getInstance().gameDirectory.toPath().resolve("skm4flags"); }

    static List<Saved> saved() {
        List<Saved> l = new ArrayList<>();
        if (!Files.isDirectory(folder())) return l;
        try (var s = Files.list(folder())) {
            for (Path p : s.filter(p -> p.toString().endsWith(".txt")).sorted().limit(200).toList()) {
                Spec x = Files.size(p) > 20000 ? null : read(Files.readString(p));
                String n = p.getFileName().toString();
                if (x != null) l.add(new Saved(n.substring(0, n.length() - 4), x, p));
            }
        } catch (Exception e) { SKM4Flags.LOG.warn("Saved designs could not be read", e); }
        return l;
    }
    static void save(String name, Spec s) {
        name = name.replaceAll("[^\\p{L}\\p{N} _-]", "").strip();
        if (name.length() > 40) name = name.substring(0, 40).strip();
        if (name.isEmpty()) name = "Design";
        try {
            Files.createDirectories(folder());
            Path p = folder().resolve(name + ".txt");
            for (int i = 2; Files.exists(p); i++) p = folder().resolve(name + " " + i + ".txt");
            Files.writeString(p, write(s));
        } catch (Exception e) { SKM4Flags.LOG.warn("The design could not be saved", e); }
    }
    static void delete(Saved s) { try { Files.deleteIfExists(s.file); } catch (Exception e) { SKM4Flags.LOG.warn("The design could not be deleted", e); } }
}
