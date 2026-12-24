package dev.skm4.fair.client;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import cpw.mods.modlauncher.Launcher;
import cpw.mods.modlauncher.api.IEnvironment;
import cpw.mods.modlauncher.api.IModuleLayerManager;
import cpw.mods.modlauncher.api.ITransformerActivity;
import cpw.mods.niofs.union.UnionFileSystem;
import dev.skm4.fair.Findings;
import dev.skm4.fair.Hashes;
import dev.skm4.fair.PackHistory;
import dev.skm4.fair.SKM4Fair;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.management.ManagementFactory;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.ConcurrentModificationException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.jarjar.nio.pathfs.PathFileSystem;
import net.neoforged.neoforgespi.language.IModFileInfo;
import net.neoforged.neoforgespi.language.IModInfo;

/**
 * Finds every jar the game really loaded. The normal mod list is not enough: libraries, coremods and mods that start early
 * (Sodium and Connector here) are missing from it. Runs on the checker's own thread.
 */
final class Inventory {
    /** The classes that decide which faces of a block are drawn. */
    private static final List<String> DRAWING = List.of(
        "net.minecraft.world.level.block.Block",
        "net.minecraft.world.level.block.state.BlockBehaviour$BlockStateBase",
        "net.minecraft.client.renderer.block.ModelBlockRenderer",
        "net.minecraft.client.renderer.block.BlockRenderDispatcher",
        "net.minecraft.client.renderer.chunk.RenderChunkRegion",
        "net.minecraft.client.renderer.chunk.SectionCompiler",
        "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockOcclusionCache",
        "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer",
        "net.caffeinemc.mods.sodium.client.render.frapi.render.AbstractBlockRenderContext",
        "net.caffeinemc.mods.sodium.client.world.LevelSlice");
    private static final List<String> CAVES = List.of("net.minecraft.client.renderer.chunk.VisGraph");
    private static final Set<String> MEDDLING = Set.of("cpw.mods.modlauncher.serviceapi.ILaunchPluginService",
        "cpw.mods.modlauncher.api.ITransformationService", "cpw.mods.modlauncher.serviceapi.ITransformerDiscoveryService");
    /** NeoForge's own parts that do so. */
    private static final List<String> LOADER = List.of("/net/neoforged/", "/cpw/mods/", "/net/fabricmc/sponge-mixin/", "/org/spongepowered/");
    private static final String CONNECTOR_CACHE = ".cache/connector/";
    private static final String CONNECTOR_SUFFIX = "_mapped_moj_1.21.1.jar";
    private static final long START = ManagementFactory.getRuntimeMXBean().getStartTime();

    private record Known(long size, long time, List<String> hashes) {
    }

    /** In memory only: a list on disk could be edited. */
    private static final Map<Path, Known> DONE = new ConcurrentHashMap<>();

    private static final Map<Path, Boolean> SCANNED = new ConcurrentHashMap<>();

    private Inventory() {
    }

    static List<Findings.Item> mods() {
        Path game = SKM4Fair.gameDir();
        Path mods = game.resolve("mods");
        Set<Path> meddlers = new HashSet<>();
        Set<Path> loaded = loaded(meddlers);
        Map<Path, Set<String>> ids = ids();
        Set<String> drawing = mixinsIn(DRAWING);
        Set<String> caves = mixinsIn(CAVES);
        Map<Path, Findings.Item> out = new LinkedHashMap<>();
        for (Path p : loaded) {
            Path file = p;
            String rel = relative(game, p);
            boolean bad = false;
            if (rel.startsWith(CONNECTOR_CACHE) && rel.endsWith(CONNECTOR_SUFFIX)) {
                // Connector's translated copy of a Fabric mod. What counts is the jar it was made from, and that nobody swapped the copy.
                Path from = original(mods, p);
                if (from != null) {
                    file = from;
                } else {
                    bad = true;
                }
            } else if (!rel.isEmpty() && rel.startsWith(".cache/connector/")) {
                continue; // Connector's own glue jars, made anew by Connector.
            }
            if (!file.startsWith(mods) && !bad && isLauncherFile(p, ids.getOrDefault(p, Set.of()), meddlers.contains(p))) {
                continue;
            }
            Findings.Item i = out.get(file);
            if (i == null) {
                i = item("mod", file);
                i.outside = !file.startsWith(mods);
                i.changed = changed(file);
                out.put(file, i);
            }
            // Connector takes some jars apart. Whatever a part does, the file did.
            Set<String> own = new LinkedHashSet<>(i.info.isEmpty() ? List.of() : List.of(i.info.split(", ")));
            own.addAll(new TreeSet<>(ids.getOrDefault(p, Set.of())));
            own.addAll(new TreeSet<>(ids.getOrDefault(file, Set.of())));
            i.info = String.join(", ", own.stream().limit(12).toList());
            i.drawsBlocks |= own.stream().anyMatch(drawing::contains);
            i.showsCaves |= own.stream().anyMatch(caves::contains);
            if (!i.hashes.isEmpty() && !PackHistory.has(i.hashes)) {
                i.findsOres |= SCANNED.computeIfAbsent(p, OreScan::findsOres);
            }
        }
        return new ArrayList<>(out.values());
    }

