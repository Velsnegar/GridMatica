package com.github.lunatrius.schematica.station;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.function.UnaryOperator;

/** A cable that is fixed to the ground, a wall or a ceiling. It connects the same things as the loose one, and comes from the same item. */
public class ReliefCableBlock extends CableBlock {
    public static final MapCodec<CableBlock> CODEC = simpleCodec(ReliefCableBlock::new);
    /** Where the surface is. */
    public static final DirectionProperty MOUNT = BlockStateProperties.FACING;
    /** Whether something is connected right opposite of the surface. */
    public static final BooleanProperty AWAY = BooleanProperty.create("away");
    /** The four directions along the surface, in the order of {@link #along}. Named by number, because their meaning depends on the surface. */
    private static final List<EnumProperty<Run>> RUNS = List.of(run("first"), run("second"), run("third"), run("fourth"));
    private static final Direction[][] ALONG = Arrays.stream(Direction.values())
            .map(mount -> Arrays.stream(Direction.values()).filter(side -> side.getAxis() != mount.getAxis()).toArray(Direction[]::new)).toArray(Direction[][]::new);
    /** By the surface, then by the runs and what is opposite. */
    private static final VoxelShape[][] SHAPES = new VoxelShape[6][256 * 2];

    public ReliefCableBlock(final Properties properties) {
        super(properties);
    }

    private static EnumProperty<Run> run(final String name) {
        return EnumProperty.create(name, Run.class);
    }

    private static Direction[] along(final BlockState state) {
        return ALONG[state.getValue(MOUNT).ordinal()];
    }

    /** What the cable does on that side. */
    public static Run run(final BlockState state, final Direction side) {
        final int index = Arrays.asList(along(state)).indexOf(side);
        return index < 0 ? Run.NONE : state.getValue(RUNS.get(index));
    }

    @Override
    protected BlockState alone(final BlockState original) {
        BlockState state = original.setValue(MOUNT, Direction.DOWN).setValue(AWAY, false);
        for (final EnumProperty<Run> run : RUNS) {
            state = state.setValue(run, Run.NONE);
        }
        return state;
    }

