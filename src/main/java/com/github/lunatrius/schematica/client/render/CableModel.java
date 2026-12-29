package com.github.lunatrius.schematica.client.render;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.station.CableBlock;
import com.github.lunatrius.schematica.station.CableEnd;
import com.github.lunatrius.schematica.station.ReliefCableBlock;
import com.github.lunatrius.schematica.station.ReliefCableBlock.Run;
import com.github.lunatrius.schematica.station.Skin;
import com.github.lunatrius.schematica.station.StationBlock;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;

import javax.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiPredicate;
import java.util.function.Function;

/**
 * Puts the cables together from their pieces. The game could do that as well, with a multipart block state, but it keeps the
 * conditions of all pieces for each of the thousands of states, which takes hundreds of megabytes.
 */
public final class CableModel extends BakedModelWrapper<BakedModel> {
    /** The sides where a cable on a surface ends at a station, a chest or the like, one bit for each. */
    private static final ModelProperty<Integer> DOCKED = new ModelProperty<>();
    private static final int SIDES = Direction.values().length;

    /** By the piece, the skin, the surface and the side. */
    private final BakedModel[][][] pieces;

    private CableModel(final BakedModel[][][] pieces) {
        super(pieces[Piece.CORE.ordinal()][0][0]);
        this.pieces = pieces;
    }

    public static void register(final IEventBus modEventBus) {
        modEventBus.addListener((final ModelEvent.RegisterGeometryLoaders event) -> event.register(
                ResourceLocation.fromNamespaceAndPath(Schematica.MODID, "cable"), (IGeometryLoader<Geometry>) (json, context) -> new Geometry()));
    }

    @Override
    public ModelData getModelData(final BlockAndTintGetter level, final BlockPos pos, final BlockState state, final ModelData data) {
        if (!(state.getBlock() instanceof ReliefCableBlock)) {
            return data;
        }
        int docked = 0;
        for (final Direction side : Direction.values()) {
            if (ReliefCableBlock.run(state, side) == Run.STEP && !(level.getBlockState(pos.relative(side)).getBlock() instanceof CableBlock)) {
                docked |= 1 << side.ordinal();
            }
        }
        return docked == 0 ? data : data.derive().with(DOCKED, docked).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable final BlockState state, @Nullable final Direction side, final RandomSource random) {
        return getQuads(state, side, random, ModelData.EMPTY, null);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable final BlockState state, @Nullable final Direction face, final RandomSource random, final ModelData data,
            @Nullable final RenderType type) {
        final List<BakedQuad> result = new ArrayList<>();
        if (state == null || !(state.getBlock() instanceof CableBlock)) {
            return result;
        }
        final BakedModel[][] skin = new BakedModel[Piece.values().length][];
        for (final Piece piece : Piece.values()) {
            skin[piece.ordinal()] = this.pieces[piece.ordinal()][state.getValue(StationBlock.SKIN).ordinal()];
        }
        final List<BakedModel> parts = new ArrayList<>();
        if (state.getBlock() instanceof ReliefCableBlock) {
            final Direction mount = state.getValue(ReliefCableBlock.MOUNT);
            final Integer docked = data.get(DOCKED);
            parts.add(skin[Piece.RCORE.ordinal()][mount.ordinal()]);
            if (state.getValue(ReliefCableBlock.AWAY)) {
                parts.add(skin[Piece.RUP.ordinal()][mount.ordinal()]);
            }
            for (final Direction side : Direction.values()) {
                final Piece piece = switch (ReliefCableBlock.run(state, side)) {
                    case NONE -> null;
                    case FLAT -> Piece.RSIDE;
                    case STEP -> docked != null && (docked >> side.ordinal() & 1) != 0 ? Piece.RDOCK : Piece.RSTEP;
                    case CLIMB -> Piece.RCLIMB;
                };
                if (piece != null) {
                    parts.add(skin[piece.ordinal()][mount.ordinal() * SIDES + side.ordinal()]);
                }
            }
        } else {
            parts.add(skin[Piece.CORE.ordinal()][0]);
            for (final Direction side : Direction.values()) {
                final CableEnd end = CableBlock.end(state, side);
                if (end != CableEnd.NONE) {
                    parts.add(skin[Piece.SIDE.ordinal()][side.ordinal()]);
                }
                if (end == CableEnd.FLANGE) {
                    parts.add(skin[Piece.FLANGE.ordinal()][side.ordinal()]);
                }
            }
        }
        for (final BakedModel part : parts) {
            result.addAll(part.getQuads(state, face, random, ModelData.EMPTY, type));
        }
        return result;
    }

