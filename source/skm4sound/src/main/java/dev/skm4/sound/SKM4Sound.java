package dev.skm4.sound;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;

/**
 * Speakers, microphones, a music console and a PA device. Every device belongs to a zone (Arena, Dewan, School); a voice or a song of a zone comes out of
 * that zone's speakers, the PA device's voice out of all of them.
 * Server: {@link Zones} knows devices and rights, {@link Live} the open microphones, {@link Music} the songs. Game: the package client.
 */
@Mod(SKM4Sound.MODID)
public final class SKM4Sound {
    public static final String MODID = "skm4sound";
    public static final Logger LOG = LogUtils.getLogger();

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, MODID);
    private static final DeferredRegister.DataComponents PARTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MODID);

    /** The zone that an item is paired with. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> ZONE = PARTS.registerComponentType("zone", b -> b.persistent(Codec.string(1, Zones.LONGEST)).networkSynchronized(ByteBufCodecs.stringUtf8(Zones.LONGEST)));

    /** Only staff can break one (see {@link #breaking}), no fight in the arena blows one up, and no piston moves one. */
    private static BlockBehaviour.Properties body() { return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(2, 1200).sound(SoundType.METAL).noOcclusion().pushReaction(PushReaction.BLOCK); }
    public static final DeferredBlock<DeviceBlock> SPEAKER = BLOCKS.register("speaker", () -> new DeviceBlock.Speaker(body()));
    public static final DeferredBlock<DeviceBlock> STAND = BLOCKS.register("mic_stand", () -> new DeviceBlock(Kind.STAND, body()));
    public static final DeferredBlock<DeviceBlock> CONSOLE = BLOCKS.register("console", () -> new DeviceBlock(Kind.CONSOLE, body()));
    public static final DeferredBlock<DeviceBlock> PA = BLOCKS.register("pa", () -> new DeviceBlock(Kind.PA, body()));
    public static final DeferredItem<DeviceItem> SPEAKER_ITEM = ITEMS.register("speaker", () -> new DeviceItem(SPEAKER.get()));
    public static final DeferredItem<DeviceItem> STAND_ITEM = ITEMS.register("mic_stand", () -> new DeviceItem(STAND.get()));
    public static final DeferredItem<DeviceItem> CONSOLE_ITEM = ITEMS.register("console", () -> new DeviceItem(CONSOLE.get()));
    public static final DeferredItem<DeviceItem> PA_ITEM = ITEMS.register("pa", () -> new DeviceItem(PA.get()));
    public static final DeferredItem<MicItem> MIC = ITEMS.register("microphone", () -> new MicItem(new Item.Properties().stacksTo(1).fireResistant()));
    public static final DeferredHolder<SoundEvent, SoundEvent> OPEN = SOUNDS.register("pa_open", () -> SoundEvent.createVariableRangeEvent(id("pa_open"))), CLOSE = SOUNDS.register("pa_close", () -> SoundEvent.createVariableRangeEvent(id("pa_close")));
    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DeviceEntity>> DEVICE = ENTITIES.register("device", () -> BlockEntityType.Builder.of(DeviceEntity::new, SPEAKER.get(), STAND.get(), CONSOLE.get(), PA.get()).build(null));

    public SKM4Sound(IEventBus bus, ModContainer mod) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        SOUNDS.register(bus);
        PARTS.register(bus);
        bus.addListener(Net::register);
        mod.registerConfig(ModConfig.Type.COMMON, Rules.SPEC);
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> { if (e.getTabKey() == CreativeModeTabs.OP_BLOCKS) { e.accept(SPEAKER_ITEM); e.accept(STAND_ITEM); e.accept(CONSOLE_ITEM); e.accept(PA_ITEM); e.accept(MIC); } });
        var game = NeoForge.EVENT_BUS;
        game.addListener(SoundCommand::register);
        game.addListener((ServerStartedEvent e) -> Library.start(e.getServer()));
        game.addListener((ServerTickEvent.Post e) -> { Zones.tick(e.getServer()); Live.tick(e.getServer()); Music.tick(e.getServer()); });
        game.addListener((ServerStoppingEvent e) -> Live.stopping(e.getServer()));
        game.addListener((ServerStoppedEvent e) -> { Live.clear(); DeviceBlock.CLICKED.clear(); Music.clear(); Library.stop(); Rules.told.clear(); });
        game.addListener((PlayerEvent.PlayerLoggedInEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) { Zones.greet(p); Music.greet(p); } });
        game.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> { Live.gone(e.getEntity().getUUID()); DeviceBlock.CLICKED.remove(e.getEntity().getUUID()); Library.forget(e.getEntity().getUUID()); Rules.told.remove(e.getEntity().getUUID()); });
        game.addListener((PlayerEvent.StartTracking e) -> { if (e.getEntity() instanceof ServerPlayer p && e.getTarget() instanceof ServerPlayer other) Live.show(p, other); });
        game.addListener(SKM4Sound::breaking);
    }

    private static void breaking(BlockEvent.BreakEvent e) {
        if (e.getState().getBlock() instanceof DeviceBlock && !(e.getPlayer() instanceof ServerPlayer p && Rules.may(p))) e.setCanceled(true);
    }

    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(MODID, path); }
}
