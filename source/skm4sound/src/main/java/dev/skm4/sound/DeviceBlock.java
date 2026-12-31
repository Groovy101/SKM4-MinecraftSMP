package dev.skm4.sound;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Microphone stand, music console and PA device; the speaker below can also hang. LIT is the switch of a microphone, and the lamp of the rest. */
public class DeviceBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    /** When each player clicked a device last, in ticks of the server. */
    static final Map<UUID, Integer> CLICKED = new HashMap<>();
    public final Kind kind;
    private final MapCodec<DeviceBlock> codec;

    DeviceBlock(Kind kind, Properties p) {
        super(p);
        this.kind = kind;
        codec = simpleCodec(q -> new DeviceBlock(kind, q));
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false));
    }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return codec; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, LIT); }
    @Override public BlockEntity newBlockEntity(BlockPos at, BlockState s) { return new DeviceEntity(at, s); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }
    /** The model's front looks at whoever places it. The microphone of a stand points at them, too. */
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }

    /** A box in model coordinates (front to the north), turned like the block. */
    static VoxelShape box(Direction d, double x, double y, double z, double X, double Y, double Z) {
        return switch (d) {
            case SOUTH -> Block.box(16 - X, y, 16 - Z, 16 - x, Y, 16 - z);
            case EAST -> Block.box(16 - Z, y, x, 16 - z, Y, X);
            case WEST -> Block.box(z, y, 16 - X, Z, Y, 16 - x);
            default -> Block.box(x, y, z, X, Y, Z);
        };
    }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos at, CollisionContext c) {
        return switch (kind) { case STAND -> Block.box(4, 0, 4, 12, 16, 12); case PA -> box(s.getValue(FACING), 1, 0, 4, 15, 6, 14); default -> box(s.getValue(FACING), 0, 0, 2, 16, 14, 16); };
    }

    @Override protected void onRemove(BlockState s, Level l, BlockPos at, BlockState next, boolean moved) {
        if (l instanceof ServerLevel sl && !next.is(this)) Zones.of(sl.getServer()).remove(GlobalPos.of(l.dimension(), at));
        super.onRemove(s, l, at, next, moved);
    }

    @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos at, Player who, BlockHitResult hit) {
        if (!(who instanceof ServerPlayer p) || !(l.getBlockEntity(at) instanceof DeviceEntity d)) return InteractionResult.sidedSuccess(l.isClientSide);
        // The game clicks again every 4 ticks while the button is down. Without this a slow click would switch on and off at once.
        int now = p.server.getTickCount();
        Integer last = CLICKED.put(p.getUUID(), now);
        if (last != null && now >= last && now - last < 9) return InteractionResult.CONSUME;
        boolean talk = kind == Kind.PA || kind == Kind.STAND && !p.isSecondaryUseActive();
        if (!(talk ? Rules.mayTalk(p) : Rules.may(p))) { p.displayClientMessage(Net.msg("staff"), true); return InteractionResult.CONSUME; }
        if (kind == Kind.PA) Live.pa(p, at);
        else if (kind == Kind.STAND && !p.isSecondaryUseActive()) turn(d, !d.on(), p);
        else Net.open(p, d);
        return InteractionResult.CONSUME;
    }

    /** Switches a microphone. */
    static void turn(DeviceEntity d, boolean on, ServerPlayer p) {
        light(d, on);
        d.getLevel().playSound(null, d.getBlockPos(), SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, .4F, on ? .9F : .7F);
        p.displayClientMessage(Net.msg(on ? "mic_on" : "mic_off", d.zone()), true);
    }
    static void light(DeviceEntity d, boolean on) {
        if (d.on() == on) return;
        d.getLevel().setBlock(d.getBlockPos(), d.getBlockState().setValue(LIT, on), Block.UPDATE_ALL);
        d.note();
    }

    /** Hangs on a wall or a ceiling, or stands on the floor. */
    static final class Speaker extends DeviceBlock {
        static final EnumProperty<AttachFace> FACE = BlockStateProperties.ATTACH_FACE;
        private final MapCodec<Speaker> codec = simpleCodec(Speaker::new);
        Speaker(Properties p) { super(Kind.SPEAKER, p); registerDefaultState(defaultBlockState().setValue(FACE, AttachFace.WALL).setValue(LIT, true)); }
        @Override protected MapCodec<? extends BaseEntityBlock> codec() { return codec; }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { super.createBlockStateDefinition(b); b.add(FACE); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
            Direction side = c.getClickedFace();
            return side.getAxis() == Direction.Axis.Y ? defaultBlockState().setValue(FACE, side == Direction.UP ? AttachFace.FLOOR : AttachFace.CEILING).setValue(FACING, c.getHorizontalDirection().getOpposite()) : defaultBlockState().setValue(FACING, side);
        }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos at, CollisionContext c) {
            return switch (s.getValue(FACE)) { case WALL -> box(s.getValue(FACING), 3, 1, 5.5, 13, 15, 16); case FLOOR -> box(s.getValue(FACING), 3, 0, 2.5, 13, 15, 12); case CEILING -> box(s.getValue(FACING), 3, 0, 2.5, 13, 16, 12); };
        }
    }
}
