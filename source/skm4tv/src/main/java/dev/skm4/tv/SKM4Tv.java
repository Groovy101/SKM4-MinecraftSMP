package dev.skm4.tv;

import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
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
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

@Mod(SKM4Tv.MODID)
public final class SKM4Tv {
    public static final String MODID = "skm4tv";
    public static final Logger LOG = LogUtils.getLogger();
    /** The cameras need their own mod. A TV keeps its channel without it, and shows no signal. */
    public static final boolean CAMERAS = net.neoforged.fml.ModList.get().isLoaded("skm4cctv");
    public static java.util.List<Channel> channels() { return CAMERAS ? Channel.ALL : Channel.ALL.subList(0, Channel.CCTV.ordinal()); }

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);

    /** Glows a little when it is on, no piston moves it, and water does not wash it away (forceSolidOn: the thin parts would not count as solid). */
    private static BlockBehaviour.Properties set() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5F).sound(SoundType.WOOD).noOcclusion().forceSolidOn().pushReaction(PushReaction.BLOCK).lightLevel(s -> s.getValue(TvBlock.ON) ? 7 : 0);
    }
    public static final DeferredBlock<TvBlock> TV = BLOCKS.register("tv", () -> new TvBlock(set()));
    public static final DeferredBlock<BigTvBlock> BIG_TV = BLOCKS.register("big_tv", () -> new BigTvBlock(set()));
    public static final DeferredItem<BlockItem> TV_ITEM = ITEMS.registerSimpleBlockItem(TV);
    public static final DeferredItem<BigTvItem> BIG_TV_ITEM = ITEMS.register("big_tv", () -> new BigTvItem(BIG_TV.get(), new Item.Properties()));
    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TvEntity>> TV_ENTITY = ENTITIES.register("tv", () -> BlockEntityType.Builder.of(TvEntity::new, TV.get(), BIG_TV.get()).build(null));

    public SKM4Tv(IEventBus bus, ModContainer mod) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        bus.addListener(Net::register);
        mod.registerConfig(ModConfig.Type.COMMON, Rules.SPEC);
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> { if (e.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) { e.accept(TV_ITEM); e.accept(BIG_TV_ITEM); } });
        var game = NeoForge.EVENT_BUS;
        game.addListener(TvCommand::register);
        game.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> Remote.forget(e.getEntity().getUUID()));
        game.addListener((ServerTickEvent.Post e) -> Shows.tick(e.getServer()));
        game.addListener((ServerStoppedEvent e) -> { Remote.forgetAll(); Shows.clear(); });
    }

    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(MODID, path); }
}
