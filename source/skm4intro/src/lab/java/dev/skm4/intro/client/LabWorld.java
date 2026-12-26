package dev.skm4.intro.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;

/** A flat meadow without an end, made without its constructor. The top of the ground is at GROUND. */
final class LabWorld extends ClientLevel {
    static final int GROUND = 64;
    static List<Entity> here = new ArrayList<>();
    static long time = 1000;

    private LabWorld() { super(null, null, null, null, 0, 0, null, null, false, 0); }

    static final class Chunks extends ClientChunkCache {
        static LevelChunk some;
        private Chunks() { super(null, 0); }
        @Override public LevelChunk getChunk(int x, int z, ChunkStatus s, boolean load) { return some; }
    }

    static Chunks chunks;
    @Override public ClientChunkCache getChunkSource() { return chunks; }
    @Override public BlockState getBlockState(BlockPos p) { return p.getY() >= GROUND ? Blocks.AIR.defaultBlockState() : p.getY() == GROUND - 1 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState(); }
    @Override public FluidState getFluidState(BlockPos p) { return getBlockState(p).getFluidState(); }
    @Override public int getHeight(Heightmap.Types t, int x, int z) { return GROUND; }
    @Override public int getBrightness(LightLayer l, BlockPos p) { return l == LightLayer.SKY ? 15 : 0; }
    @Override public int getRawBrightness(BlockPos p, int less) { return 15; }
    @Override public Holder<Biome> getBiome(BlockPos p) { return Holder.direct(null); }
    @Override public void addEntity(Entity e) { here.add(e); }
    @Override public void removeEntity(int id, Entity.RemovalReason why) { here.removeIf(e -> e.getId() == id); }
    @Override public BlockPos getSharedSpawnPos() { return new BlockPos(0, GROUND, 0); }
    @Override public float getSharedSpawnAngle() { return 0; }
    @Override public int getMinBuildHeight() { return -64; }
    @Override public int getHeight() { return 384; }
    @Override public net.minecraft.world.flag.FeatureFlagSet enabledFeatures() { return net.minecraft.world.flag.FeatureFlags.VANILLA_SET; }
    @Override public net.minecraft.util.profiling.ProfilerFiller getProfiler() { return net.minecraft.util.profiling.InactiveProfiler.INSTANCE; }
    @Override public java.util.function.Supplier<net.minecraft.util.profiling.ProfilerFiller> getProfilerSupplier() { return () -> net.minecraft.util.profiling.InactiveProfiler.INSTANCE; }
    @Override public float getTimeOfDay(float partial) { return Air0.day(time); }

    private static final class Air0 { static float day(long t) { double d = net.minecraft.util.Mth.frac(t / 24000.0 - 0.25), e = 0.5 - Math.cos(d * Math.PI) / 2; return (float) (d * 2 + e) / 3; } }
}
