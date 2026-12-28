package com.github.lunatrius.schematica.client.render;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.create.FlywheelVisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.model.data.ModelData;

import com.mojang.blaze3d.vertex.VertexConsumer;

import org.jetbrains.annotations.Nullable;

/** Blocks that cannot be drawn as they are. A cube takes their place, so that they are not missed. */
final class StandIns {
    /** How many frames a renderer may draw nothing at all. */
    private static final int PATIENCE = 20;

    private static final Set<BlockState> NEEDED = ConcurrentHashMap.newKeySet();
    private static final Set<Block> LOGGED = ConcurrentHashMap.newKeySet();
    /** Whether the model has anything to show. */
    private static final Map<BlockState, Boolean> HAS_QUADS = new ConcurrentHashMap<>();
    /** How often the renderer drew nothing, or -1 for those that were seen. Only on the client thread. */
    private static final Map<BlockState, Integer> UNSEEN = new IdentityHashMap<>();

    private StandIns() {}

    static void forget() {
        NEEDED.clear();
        LOGGED.clear();
        HAS_QUADS.clear();
        UNSEEN.clear();
    }

    static boolean isNeeded(final BlockState state) {
        return NEEDED.contains(state);
    }

    static void need(final BlockState state, final String reason, @Nullable final Throwable error) {
        NEEDED.add(state);
        log(state, reason, error);
    }

    static void log(final BlockState state, final String reason, @Nullable final Throwable error) {
        if (LOGGED.add(state.getBlock())) {
            Schematica.LOGGER.warn("Cannot preview {}: {}", state, reason, error);
        }
    }

    /** Whether there is something to see without a renderer. */
    static boolean isModelEnough(final BlockState state) {
        return state.getRenderShape() == RenderShape.MODEL && HAS_QUADS.computeIfAbsent(state, StandIns::hasQuads);
    }

    private static boolean hasQuads(final BlockState state) {
        final BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        final RandomSource random = RandomSource.create(42);
        for (final RenderType type : model.getRenderTypes(state, random, ModelData.EMPTY)) {
            for (final Direction side : Direction.values()) {
                if (!model.getQuads(state, side, random, ModelData.EMPTY, type).isEmpty()) {
                    return true;
                }
            }
            if (!model.getQuads(state, null, random, ModelData.EMPTY, type).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /**
     * For a block entity without a renderer. Most have none because there is nothing to draw, but some leave it all to
     * Flywheel, which only knows the world of the game.
     */
    static void checkWithoutRenderer(final BlockEntity blockEntity) {
        final BlockState state = blockEntity.getBlockState();
        if (!isNeeded(state) && ModList.get().isLoaded("flywheel") && FlywheelVisuals.draws(blockEntity.getType())) {
            fallBack(state, "only Flywheel can draw it", null);
        }
    }

    /** When a renderer cannot do its work. Returns true if the block needs a cube. */
    static boolean fallBack(final BlockState state, final String reason, @Nullable final Throwable error) {
        if (isModelEnough(state)) {
            log(state, reason + ", only the model is shown", error);
            return false;
        }
        if (state.getRenderShape() == RenderShape.INVISIBLE) {
            log(state, reason, error);
            return false;
        }
        need(state, reason, error);
        return true;
    }

    /** Whether it is still worth watching if the renderer draws something. */
    static boolean isUnsure(final BlockState state) {
        return UNSEEN.getOrDefault(state, 0) >= 0;
    }

    /** Returns true if the block needs a cube from now on. */
    static boolean watch(final BlockState state, final boolean drawn) {
        final int times = drawn ? -1 : UNSEEN.getOrDefault(state, 0) + 1;
        UNSEEN.put(state, times);
        if (times < PATIENCE) {
            return false;
        }
        UNSEEN.put(state, -1);
        need(state, "its renderer draws nothing", null);
        return true;
    }

    /** A cube with the picture that the block's particles have. */
    static void addCube(final VertexConsumer out, final BlockState state, final MeshView view, final BlockPos pos, final float x, final float y, final float z) {
        final TextureAtlasSprite sprite = Minecraft.getInstance().getBlockRenderer().getBlockModel(state).getParticleIcon(ModelData.EMPTY);
        for (final Direction side : Direction.values()) {
            final BlockPos next = pos.relative(side);
            if (view.getBlockState(next).isSolidRender(view, next)) {
                continue;
            }
            final int shade = (int) (view.getShade(side, true) * 255);
            // Two directions along the face, so that the corners go round it as seen from outside.
            final Direction.Axis axis = side.getAxis();
            final boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            for (int corner = 0; corner < 4; corner++) {
                final int turn = positive ? corner : 3 - corner;
                final float a = turn == 1 || turn == 2 ? 1 : 0;
                final float b = turn >= 2 ? 1 : 0;
                final float depth = positive ? 1 : 0;
                switch (axis) {
                    case X -> out.addVertex(x + depth, y + a, z + b);
                    case Y -> out.addVertex(x + b, y + depth, z + a);
                    case Z -> out.addVertex(x + a, y + b, z + depth);
                }
                out.setColor(shade, shade, shade, 255);
                final float u = axis == Direction.Axis.Z ? a : b;
                final float v = axis == Direction.Axis.Z ? b : a;
                out.setUv(sprite.getU(u), sprite.getV(1 - v)).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                        .setNormal(side.getStepX(), side.getStepY(), side.getStepZ());
            }
        }
    }
}
