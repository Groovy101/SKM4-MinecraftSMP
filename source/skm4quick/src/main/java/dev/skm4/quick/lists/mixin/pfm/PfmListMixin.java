package dev.skm4.quick.lists.mixin.pfm;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import dev.skm4.quick.lists.Once;
import net.minecraft.resources.ResourceLocation;

/** Paladin's Furniture asks 32 long lists, one by one, whether they contain a model, for every model in the game. A set beside each list answers at once. */
@Mixin(remap = false, targets = {
        "com.unlikepaladin.pfm.blocks.models.basicCoffeeTable.UnbakedCoffeeBasicTableModel$1",
        "com.unlikepaladin.pfm.blocks.models.basicDesk.UnbakedBasicDeskModel$1",
        "com.unlikepaladin.pfm.blocks.models.basicDeskCabinet.UnbakedBasicDeskCabinetModel$1",
        "com.unlikepaladin.pfm.blocks.models.basicLamp.UnbakedBasicLampModel$1",
        "com.unlikepaladin.pfm.blocks.models.basicTable.UnbakedBasicTableModel$1",
        "com.unlikepaladin.pfm.blocks.models.bed.UnbakedBedModel$1",
        "com.unlikepaladin.pfm.blocks.models.chair.UnbakedChairModel$1",
        "com.unlikepaladin.pfm.blocks.models.chairClassic.UnbakedChairClassicModel$1",
        "com.unlikepaladin.pfm.blocks.models.chairDinner.UnbakedChairDinnerModel$1",
        "com.unlikepaladin.pfm.blocks.models.chairModern.UnbakedChairModernModel$1",
        "com.unlikepaladin.pfm.blocks.models.classicCoffeeTable.UnbakedClassicCoffeeTableModel$1",
        "com.unlikepaladin.pfm.blocks.models.classicDesk.UnbakedClassicDeskModel$1",
        "com.unlikepaladin.pfm.blocks.models.classicNightstand.UnbakedClassicNightstandModel$1",
        "com.unlikepaladin.pfm.blocks.models.classicStool.UnbakedClassicStoolModel$1",
        "com.unlikepaladin.pfm.blocks.models.classicTable.UnbakedClassicTableModel$1",
        "com.unlikepaladin.pfm.blocks.models.dinnerTable.UnbakedDinnerTableModel$1",
        "com.unlikepaladin.pfm.blocks.models.herringbone.UnbakedHerringboneModel$1",
        "com.unlikepaladin.pfm.blocks.models.kitchenCabinet.UnbakedKitchenCabinetModel$1",
        "com.unlikepaladin.pfm.blocks.models.kitchenCounter.UnbakedKitchenCounterModel$1",
        "com.unlikepaladin.pfm.blocks.models.kitchenCounterOven.UnbakedKitchenCounterOvenModel$1",
        "com.unlikepaladin.pfm.blocks.models.kitchenDrawer.UnbakedKitchenDrawerModel$1",
        "com.unlikepaladin.pfm.blocks.models.kitchenSink.UnbakedKitchenSinkModel$1",
        "com.unlikepaladin.pfm.blocks.models.kitchenWallCounter.UnbakedKitchenWallCounterModel$1",
        "com.unlikepaladin.pfm.blocks.models.kitchenWallDrawer.UnbakedKitchenWallDrawerModel$1",
        "com.unlikepaladin.pfm.blocks.models.kitchenWallDrawerSmall.UnbakedKitchenWallDrawerSmallModel$1",
        "com.unlikepaladin.pfm.blocks.models.ladder.UnbakedLadderModel$1",
        "com.unlikepaladin.pfm.blocks.models.logStool.UnbakedLogStoolModel$1",
        "com.unlikepaladin.pfm.blocks.models.logTable.UnbakedLogTableModel$1",
        "com.unlikepaladin.pfm.blocks.models.modernCoffeeTable.UnbakedModernCoffeeTableModel$1",
        "com.unlikepaladin.pfm.blocks.models.modernDinnerTable.UnbakedModernDinnerTableModel$1",
        "com.unlikepaladin.pfm.blocks.models.modernStool.UnbakedModernStoolModel$1",
        "com.unlikepaladin.pfm.blocks.models.simpleStool.UnbakedSimpleStoolModel$1",
})
abstract class PfmListMixin extends ArrayList<ResourceLocation> {
    /** The size of the list when the set was made, and the set. One object, so that two threads never see a new size with an old set. */
    @Unique private volatile Map.Entry<Integer, Set<ResourceLocation>> skm4quick$set;

    @Override
    public boolean contains(Object id) {
        Map.Entry<Integer, Set<ResourceLocation>> set = skm4quick$set;
        if (set == null || set.getKey() != size()) {  // first question, or something was added since
            skm4quick$set = set = Map.entry(size(), new HashSet<>(this));
            Once.log("PFM model lists are looked up by hash");
        }
        return set.getValue().contains(id);
    }
}
