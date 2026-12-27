package dev.skm4.tv;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The small TV with a tube. */
public class TvBlock extends BaseEntityBlock {
    public static final MapCodec<TvBlock> CODEC = simpleCodec(TvBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    /** Is it on? Only for the light; everything else is in {@link TvEntity}. */
    public static final BooleanProperty ON = BlockStateProperties.LIT;
    private static final VoxelShape[] SHAPES = new VoxelShape[4];
    static { for (Direction d : Direction.Plane.HORIZONTAL) SHAPES[d.get2DDataValue()] = Glass.box(d, 0, 0, 1, 16, 13, 14); }

    public TvBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(ON, false));
    }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, ON); }

    /** The block that holds the settings. */
    public BlockPos main(BlockState s, BlockPos at) { return at; }
    public Glass glass(BlockState s) { return Glass.SMALL; }
    /** Does redstone reach any part of it? */
    protected boolean powered(Level l, BlockPos main, BlockState s) { return l.hasNeighborSignal(main); }

    /** The TV that this block belongs to, or null. */
    public static TvEntity at(BlockGetter l, BlockPos at) {
        BlockState s = l.getBlockState(at);
        return s.getBlock() instanceof TvBlock b && l.getBlockEntity(b.main(s, at)) instanceof TvEntity t ? t : null;
    }

    @Override public BlockEntity newBlockEntity(BlockPos at, BlockState s) { return new TvEntity(at, s); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos at, CollisionContext c) { return SHAPES[s.getValue(FACING).get2DDataValue()]; }
    @Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }

    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }
    @Override public void setPlacedBy(Level l, BlockPos at, BlockState s, LivingEntity who, ItemStack i) {
        if (!l.isClientSide && who instanceof Player p && at(l, at) instanceof TvEntity t) t.owner(p);
    }

    @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos at, Player p, BlockHitResult hit) {
        TvEntity t = at(l, at);
        if (t == null) return InteractionResult.PASS;
        // Always the remote, also on YouTube and Twitch (its WATCH button opens the link): otherwise nobody finds the way back to another channel.
        // The server decides and answers, so that claims, the jail and the like count for the link as well.
        if (p instanceof ServerPlayer sp) Remote.open(sp, t, false);
        return InteractionResult.sidedSuccess(l.isClientSide);
    }

    @Override protected void neighborChanged(BlockState s, Level l, BlockPos at, Block from, BlockPos where, boolean moved) {
        super.neighborChanged(s, l, at, from, where, moved);
        if (!l.isClientSide && at(l, at) instanceof TvEntity t) t.wire(powered(l, t.getBlockPos(), s));
    }
}
