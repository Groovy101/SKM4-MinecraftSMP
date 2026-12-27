package dev.skm4.tv;

import com.mojang.serialization.MapCodec;
import dev.skm4.tv.compat.Claims;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.fml.ModList;

/** The flat TV: 3 blocks wide and 2 high, on a wall or on its own feet. Every part is a block; the one in the middle below holds the settings. */
public final class BigTvBlock extends TvBlock {
    public static final MapCodec<BigTvBlock> CODEC = simpleCodec(BigTvBlock::new);
    /** From the left to the right as seen from the front, first the lower row: 0 1 2, then 3 4 5. */
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 5);
    /** On feet, or flat on the wall? */
    public static final BooleanProperty STANDS = BooleanProperty.create("stands");
    public static final int PARTS = 6, MAIN = 1;
    private static final boolean CLAIMS = ModList.get().isLoaded("ftbchunks");
    /** Which part goes to the clicked place, the best first. */
    private static final int[] ON_WALL = {1, 4, 0, 2, 3, 5}, ON_FLOOR = {1, 0, 2};

    private static final VoxelShape[] SHAPES = new VoxelShape[4 * PARTS * 2];
    static {
        for (Direction d : Direction.Plane.HORIZONTAL) for (int p = 0; p < PARTS; p++) {
            SHAPES[index(d, p, false)] = part(d, p, -15, 3, 12.5, 31, 31, 16);
            SHAPES[index(d, p, true)] = Shapes.or(part(d, p, -15, 3, 6, 31, 31, 9.5), part(d, p, -9, 0, 4, -4, 3, 12), part(d, p, 20, 0, 4, 25, 3, 12));
        }
    }
    private static int index(Direction d, int part, boolean stands) { return d.get2DDataValue() * PARTS * 2 + part * 2 + (stands ? 1 : 0); }
    /** The piece of a box of the whole TV that lies in this part. */
    private static VoxelShape part(Direction d, int p, double x0, double y0, double d0, double x1, double y1, double d1) {
        double ox = column(p) * 16, oy = row(p) * 16;
        x0 = Math.max(0, x0 - ox); x1 = Math.min(16, x1 - ox); y0 = Math.max(0, y0 - oy); y1 = Math.min(16, y1 - oy);
        return x0 < x1 && y0 < y1 ? Glass.box(d, x0, y0, d0, x1, y1, d1) : Shapes.empty();
    }

    public BigTvBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(PART, MAIN).setValue(STANDS, false));
    }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { super.createBlockStateDefinition(b); b.add(PART, STANDS); }

    /** -1 left, 0 middle, 1 right. */
    private static int column(int part) { return part % 3 - 1; }
    private static int row(int part) { return part / 3; }
    /** Where a part is when this is the main block. */
    static BlockPos place(BlockPos main, Direction f, int part) { return main.relative(f.getCounterClockWise(), column(part)).above(row(part)); }
    @Override public BlockPos main(BlockState s, BlockPos at) { int p = s.getValue(PART); return at.relative(s.getValue(FACING).getClockWise(), column(p)).below(row(p)); }
    @Override public Glass glass(BlockState s) { return s.getValue(STANDS) ? Glass.STAND : Glass.WALL; }
    @Override protected boolean powered(Level l, BlockPos main, BlockState s) {
        for (int i = 0; i < PARTS; i++) if (l.hasNeighborSignal(place(main, s.getValue(FACING), i))) return true;
        return false;
    }

    @Override public BlockEntity newBlockEntity(BlockPos at, BlockState s) { return s.getValue(PART) == MAIN ? new TvEntity(at, s) : null; }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos at, CollisionContext c) { return SHAPES[index(s.getValue(FACING), s.getValue(PART), s.getValue(STANDS))]; }
    /** In a mirror left and right change places. */
    @Override protected BlockState mirror(BlockState s, Mirror m) {
        if (m == Mirror.NONE) return s;
        int p = s.getValue(PART);
        return super.mirror(s, m).setValue(PART, row(p) * 3 + 1 - column(p));
    }

    // ---- placing: all or nothing ----

    @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
        Direction side = c.getClickedFace();
        boolean wall = side.getAxis().isHorizontal(), stands = side == Direction.UP;
        BlockState s = defaultBlockState().setValue(FACING, wall ? side : c.getHorizontalDirection().getOpposite()).setValue(STANDS, stands);
        for (int p : stands ? ON_FLOOR : ON_WALL) {
            BlockState t = s.setValue(PART, p);
            if (room(c, t)) return t;
        }
        return null;
    }
    private boolean room(BlockPlaceContext c, BlockState s) {
        Level l = c.getLevel();
        Player who = c.getPlayer();
        CollisionContext shape = who == null ? CollisionContext.empty() : CollisionContext.of(who);
        BlockPos main = main(s, c.getClickedPos());
        for (int i = 0; i < PARTS; i++) {
            BlockPos at = place(main, s.getValue(FACING), i);
            if (l.isOutsideBuildHeight(at) || !l.getWorldBorder().isWithinBounds(at) || !l.isLoaded(at) || !l.getBlockState(at).canBeReplaced(c) || !l.isUnobstructed(s.setValue(PART, i), at, shape)) return false;
            // The game and FTB Chunks only ask about the clicked block, but the TV may reach over a border.
            if (who instanceof ServerPlayer p && (!l.mayInteract(p, at) || CLAIMS && Claims.mayNotEdit(p, at))) return false;
        }
        return true;
    }

    @Override public void setPlacedBy(Level l, BlockPos at, BlockState s, LivingEntity who, ItemStack i) {
        if (l.isClientSide) return;
        // Without a player (Create's schematic cannon) nobody has looked whether there is room: tick() does it.
        if (who != null) fill(l, main(s, at), s);
        super.setPlacedBy(l, at, s, who, i);
    }
    /** Mods and commands can put a single part. One tick later it becomes a whole TV if there is room, and an item again if not. */
    @Override protected void onPlace(BlockState s, Level l, BlockPos at, BlockState old, boolean moved) {
        super.onPlace(s, l, at, old, moved);
        if (!l.isClientSide && !old.is(this)) l.scheduleTick(at, this, 1);
    }
    @Override protected void tick(BlockState s, ServerLevel l, BlockPos at, RandomSource random) {
        BlockPos main = main(s, at);
        boolean whole = true, room = true;
        for (int p = 0; p < PARTS; p++) {
            BlockPos to = place(main, s.getValue(FACING), p);
            if (l.isOutsideBuildHeight(to) || !l.isLoaded(to)) { room = whole = false; break; }
            BlockState t = l.getBlockState(to);
            if (t.is(this) && t.getValue(PART) == p && t.getValue(FACING) == s.getValue(FACING) && t.getValue(STANDS) == s.getValue(STANDS)) continue;
            whole = false;
            if (!t.canBeReplaced()) room = false;
        }
        if (whole) return;
        if (room) { fill(l, main, s); return; }
        l.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
        popResource(l, at, new ItemStack(this));
    }
    /** Puts all parts that are not there yet. */
    static void fill(Level l, BlockPos main, BlockState s) {
        // 16: nobody looks at neighbours while the TV is not whole.
        for (int p = 0; p < PARTS; p++) {
            BlockPos to = place(main, s.getValue(FACING), p);
            BlockState t = s.setValue(PART, p).setValue(ON, false);
            if (l.getBlockState(to) != t) l.setBlock(to, t, Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    // ---- breaking: one part takes all others along, and only the main part drops the item (see its loot table) ----

    @Override protected BlockState updateShape(BlockState s, Direction side, BlockState other, LevelAccessor l, BlockPos at, BlockPos where) {
        Direction right = s.getValue(FACING).getCounterClockWise();
        int p = s.getValue(PART), c = column(p), r = row(p);
        if (side == right) c++; else if (side == right.getOpposite()) c--; else if (side == Direction.UP) r++; else if (side == Direction.DOWN) r--; else return s;
        if (c < -1 || c > 1 || r < 0 || r > 1) return s;
        return other.is(this) && other.getValue(PART) == r * 3 + 1 + c && other.getValue(FACING) == s.getValue(FACING) && other.getValue(STANDS) == s.getValue(STANDS) ? s : Blocks.AIR.defaultBlockState();
    }

    /** In creative mode nothing shall drop, so the main part has to go first. */
    @Override public BlockState playerWillDestroy(Level l, BlockPos at, BlockState s, Player who) {
        if (!l.isClientSide && who.isCreative() && s.getValue(PART) != MAIN) {
            BlockPos main = main(s, at);
            BlockState m = l.getBlockState(main);
            if (m.is(this) && m.getValue(PART) == MAIN && m.getValue(FACING) == s.getValue(FACING)) {
                l.setBlock(main, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                l.levelEvent(who, 2001, main, Block.getId(m));
            }
        }
        return super.playerWillDestroy(l, at, s, who);
    }
}
