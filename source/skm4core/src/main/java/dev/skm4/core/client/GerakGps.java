package dev.skm4.core.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.skm4.core.SKM4Core;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * The Gerak GPS map: a small top-down picture of the overworld chunks this player has actually loaded, one pixel per
 * 4x4 blocks, kept per server in config/skm4core/gerak_gps/. The ride window shows it so a spot can be picked by clicking;
 * places the player never saw stay blank, which matches the server's rule that Gerak only goes where they have been.
 */
public final class GerakGps {
    private GerakGps() {}

    /** Blocks per map pixel, and map pixels per tile side. */
    public static final int SCALE = 4, TILE = 128;

    static final class Tile {
        final NativeImage image;
        DynamicTexture texture;
        ResourceLocation id;
        boolean dirty, unsaved;

        Tile(NativeImage image) { this.image = image; }
    }

    private static final Long2ObjectOpenHashMap<Tile> TILES = new Long2ObjectOpenHashMap<>();
    /** Chunk -> game time it was last drawn, so each loaded chunk is redrawn at most once a minute. */
    private static final Long2LongOpenHashMap DRAWN = new Long2LongOpenHashMap();
    private static Path folder;
    private static int texIds;
    private static long lastSave;

    static void register() {
        NeoForge.EVENT_BUS.addListener(GerakGps::onTick);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> open());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> close());
    }

    static long key(int tx, int tz) {
        return ((long) tx << 32) | (tz & 0xFFFFFFFFL);
    }

    private static void open() {
        close();
        Minecraft mc = Minecraft.getInstance();
        ServerData server = mc.getCurrentServer();
        String name = server != null ? server.ip : mc.getSingleplayerServer() != null
                ? "local_" + mc.getSingleplayerServer().getWorldData().getLevelName() : "unknown";
        folder = FMLPaths.CONFIGDIR.get().resolve(SKM4Core.MODID).resolve("gerak_gps").resolve(name.replaceAll("[^A-Za-z0-9._-]", "_"));
        try (Stream<Path> files = Files.exists(folder) ? Files.list(folder) : Stream.empty()) {
            files.forEach(f -> {
                String n = f.getFileName().toString();
                if (!n.startsWith("t.") || !n.endsWith(".png")) return;
                String[] p = n.substring(2, n.length() - 4).split("\\.");
                try (InputStream in = Files.newInputStream(f)) {
                    NativeImage img = NativeImage.read(in);
                    if (img.getWidth() == TILE && img.getHeight() == TILE) TILES.put(key(Integer.parseInt(p[0]), Integer.parseInt(p[1])), new Tile(img));
                    else img.close();
                } catch (Exception ex) {
                    SKM4Core.LOG.warn("[SKM4] Gerak GPS: skipped {}: {}", n, ex.toString());
                }
            });
        } catch (Exception ex) {
            SKM4Core.LOG.warn("[SKM4] Gerak GPS: could not read {}: {}", folder, ex.toString());
        }
    }

    private static void close() {
        save();
        for (Tile t : TILES.values()) {
            if (t.texture != null) {
                Minecraft.getInstance().getTextureManager().release(t.id);
            } else {
                t.image.close();
            }
        }
        TILES.clear();
        DRAWN.clear();
    }

    private static void save() {
        if (folder == null) return;
        try {
            Files.createDirectories(folder);
            for (Long2ObjectOpenHashMap.Entry<Tile> e : TILES.long2ObjectEntrySet()) {
                Tile t = e.getValue();
                if (!t.unsaved) continue;
                int tx = (int) (e.getLongKey() >> 32), tz = (int) e.getLongKey();
                // Written off the game thread, from a copy, so saving never makes a frame hitch.
                NativeImage copy = new NativeImage(TILE, TILE, true);
                copy.copyFrom(t.image);
                Path file = folder.resolve("t." + tx + "." + tz + ".png");
                net.minecraft.Util.ioPool().execute(() -> {
                    try {
                        copy.writeToFile(file);
                    } catch (Exception ex) {
                        SKM4Core.LOG.warn("[SKM4] Gerak GPS: could not save {}: {}", file.getFileName(), ex.toString());
                    } finally {
                        copy.close();
                    }
                });
                t.unsaved = false;
            }
        } catch (Exception ex) {
            SKM4Core.LOG.warn("[SKM4] Gerak GPS: could not save: {}", ex.toString());
        }
    }

    private static Tile tile(int tx, int tz, boolean create) {
        long k = key(tx, tz);
        Tile t = TILES.get(k);
        if (t == null && create) {
            NativeImage img = new NativeImage(TILE, TILE, true);
            img.fillRect(0, 0, TILE, TILE, 0);
            t = new Tile(img);
            TILES.put(k, t);
        }
        return t;
    }

    /** The map pixel colour (ABGR) for a block position, 0 if never seen. */
    public static int pixel(int blockX, int blockZ) {
        int px = Math.floorDiv(blockX, SCALE), pz = Math.floorDiv(blockZ, SCALE);
        Tile t = tile(Math.floorDiv(px, TILE), Math.floorDiv(pz, TILE), false);
        return t == null ? 0 : t.image.getPixelRGBA(Math.floorMod(px, TILE), Math.floorMod(pz, TILE));
    }

    /** The texture for a tile, made or refreshed when needed; null if that tile was never seen. */
    static ResourceLocation texture(int tx, int tz) {
        Tile t = tile(tx, tz, false);
        if (t == null) return null;
        if (t.texture == null) {
            t.texture = new DynamicTexture(t.image);
            t.id = SKM4Core.id("gerak_gps/" + (texIds++));
            Minecraft.getInstance().getTextureManager().register(t.id, t.texture);
            t.dirty = false;
        } else if (t.dirty) {
            t.texture.upload();
            t.dirty = false;
        }
        return t.id;
    }

    // ---- drawing what the player sees ---------------------------------------------------------------

    private static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || folder == null || level.dimension() != Level.OVERWORLD) return;
        long now = level.getGameTime();
        if (now - lastSave > 1200) {
            lastSave = now;
            save();
        }
        if (now % 5 != 0) return;
        ChunkPos at = mc.player.chunkPosition();
        int r = Math.min(mc.options.getEffectiveRenderDistance(), 12);
        int budget = 6;
        // Nearest first, a few chunks a pass.
        for (int ring = 0; ring <= r && budget > 0; ring++) {
            for (int dx = -ring; dx <= ring && budget > 0; dx++) {
                for (int dz = -ring; dz <= ring && budget > 0; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int cx = at.x + dx, cz = at.z + dz;
                    long ck = ChunkPos.asLong(cx, cz);
                    if (now - DRAWN.getOrDefault(ck, -100000L) < 1200) continue;
                    LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, false);
                    if (chunk == null || chunk.isEmpty()) continue;
                    draw(level, chunk);
                    DRAWN.put(ck, now);
                    budget--;
                }
            }
        }
    }

    private static void draw(ClientLevel level, LevelChunk chunk) {
        ChunkPos cp = chunk.getPos();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int per = 16 / SCALE;
        int[] northHeight = new int[per];
        for (int px = 0; px < per; px++) northHeight[px] = height(chunk, px * SCALE + 1, 0);
        for (int pz = 0; pz < per; pz++) {
            for (int px = 0; px < per; px++) {
                int lx = px * SCALE + 1, lz = pz * SCALE + 1;
                int y = height(chunk, lx, lz);
                pos.set(cp.getMinBlockX() + lx, y, cp.getMinBlockZ() + lz);
                BlockState st = chunk.getBlockState(pos);
                MapColor colour = st.getMapColor(level, pos);
                for (int down = 0; colour == MapColor.NONE && down < 4 && y > level.getMinBuildHeight(); down++) {
                    pos.setY(--y);
                    st = chunk.getBlockState(pos);
                    colour = st.getMapColor(level, pos);
                }
                if (colour == MapColor.NONE) continue;
                MapColor.Brightness light = colour == MapColor.WATER ? MapColor.Brightness.NORMAL
                        : y > northHeight[px] ? MapColor.Brightness.HIGH : y < northHeight[px] ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL;
                northHeight[px] = y;
                int bx = cp.getMinBlockX() + px * SCALE, bz = cp.getMinBlockZ() + pz * SCALE;
                int mx = Math.floorDiv(bx, SCALE), mz = Math.floorDiv(bz, SCALE);
                Tile t = tile(Math.floorDiv(mx, TILE), Math.floorDiv(mz, TILE), true);
                int ix = Math.floorMod(mx, TILE), iz = Math.floorMod(mz, TILE), rgba = colour.calculateRGBColor(light);
                // Chunks are looked at again every minute: only a real change needs a texture upload and a save.
                if (t.image.getPixelRGBA(ix, iz) == rgba) continue;
                t.image.setPixelRGBA(ix, iz, rgba);
                t.dirty = true;
                t.unsaved = true;
            }
        }
    }

    private static int height(LevelChunk chunk, int lx, int lz) {
        return chunk.getHeight(Heightmap.Types.WORLD_SURFACE, lx, lz);
    }
}
