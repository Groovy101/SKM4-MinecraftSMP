package dev.skm4.flags;

import com.mojang.logging.LogUtils;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.slf4j.Logger;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Mod(SKM4Flags.MODID)
public final class SKM4Flags {
    public static final String MODID = "skm4flags";
    public static final Logger LOG = LogUtils.getLogger();

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, MODID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MODID);
    private static final DeferredRegister<EntityDataSerializer<?>> DATA = DeferredRegister.create(NeoForgeRegistries.Keys.ENTITY_DATA_SERIALIZERS, MODID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, MODID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final DeferredHolder<EntityDataSerializer<?>, EntityDataSerializer<Spec>> SPEC_DATA = DATA.register("spec", () -> EntityDataSerializer.forValueType(Spec.STREAM));
    public static final DeferredHolder<EntityDataSerializer<?>, EntityDataSerializer<List<Point>>> POINTS_DATA = DATA.register("points", () -> EntityDataSerializer.forValueType(Point.STREAM.apply(ByteBufCodecs.list(Rules.POINTS))));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Spec>> LOOK = COMPONENTS.registerComponentType("look", b -> b.persistent(Spec.CODEC).networkSynchronized(Spec.STREAM).cacheEncoding());

    public static final DeferredHolder<EntityType<?>, EntityType<Hung>> HUNG = ENTITIES.register("hung", () -> EntityType.Builder.<Hung>of(Hung::new, MobCategory.MISC)
            .sized(0.1F, 0.1F).eyeHeight(0).clientTrackingRange(12).updateInterval(Integer.MAX_VALUE).fireImmune().build("hung"));

    public static final Map<Kind, DeferredItem<FlagItem>> PIECES = new EnumMap<>(Kind.class);
    static { for (Kind k : Kind.ALL) PIECES.put(k, ITEMS.registerItem(k.item, p -> new FlagItem(k, p))); }
    public static final DeferredItem<KitItem> KIT = ITEMS.registerItem("decorators_kit", p -> new KitItem(p.stacksTo(1)));

    public static final DeferredHolder<SoundEvent, SoundEvent> PLACE = sound("place"), TAKE = sound("take"), RUSTLE = sound("rustle");
    private static DeferredHolder<SoundEvent, SoundEvent> sound(String n) { return SOUNDS.register(n, () -> SoundEvent.createVariableRangeEvent(id(n))); }

    static {
        TABS.register("flags", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.skm4flags")).icon(() -> FlagItem.of(Presets.SCHOOL_FLAG))
                .displayItems((p, out) -> {
                    out.accept(KIT.get());
                    for (Kind k : Kind.ALL) out.accept(PIECES.get(k).get());
                    for (Presets.Set s : Presets.ALL) for (Spec x : s.pieces()) out.accept(FlagItem.named(x, s.name()));
                }).build());
    }

    public SKM4Flags(IEventBus bus, ModContainer mod) {
        ITEMS.register(bus);
        ENTITIES.register(bus);
        COMPONENTS.register(bus);
        DATA.register(bus);
        SOUNDS.register(bus);
        TABS.register(bus);
        bus.addListener(Net::register);
        mod.registerConfig(ModConfig.Type.COMMON, Rules.SPEC);
        Placing.listen(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(FlagCommand::register);
    }

    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(MODID, path); }
}