    /** Minecraft, NeoForge and the libraries the launcher adds, which differ from computer to computer. Not one of them: a mod, or a jar that can rewrite the game. */
    private static boolean isLauncherFile(Path p, Set<String> ids, boolean meddles) {
        if (!ids.isEmpty()) {
            return Set.of("minecraft", "neoforge").containsAll(ids);
        }
        String s = p.toString().replace('\\', '/');
        return !meddles || LOADER.stream().anyMatch(s::contains);
    }

    /** @param meddlers gets the jars that offer to change classes while they load */
    private static Set<Path> loaded(Set<Path> meddlers) {
        Set<Path> out = new LinkedHashSet<>();
        IModuleLayerManager layers = Launcher.INSTANCE.findLayerManager().orElseThrow();
        for (IModuleLayerManager.Layer l : IModuleLayerManager.Layer.values()) {
            layers.getLayer(l).ifPresent(layer -> layer.configuration().modules().forEach(m -> {
                URI at = m.reference().location().orElse(null);
                if (at == null || "jrt".equals(at.getScheme())) {
                    return;
                }
                try {
                    Path real = unwrap(Path.of(at));
                    if (real != null && Files.isRegularFile(real)) {
                        out.add(real);
                        if (m.reference().descriptor().provides().stream().anyMatch(s -> MEDDLING.contains(s.service()))) {
                            meddlers.add(real);
                        }
                    }
                } catch (RuntimeException e) {
                    // A module without a file, such as the ones Connector makes up.
                }
            }));
        }
        return out;
    }

    /** Mod ids by the jar on disk they came in. */
    private static Map<Path, Set<String>> ids() {
        Map<Path, Set<String>> out = new HashMap<>();
        for (IModFileInfo info : LoadingModList.get().getModFiles()) {
            Path real = unwrap(info.getFile().getFilePath());
            if (real != null) {
                Set<String> set = out.computeIfAbsent(real, k -> new LinkedHashSet<>());
                info.getMods().stream().map(IModInfo::getModId).forEach(set::add);
            }
        }
        return out;
    }

    /** From a jar inside a jar down to the file on disk. */
    private static Path unwrap(Path p) {
        for (int i = 0; i < 16 && p != null; i++) {
            FileSystem fs = p.getFileSystem();
            if (fs == FileSystems.getDefault()) {
                return p.toAbsolutePath().normalize();
            }
            p = fs instanceof UnionFileSystem u ? u.getPrimaryPath() : fs instanceof PathFileSystem j ? j.getTarget() : null;
        }
        return null;
    }

    /** Ids of the mods with mixins in these classes. Read from the loader's own log, because looking at the classes themselves can crash. */
    private static Set<String> mixinsIn(List<String> classes) {
        Set<String> out = new HashSet<>();
        Launcher.INSTANCE.environment().getProperty(IEnvironment.Keys.AUDITTRAIL.get()).ifPresent(trail -> {
            for (String cls : classes) {
                for (int i = 0; i < 3; i++) {
                    try {
                        for (ITransformerActivity a : List.copyOf(trail.getActivityFor(cls))) {
                            String s = a.getActivityString();
                            int at = s.lastIndexOf(" from mod ");
                            if (at > 0) {
                                out.add(s.substring(at + 10).trim());
                            }
                        }
                        break;
                    } catch (ConcurrentModificationException retry) {
                        // Classes are still being loaded.
                    }
                }
            }
        });
        return out;
    }

    /** Jars that were given to Java itself. Only their file names: the rest of the command line can hold private things. */
    static List<Findings.Item> agents() {
        List<Findings.Item> out = new ArrayList<>();
        for (String arg : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
            if (arg.startsWith("-javaagent:")) {
                String path = arg.substring("-javaagent:".length());
                int jar = path.toLowerCase(Locale.ROOT).indexOf(".jar");
                out.add(item("agent", Path.of(jar < 0 ? path.split("=", 2)[0] : path.substring(0, jar + 4))));
            }
        }
        return out;
    }

