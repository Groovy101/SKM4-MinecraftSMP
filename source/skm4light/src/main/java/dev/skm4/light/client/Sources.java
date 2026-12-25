package dev.skm4.light.client;

import it.unimi.dsi.fastutil.objects.Reference2FloatOpenHashMap;
import java.util.Map;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BaseTorchBlock;
import net.minecraft.world.level.block.CampfireBlock;

/** What glows, and how bright (0 to {@link Glow#BRIGHTEST}). */
final class Sources {
    /** Things that glow in the hand but are not a glowing block, or are a darker one than they look. */
    private static final Map<Item, Integer> EXTRA = Map.of(
            Items.LAVA_BUCKET, 14, Items.BLAZE_ROD, 10, Items.BLAZE_POWDER, 10, Items.GLOW_BERRIES, 10,
            Items.MAGMA_CREAM, 5, Items.MAGMA_BLOCK, 5, Items.LIGHT, 0);
    /** Weaker than this is not worth a light: brewing stands, mushrooms, dragon eggs. */
    private static final int DIMMEST = 4;
    private static final Reference2FloatOpenHashMap<Item> ITEMS = new Reference2FloatOpenHashMap<>();

    static { ITEMS.defaultReturnValue(-1F); }

    private Sources() {}

    static float of(Entity e, boolean mine) {
        float light = 0;
        if (e.isOnFire()) light = 14;
        else if (e.isCurrentlyGlowing()) light = 10;
        if (e instanceof LivingEntity body) {
            if (e.isSpectator()) return 0;
            boolean wet = e.isUnderWater();
            light = Math.max(light, Math.max(of(body.getMainHandItem(), wet), of(body.getOffhandItem(), wet)));
            if (body instanceof Creeper c) {
                float swell = c.getSwelling(1F);
                if (swell > 0) light = Math.max(light, 4 + 8 * Math.min(1, swell));
            }
            if (light > 0 && !mine && body instanceof Player p && Disguise.on(p)) return 0;
        } else if (e instanceof PrimedTnt) {
            light = Math.max(light, 10);
        } else if (LightConfig.drops()) {
            if (e instanceof ItemEntity drop) light = Math.max(light, of(drop.getItem(), e.isInWater()));
            else if (e instanceof ItemFrame frame) light = Math.max(light, of(frame.getItem(), e.isInWater()));
        }
        return light;
    }

    private static float of(ItemStack stack, boolean wet) {
        if (stack.isEmpty()) return 0;
        Item item = stack.getItem();
        float light = ITEMS.getFloat(item);
        if (light < 0) ITEMS.put(item, light = look(item));
        return wet && light > 0 && burns(item) ? 0 : light;
    }

    private static float look(Item item) {
        Integer extra = EXTRA.get(item);
        int light = extra != null ? extra : item instanceof BlockItem b ? b.getBlock().defaultBlockState().getLightEmission() : 0;
        return light < DIMMEST ? 0 : Math.min(light, Glow.BRIGHTEST);
    }

    /** Goes out under water. */
    private static boolean burns(Item item) {
        return item == Items.BLAZE_ROD || item == Items.BLAZE_POWDER || item == Items.LAVA_BUCKET
                || item instanceof BlockItem b && (b.getBlock() instanceof BaseTorchBlock || b.getBlock() instanceof CampfireBlock);
    }
}