    @Override
    protected MapCodec<? extends CableBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        RUNS.forEach(builder::add);
        builder.add(MOUNT, AWAY, WATERLOGGED, StationBlock.SKIN);
    }

    @Override
    public String getDescriptionId() {
        return StationContent.CABLE.get().getDescriptionId();
    }

    @Override
    protected VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context) {
        int index = state.getValue(AWAY) ? 1 : 0;
        for (final EnumProperty<Run> run : RUNS) {
            index = index * 4 + state.getValue(run).ordinal();
        }
        final VoxelShape[] shapes = SHAPES[state.getValue(MOUNT).ordinal()];
        if (shapes[index] == null) {
            shapes[index] = shape(state);
        }
        return shapes[index];
    }

    private static VoxelShape shape(final BlockState state) {
        final Direction mount = state.getValue(MOUNT);
        final Direction away = mount.getOpposite();
        VoxelShape shape = reach(mount, 8, away, -4);
        if (state.getValue(AWAY)) {
            shape = Shapes.or(shape, reach(mount, 8, away, 8));
        }
        for (int i = 0; i < RUNS.size(); i++) {
            final Run run = state.getValue(RUNS.get(i));
            final Direction side = along(state)[i];
            if (run != Run.NONE) {
                shape = Shapes.or(shape, reach(mount, 8, away, -4, side, 8));
            }
            if (run == Run.STEP) {
                shape = Shapes.or(shape, reach(mount, 8, away, 3, side, 8, side.getOpposite(), -4));
            }
            if (run == Run.CLIMB) {
                shape = Shapes.or(shape, reach(mount, 8, away, 8, side, 8, side.getOpposite(), -4));
            }
        }
        return shape;
    }

    /** A box around the middle of the block, given by how far it reaches from there: 3 pixels, except to the named directions. */
    private static VoxelShape reach(final Object... reaches) {
        final int[] from = {5, 5, 5};
        final int[] to = {11, 11, 11};
        for (int i = 0; i < reaches.length; i += 2) {
            final Direction direction = (Direction) reaches[i];
            final int far = (Integer) reaches[i + 1];
            final int axis = direction.getAxis().ordinal();
            if (direction.getAxisDirection() == Direction.AxisDirection.POSITIVE) {
                to[axis] = 8 + far;
            } else {
                from[axis] = 8 - far;
            }
        }
        return box(from[0], from[1], from[2], to[0], to[1], to[2]);
    }

    /** The cable for a click on a surface, or null if a loose one belongs there. */
    @Nullable
    static BlockState placed(final BlockPlaceContext context) {
        final Player player = context.getPlayer();
        final Direction mount = player != null && player.isSecondaryUseActive() ? null : mount(context);
        if (mount == null) {
            return null;
        }
        final Level level = context.getLevel();
        final BlockPos pos = context.getClickedPos();
        final BlockState state = StationContent.RELIEF_CABLE.get().defaultBlockState().setValue(MOUNT, mount)
                .setValue(WATERLOGGED, level.getFluidState(pos).getType() == Fluids.WATER);
        return connected(level, pos, state);
    }

    @Nullable
    private static Direction mount(final BlockPlaceContext context) {
        final Level level = context.getLevel();
        final BlockPos pos = context.getClickedPos();
        final Direction behind = context.getClickedFace().getOpposite();
        final BlockState clicked = level.getBlockState(pos.relative(behind));
        if (clicked.getBlock() instanceof ReliefCableBlock) {
            // Goes on where the clicked one goes, or up the next wall.
            final Direction same = clicked.getValue(MOUNT);
            if (holds(level, pos, same)) {
                return same;
            }
            for (final Direction direction : context.getNearestLookingDirections()) {
                if (holds(level, pos, direction)) {
                    return direction;
                }
            }
            return null;
        }
        if (!holds(level, pos, behind)) {
            return null;
        }
        // In a corner, the surface that a cable beside it is on already, so that the two meet.
        for (final Direction side : ALONG[behind.ordinal()]) {
            final BlockState beside = level.getBlockState(pos.relative(side));
            if (beside.getBlock() instanceof ReliefCableBlock) {
                final Direction other = beside.getValue(MOUNT);
                if (other.getAxis() != behind.getAxis() && other.getAxis() != side.getAxis() && holds(level, pos, other)) {
                    return other;
                }
            }
        }
        return behind;
    }

    /** Whether there is a surface on that side. What a cable connects to is none. */
    private static boolean holds(final Level level, final BlockPos pos, final Direction direction) {
        final BlockPos behind = pos.relative(direction);
        final BlockState state = level.getBlockState(behind);
        return state.isFaceSturdy(level, behind, direction.getOpposite(), SupportType.CENTER)
                && !CableNetwork.connects(level, behind, state, direction.getOpposite());
    }

    @Override
    protected BlockState connect(final Level level, final BlockPos pos, final BlockState original) {
        BlockState state = original;
        final Direction[] along = along(state);
        for (int i = 0; i < along.length; i++) {
            final BlockPos neighbour = pos.relative(along[i]);
            if (level.isLoaded(neighbour)) {
                state = state.setValue(RUNS.get(i), run(level, neighbour, level.getBlockState(neighbour), along[i], state.getValue(MOUNT)));
            }
        }
        final Direction away = state.getValue(MOUNT).getOpposite();
        final BlockPos opposite = pos.relative(away);
        if (level.isLoaded(opposite)) {
            final BlockState neighbour = level.getBlockState(opposite);
            // One on a wall is not reached through the air, but along that wall.
            final Direction wall = neighbour.getBlock() instanceof ReliefCableBlock ? neighbour.getValue(MOUNT) : away;
            state = state.setValue(AWAY, wall.getAxis() == away.getAxis() && CableNetwork.connects(level, opposite, neighbour, away.getOpposite()));
            if (wall.getAxis() != away.getAxis()) {
                state = state.setValue(RUNS.get(Arrays.asList(along).indexOf(wall)), Run.CLIMB);
            }
        }
        return state;
    }

    private static Run run(final Level level, final BlockPos pos, final BlockState neighbour, final Direction side, final Direction mount) {
        if (neighbour.getBlock() instanceof ReliefCableBlock) {
            // One on the wall ahead comes down to this surface. With any other, the two meet in the middle.
            final Direction other = neighbour.getValue(MOUNT);
            return other == mount || other == side ? Run.FLAT : Run.STEP;
        }
        return neighbour.getBlock() instanceof CableBlock || CableNetwork.connects(level, pos, neighbour, side.getOpposite()) ? Run.STEP : Run.NONE;
    }

    /** What is opposite of the surface has a say in how the others look, so all are looked at again. */
    @Override
    protected BlockState changed(final BlockState state, final Direction direction, final BlockState neighbour, final Level level, final BlockPos pos,
            final BlockPos neighbourPos) {
        return connect(level, pos, state);
    }

    @Override
    protected BlockState moved(final BlockState original, final UnaryOperator<Direction> way) {
        BlockState state = original.setValue(MOUNT, way.apply(original.getValue(MOUNT)));
        final List<Direction> after = Arrays.asList(along(state));
        for (int i = 0; i < RUNS.size(); i++) {
            state = state.setValue(RUNS.get(after.indexOf(way.apply(along(original)[i]))), original.getValue(RUNS.get(i)));
        }
        return state;
    }

    /** What the cable does in one direction along the surface. */
    public enum Run implements StringRepresentable {
        NONE("none"),
        FLAT("flat"),
        /** Along the surface, and then up to the middle of the block, where loose cables are, and to a station or a chest. */
        STEP("step"),
        /** To the wall there, and then along it, away from the own surface. */
        CLIMB("climb");

        private final String name;

        Run(final String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return this.name;
        }
    }
}