    /** Options that put other code into the game. Only their names, for the same reason. */
    static List<String> javaOptions() {
        List<String> out = new ArrayList<>();
        for (String arg : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
            for (String known : List.of("-agentpath", "-agentlib", "--patch-module", "-Xbootclasspath", "-Dconnector.additionalModLocations",
                "-Dfml.ignorePatchDiscrepancies")) {
                if (arg.startsWith(known)) {
                    out.add("java=" + known);
                }
            }
        }
        return out;
    }

    /** Settings of Distant Horizons, which the pack ships, that show ores or caves through the ground. */
    static List<String> settings() {
        List<String> out = new ArrayList<>();
        Path file = SKM4Fair.gameDir().resolve("config").resolve("DistantHorizons.toml");
        if (!Files.exists(file)) {
            return out;
        }
        try {
            UnmodifiableConfig c = new TomlParser().parse(Files.readString(file));
            Map<String, String> flat = new LinkedHashMap<>();
            flatten(c, flat);
            for (var e : flat.entrySet()) {
                if (e.getKey().equals("ignoredRenderBlockCsv") || e.getKey().equals("worldCompression")) {
                    out.add(e.getKey() + "=" + (e.getValue().length() > 400 ? e.getValue().substring(0, 400) : e.getValue()));
                }
            }
        } catch (IOException | RuntimeException e) {
            SKM4Fair.LOG.debug("[SKM4 fair play] Could not read the Distant Horizons settings", e);
        }
        return out;
    }

    private static void flatten(UnmodifiableConfig c, Map<String, String> out) {
        for (var e : c.entrySet()) {
            if (e.getValue() instanceof UnmodifiableConfig sub) {
                flatten(sub, out);
            } else if (e.getValue() != null) {
                out.put(e.getKey(), e.getValue().toString());
            }
        }
    }

    static Findings.Item item(String kind, Path file) {
        Findings.Item i = new Findings.Item();
        i.kind = kind;
        i.name = file.getFileName() == null ? "?" : file.getFileName().toString();
        try {
            i.hashes = new ArrayList<>(hash(file));
        } catch (IOException | RuntimeException e) {
            SKM4Fair.LOG.debug("[SKM4 fair play] Could not read {}", i.name, e);
        }
        return i;
    }

    private static List<String> hash(Path file) throws IOException {
        if (Files.isDirectory(file)) {
            return Hashes.ofFolder(file);
        }
        long size = Files.size(file);
        long time = Files.getLastModifiedTime(file).toMillis();
        Known k = DONE.get(file);
        if (k == null || k.size != size || k.time != time) {
            k = new Known(size, time, Hashes.of(file));
            DONE.put(file, k);
        }
        return k.hashes;
    }

    private static boolean changed(Path file) {
        try {
            return Files.getLastModifiedTime(file).toMillis() > START + 5_000;
        } catch (IOException e) {
            return false;
        }
    }

    /** The Fabric jar in the mods folder that Connector translated into this one, or null when classes were added to the copy. */
    private static Path original(Path mods, Path copy) {
        String name = copy.getFileName().toString();
        name = name.substring(0, name.length() - CONNECTOR_SUFFIX.length());
        Path whole = mods.resolve(name + ".jar");
        // A jar that was inside another one is called outer$inner, and one inside that outer$inner$deep.
        String[] parts = name.split("\\$");
        Path from = Files.exists(whole) ? whole : mods.resolve(parts[0] + ".jar");
        try (ZipFile z = new ZipFile(copy.toFile()); ZipFile o = new ZipFile(from.toFile())) {
            Set<String> has = classes(z.stream());
            // Connector itself adds these.
            has.removeIf(c -> c.substring(c.lastIndexOf('/') + 1).startsWith("adapter_generated_"));
            Set<String> had = from.equals(whole) ? classes(o.stream()) : inside(Files.newInputStream(from), parts, 1);
            return had.containsAll(has) ? from : null;
        } catch (IOException e) {
            return null;
        }
    }

    /** The files of a jar that is packed into others. */
    private static Set<String> inside(InputStream jar, String[] parts, int at) throws IOException {
        Set<String> out = new HashSet<>();
        try (ZipInputStream in = new ZipInputStream(jar)) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                if (at == parts.length) {
                    out.add(e.getName());
                } else if (e.getName().endsWith("/" + parts[at] + ".jar")) {
                    return inside(new ByteArrayInputStream(in.readAllBytes()), parts, at + 1);
                }
            }
        }
        return out;
    }

    private static Set<String> classes(Stream<? extends ZipEntry> all) {
        return all.map(ZipEntry::getName).filter(n -> n.endsWith(".class")).collect(java.util.stream.Collectors.toCollection(HashSet::new));
    }

    private static String relative(Path game, Path p) {
        return p.startsWith(game) ? game.relativize(p).toString().replace('\\', '/') : "";
    }
}
