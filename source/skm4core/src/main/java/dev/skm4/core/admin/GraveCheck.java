package dev.skm4.core.admin;

import de.maxhenkel.gravestone.corelib.death.Death;
import de.maxhenkel.gravestone.corelib.death.DeathManager;
import de.maxhenkel.gravestone.tileentity.GraveStoneTileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.fml.ModList;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Deaths and graves of the Gravestone mod. Only touch this class when {@link #present()} says the mod is there.
 *
 * <p>Gravestone puts the grave in the column of the death spot, at the first free block going up, and keeps the whole
 * death (items included) in the grave's block entity. So a grave "still holds the items" when a grave block entity with the
 * same death id stands in that column. Restoring a state from before such a death duplicates every item in the grave.
 */
public final class GraveCheck {
    private GraveCheck() {}

    public static boolean present() {
        return ModList.get().isLoaded("gravestone");
    }

    /** known: false when the grave's chunk was not loaded and not looked at (grave then null). */
    public record DeathInfo(UUID id, long time, String dimension, BlockPos deathPos, int stacks, int xp, @Nullable BlockPos grave, boolean known) {}

    public static final int MAX_ITEMS = 160;

    /** For checks before a restore: loads the grave chunks. */
    public static List<DeathInfo> deaths(MinecraftServer server, UUID player, long since) {
        return deaths(server, player, since, true);
    }

    /** load = false: only looks into chunks that are already loaded (for lists, no lag). */
    public static List<DeathInfo> deaths(MinecraftServer server, UUID player, long since, boolean load) {
        List<DeathInfo> out = new ArrayList<>();
        for (Death d : DeathManager.getDeaths(server.overworld(), player)) {
            if (d.getTimestamp() < since) continue;
            out.add(info(server, d, load));
        }
        out.sort(Comparator.comparingLong(DeathInfo::time).reversed());
        return out;
    }

    /** Items of one death, in this order: 36 main slots, 4 armour (boots first), offhand, then extra slots of other mods. */
    @Nullable
    public static List<ItemStack> items(MinecraftServer server, UUID deathId) {
        Death d = DeathManager.getDeath(server.overworld(), deathId);
        if (d == null) return null;
        List<ItemStack> out = new ArrayList<>(d.getMainInventory());
        out.addAll(d.getArmorInventory());
        out.addAll(d.getOffHandInventory());
        d.getAdditionalItems().stream().filter(s -> !s.isEmpty()).forEach(out::add);
        return out.size() > MAX_ITEMS ? new ArrayList<>(out.subList(0, MAX_ITEMS)) : out;
    }

    @Nullable
    public static DeathInfo death(MinecraftServer server, UUID deathId) {
        Death d = DeathManager.getDeath(server.overworld(), deathId);
        if (d == null) return null;
        return info(server, d, true);
    }

    private static DeathInfo info(MinecraftServer server, Death d, boolean load) {
        BlockPos[] grave = {null};
        boolean known = grave(server, d, load, grave);
        return new DeathInfo(d.getId(), d.getTimestamp(), d.getDimension(), d.getBlockPos(), (int) d.getAllItems().stream().filter(s -> !s.isEmpty()).count(),
                d.getExperience(), grave[0], known);
    }

    /**
     * The newest death of this player at or after {@code stateTime} (2 s of slack: the backup of a death is written just before
     * the items drop) whose grave is still in the world, or null. Used to stop restores that would duplicate items.
     */
    @Nullable
    public static DeathInfo liveGraveAfter(MinecraftServer server, UUID player, long stateTime) {
        for (DeathInfo d : deaths(server, player, stateTime - 2000)) if (d.grave() != null && d.stacks() > 0) return d;
        return null;
    }

    public static net.minecraft.network.chat.Component stopMessage(DeathInfo d) {
        BlockPos g = d.grave();
        return net.minecraft.network.chat.Component.literal("Not restored: the grave of that death still holds " + d.stacks() + " stacks at "
                + g.getX() + " " + g.getY() + " " + g.getZ() + " (" + d.dimension() + "). Restoring now would give the items twice. Break or empty the grave first, "
                + "or use Deaths in /admin to restore anyway.").withStyle(net.minecraft.ChatFormatting.RED);
    }

    /**
     * Finds the grave of this death (Gravestone keeps the world border's x/z, then goes up). Puts it in out[0], or leaves null if
     * it is gone. Returns false when load is false and the chunk is not loaded, so nobody knows.
     */
    private static boolean grave(MinecraftServer server, Death d, boolean load, BlockPos[] out) {
        ResourceLocation dim = ResourceLocation.tryParse(d.getDimension());
        ServerLevel level = dim == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, dim));
        if (level == null) return true;
        BlockPos at = level.getWorldBorder().clampToBounds(d.getBlockPos());
        LevelChunk chunk = load ? level.getChunk(at.getX() >> 4, at.getZ() >> 4) : level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4);
        if (chunk == null) return false;
        for (BlockEntity be : chunk.getBlockEntities().values()) {
            if (be instanceof GraveStoneTileEntity grave && grave.getDeath() != null && d.getId().equals(grave.getDeath().getId())) {
                out[0] = be.getBlockPos();
                return true;
            }
        }
        return true;
    }
}
