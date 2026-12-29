package com.github.lunatrius.schematica.station;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.List;

/** Gives a station the liquid of a tank or of a pipe. Its back is on the station, and its front takes the liquid. */
public class PlugBlock extends BaseEntityBlock {
    public static final MapCodec<PlugBlock> CODEC = simpleCodec(PlugBlock::new);
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    /** Whether one can see the liquid in it. */
    public static final BooleanProperty WINDOW = BooleanProperty.create("window");
    private static final VoxelShape[] SHAPES = Arrays.stream(Direction.values()).map(PlugBlock::shape).toArray(VoxelShape[]::new);

    public PlugBlock(final Properties properties) {
        super(properties);
        registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(StationBlock.SKIN, Skin.INDUSTRIAL).setValue(WINDOW, false));
    }

    private static VoxelShape shape(final Direction front) {
        return Shapes.or(slab(front, 4.5, 0, 1.5), slab(front, 5, 1.5, 6), slab(front, 2.75, 6, 13.75), slab(front, 3.5, 13.75, 16));
    }

    /** A box around the axis, from one distance to another behind the front. */
    private static VoxelShape slab(final Direction front, final double edge, final double from, final double to) {
        final boolean positive = front.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        final double low = positive ? 16 - to : from;
        final double high = positive ? 16 - from : to;
        return switch (front.getAxis()) {
            case X -> box(low, edge, edge, high, 16 - edge, 16 - edge);
            case Y -> box(edge, low, edge, 16 - edge, high, 16 - edge);
            case Z -> box(edge, edge, low, 16 - edge, 16 - edge, high);
        };
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, StationBlock.SKIN, WINDOW);
    }

    @Override
    protected VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context) {
        return SHAPES[state.getValue(FACING).ordinal()];
    }

    @Override
    protected RenderShape getRenderShape(final BlockState state) {
        return RenderShape.MODEL;
    }

    /** The back goes to the station that was clicked, or else to one that is beside it. */
    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context) {
        final Level level = context.getLevel();
        final BlockPos pos = context.getClickedPos();
        final Direction clicked = context.getClickedFace().getOpposite();
        Direction back = clicked;
        if (!isStation(level, pos.relative(clicked))) {
            for (final Direction side : Direction.values()) {
                if (isStation(level, pos.relative(side))) {
                    back = side;
                }
            }
        }
        final BlockState station = level.getBlockState(pos.relative(back));
        return defaultBlockState().setValue(FACING, back.getOpposite())
                .setValue(StationBlock.SKIN, station.getBlock() instanceof StationBlock ? station.getValue(StationBlock.SKIN) : Skin.INDUSTRIAL);
    }

    private static boolean isStation(final BlockGetter level, final BlockPos pos) {
        return level.getBlockState(pos).getBlock() instanceof StationBlock;
    }

    @Override
    protected BlockState rotate(final BlockState state, final Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(final BlockState state, final Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }

    @Override
    public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
        return new PlugBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(final Level level, final BlockState state, final BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, StationContent.PLUG_ENTITY.get(), (world, pos, current, plug) -> plug.serverTick());
    }

    /** Buckets work as with any tank. Blocks can be placed on it, because a tank or a pipe belongs there. */
    @Override
    protected ItemInteractionResult useItemOn(final ItemStack stack, final BlockState state, final Level level, final BlockPos pos, final Player player,
            final InteractionHand hand, final BlockHitResult hit) {
        if (FluidUtil.getFluidHandler(stack.copyWithCount(1)).isPresent()) {
            if (level.isClientSide) {
                return ItemInteractionResult.SUCCESS;
            }
            if (player.mayBuild() && level.getBlockEntity(pos) instanceof PlugBlockEntity plug && FluidUtil.interactWithFluidHandler(player, hand, plug.getInput())) {
                return ItemInteractionResult.SUCCESS;
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        return stack.getItem() instanceof BlockItem ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof PlugBlockEntity plug) {
            plug.updateView();
            player.displayClientMessage(plug.getView().summary(), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** With the wrench. */
    static void switchWindow(final Level level, final BlockPos pos, final BlockState state) {
        level.setBlock(pos, state.cycle(WINDOW), Block.UPDATE_ALL);
        level.playSound(null, pos, SoundEvents.COPPER_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.6F, state.getValue(WINDOW) ? 0.9F : 1.2F);
    }

    @Override
    protected void onPlace(final BlockState state, final Level level, final BlockPos pos, final BlockState old, final boolean moved) {
        if (!old.is(this) || old.getValue(FACING) != state.getValue(FACING)) {
            Stations.networkChanged(level, pos);
            level.invalidateCapabilities(pos);
        }
        super.onPlace(state, level, pos, old, moved);
    }

    @Override
    protected void onRemove(final BlockState state, final Level level, final BlockPos pos, final BlockState next, final boolean moved) {
        super.onRemove(state, level, pos, next, moved);
        if (!next.is(this)) {
            Stations.networkChanged(level, pos);
        }
    }

    @Override
    public void appendHoverText(final ItemStack stack, final Item.TooltipContext context, final List<Component> tooltip, final TooltipFlag flag) {
        final FluidStack liquid = PlugBlockEntity.liquidIn(stack);
        if (!liquid.isEmpty()) {
            tooltip.add(PlugView.amount(liquid.getHoverName(), liquid.getAmount()).withStyle(ChatFormatting.AQUA));
        }
        tooltip.add(Component.translatable("schematica.plug.item").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("schematica.plug.item.window").withStyle(ChatFormatting.GRAY));
    }
}