    /** The models they are made from. Those with an R lie on a surface. */
    private enum Piece {
        CORE, SIDE, FLANGE, RCORE, RUP, RSIDE, RSTEP, RDOCK, RCLIMB;

        private ResourceLocation model(final Skin skin, final boolean rolled) {
            return ResourceLocation.fromNamespaceAndPath(Schematica.MODID, "block/print_cable_" + name().toLowerCase(Locale.ROOT)
                    + (rolled ? "_rolled" : "") + (skin == Skin.FUTURISTIC ? "_futuristic" : ""));
        }

        private boolean isRun() {
            return compareTo(RSIDE) >= 0;
        }
    }

    private static final class Geometry implements IUnbakedGeometry<Geometry> {
        @Override
        public void resolveParents(final Function<ResourceLocation, UnbakedModel> models, final IGeometryBakingContext context) {
            for (final Piece piece : Piece.values()) {
                for (final Skin skin : Skin.values()) {
                    models.apply(piece.model(skin, false)).resolveParents(models);
                    if (piece.isRun()) {
                        models.apply(piece.model(skin, true)).resolveParents(models);
                    }
                }
            }
        }

        @Override
        public BakedModel bake(final IGeometryBakingContext context, final ModelBaker baker, final Function<Material, TextureAtlasSprite> sprites,
                final ModelState state, final ItemOverrides overrides) {
            final BakedModel[][][] pieces = new BakedModel[Piece.values().length][Skin.values().length][];
            for (final Piece piece : Piece.values()) {
                for (final Skin skin : Skin.values()) {
                    pieces[piece.ordinal()][skin.ordinal()] = bake(piece, skin, baker, sprites);
                }
            }
            return new CableModel(pieces);
        }

        /** The models point to the north, and those for a surface lie on the ground. */
        private static BakedModel[] bake(final Piece piece, final Skin skin, final ModelBaker baker, final Function<Material, TextureAtlasSprite> sprites) {
            final BakedModel[] result = new BakedModel[piece.isRun() ? SIDES * SIDES : SIDES];
            for (final Direction direction : Direction.values()) {
                if (!piece.isRun()) {
                    final Direction from = piece == Piece.RCORE || piece == Piece.RUP ? Direction.DOWN : Direction.NORTH;
                    result[direction.ordinal()] = baker.bake(piece.model(skin, false), turn((before, after) -> before != from || after == direction), sprites);
                    continue;
                }
                for (final Direction side : Direction.values()) {
                    if (side.getAxis() == direction.getAxis()) {
                        continue;
                    }
                    // Not all can be reached by turning, so there is a second model that lies on the wall in the east.
                    BlockModelRotation turn = turn((before, after) -> before != Direction.DOWN && before != Direction.NORTH
                            || after == (before == Direction.DOWN ? direction : side));
                    final boolean rolled = turn == null;
                    if (rolled) {
                        turn = turn((before, after) -> before != Direction.EAST && before != Direction.NORTH
                                || after == (before == Direction.EAST ? direction : side));
                    }
                    result[direction.ordinal() * SIDES + side.ordinal()] = baker.bake(piece.model(skin, rolled), turn, sprites);
                }
            }
            return result;
        }

        /** The turn that takes each direction to a right one, or null. */
        @Nullable
        private static BlockModelRotation turn(final BiPredicate<Direction, Direction> right) {
            for (int x = 0; x < 360; x += 90) {
                for (int y = 0; y < 360; y += 90) {
                    final BlockModelRotation rotation = BlockModelRotation.by(x, y);
                    boolean fits = true;
                    for (final Direction direction : Direction.values()) {
                        fits &= right.test(direction, Direction.rotate(rotation.getRotation().getMatrix(), direction));
                    }
                    if (fits) {
                        return rotation;
                    }
                }
            }
            return null;
        }
    }
}
