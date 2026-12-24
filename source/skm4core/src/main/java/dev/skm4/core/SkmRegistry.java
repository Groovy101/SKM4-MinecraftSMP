package dev.skm4.core;

import com.mojang.serialization.MapCodec;
import dev.skm4.core.courier.CourierEntity;
import dev.skm4.core.guard.GuardEntity;
import dev.skm4.core.legendary.Legend;
import dev.skm4.core.legendary.LegendInfo;
import dev.skm4.core.legendary.LegendaryLootModifier;
import dev.skm4.core.legendary.LegendaryWeapon;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.EnumMap;
import java.util.Map;

public final class SkmRegistry {
    private SkmRegistry() {}

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SKM4Core.MODID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, SKM4Core.MODID);
    public static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, SKM4Core.MODID);
    public static final DeferredRegister<net.minecraft.sounds.SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, SKM4Core.MODID);
    /** A scroll-wheel detent click: the give-money panel's amount stepping. */
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> UI_DETENT = SOUNDS.register("ui_detent",
            () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(SKM4Core.id("ui_detent")));
    /** A soft key tap: typing an amount in the give-money panel. */
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> UI_KEY = SOUNDS.register("ui_key",
            () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(SKM4Core.id("ui_key")));

    /** Engine and tyre loops and a brake squeal for the Gerak car and the Hahamove van (client/VehicleSounds). */
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> VEHICLE_ENGINE = SOUNDS.register("vehicle_engine",
            () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(SKM4Core.id("vehicle_engine")));
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> VEHICLE_TIRES = SOUNDS.register("vehicle_tires",
            () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(SKM4Core.id("vehicle_tires")));
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> VEHICLE_BRAKE = SOUNDS.register("vehicle_brake",
            () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(SKM4Core.id("vehicle_brake")));

    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> VAN_HORN = SOUNDS.register("van_horn",
            () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(SKM4Core.id("van_horn")));
    /** The same horn heard from further off: duller, with a little echo (van_horn_mid_*, van_horn_far_*). */
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> VAN_HORN_MID = SOUNDS.register("van_horn_mid",
            () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(SKM4Core.id("van_horn_mid")));
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> VAN_HORN_FAR = SOUNDS.register("van_horn_far",
            () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(SKM4Core.id("van_horn_far")));

    /** The hand crank after the counting machine: a money transfer is done. */
    public static final DeferredHolder<net.minecraft.sounds.SoundEvent, net.minecraft.sounds.SoundEvent> MONEY_DONE = SOUNDS.register("money_done",
            () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(SKM4Core.id("money_done")));
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, SKM4Core.MODID);
    public static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> LOOT_MODIFIERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, SKM4Core.MODID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<LegendInfo>> LEGEND_INFO =
            COMPONENTS.register("legend_info", () -> DataComponentType.<LegendInfo>builder()
                    .persistent(LegendInfo.CODEC).networkSynchronized(LegendInfo.STREAM_CODEC).build());

    public static final Map<Legend, DeferredItem<LegendaryWeapon>> WEAPONS = new EnumMap<>(Legend.class);
    static {
        for (Legend legend : Legend.values()) {
            WEAPONS.put(legend, ITEMS.register(legend.key, () -> new LegendaryWeapon(legend)));
        }
    }

    /** Decorative letter. The courier's own letter is part of his model. */
    public static final DeferredItem<Item> SEALED_LETTER = ITEMS.registerSimpleItem("sealed_letter",
            new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));

    public static final DeferredHolder<EntityType<?>, EntityType<CourierEntity>> COURIER = ENTITIES.register("courier",
            () -> EntityType.Builder.<CourierEntity>of(CourierEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.95F).eyeHeight(1.62F).fireImmune().clientTrackingRange(10).updateInterval(1).noSave().noSummon()
                    .build(SKM4Core.MODID + ":courier"));

    public static final DeferredHolder<EntityType<?>, EntityType<GuardEntity>> GUARD = ENTITIES.register("guard",
            () -> EntityType.Builder.<GuardEntity>of(GuardEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.95F).eyeHeight(1.62F).fireImmune().clientTrackingRange(10)
                    .build(SKM4Core.MODID + ":guard"));

    /** Hahamove, the player parcel service: the rider and his van (both only seen by their one player). */
    public static final DeferredHolder<EntityType<?>, EntityType<dev.skm4.core.parcel.HahamoveRider>> HAHAMOVE_RIDER = ENTITIES.register("hahamove_rider",
            () -> EntityType.Builder.<dev.skm4.core.parcel.HahamoveRider>of(dev.skm4.core.parcel.HahamoveRider::new, MobCategory.MISC)
                    .sized(0.6F, 1.95F).eyeHeight(1.62F).fireImmune().clientTrackingRange(10).updateInterval(1).noSave().noSummon()
                    .build(SKM4Core.MODID + ":hahamove_rider"));

    public static final DeferredHolder<EntityType<?>, EntityType<dev.skm4.core.parcel.HahamoveVan>> HAHAMOVE_VAN = ENTITIES.register("hahamove_van",
            () -> EntityType.Builder.<dev.skm4.core.parcel.HahamoveVan>of(dev.skm4.core.parcel.HahamoveVan::new, MobCategory.MISC)
                    .sized(2.0F, 2.0F).fireImmune().clientTrackingRange(8).updateInterval(1).noSave().noSummon()
                    .build(SKM4Core.MODID + ":hahamove_van"));

    /** Gerak, the ride service: the car (the driver is drawn inside it). Seen by everyone nearby. */
    public static final DeferredHolder<EntityType<?>, EntityType<dev.skm4.core.ride.GerakCar>> GERAK_CAR = ENTITIES.register("gerak_car",
            () -> EntityType.Builder.<dev.skm4.core.ride.GerakCar>of(dev.skm4.core.ride.GerakCar::new, MobCategory.MISC)
                    .sized(2.4F, 1.9F).fireImmune().clientTrackingRange(10).updateInterval(1).noSave().noSummon()
                    .build(SKM4Core.MODID + ":gerak_car"));

    public static final DeferredRegister<net.minecraft.world.inventory.MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, SKM4Core.MODID);
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<dev.skm4.core.parcel.ParcelMenu>> PARCEL_MENU =
            MENUS.register("parcel", () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(dev.skm4.core.parcel.ParcelMenu::fromNetwork));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("legendaries",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.skm4core"))
                    .icon(() -> new ItemStack(WEAPONS.get(Legend.TEMPEST_EDGE).get()))
                    .displayItems((params, out) -> {
                        for (Legend legend : Legend.values()) out.accept(WEAPONS.get(legend).get());
                    })
                    .build());

    static {
        LOOT_MODIFIERS.register("legendary_event", () -> LegendaryLootModifier.CODEC);
    }

    public static Item weapon(Legend legend) {
        return WEAPONS.get(legend).get();
    }

    static void register(IEventBus bus) {
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        COMPONENTS.register(bus);
        TABS.register(bus);
        SOUNDS.register(bus);
        LOOT_MODIFIERS.register(bus);
    }
}
