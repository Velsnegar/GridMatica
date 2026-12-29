package com.github.lunatrius.schematica.client.render;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.station.Skin;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** What the structure of the printer is made of. Each piece is a model of its own, drawn in any place and direction. */
enum FramePiece {
    // These are one block long and repeated upwards.
    BEAM, BRACE, RAIL, RACK, ARM, ROPE,
    JOINT, CUFF, FOOT, TROLLEY, GEAR, HEAD, NOZZLE, WEIGHT;

    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 SOUTH = new Vec3(0, 0, 1);
    /** Longer beams get longer pieces instead of more. */
    private static final int MAX_PIECES = 32;
    /** As bright as the sky allows, and never quite dark. */
    private static final int LIGHT = LightTexture.pack(9, 15);
    /** From here on, the teeth of a rack are smaller than a pixel of the screen. */
    private static final int TEETH_RANGE = 48;
    /** Place, texture and direction of a corner. */
    private static final int STRIDE = 8;

    /** By the skin, from the model once it is needed. */
    private final float[][] corners = new float[Skin.values().length][];
    /** The faces from here on glow. */
    private final int[] glowing = new int[Skin.values().length];

    static void register(final IEventBus bus) {
        bus.addListener((final ModelEvent.RegisterAdditional event) -> {
            for (final FramePiece piece : values()) {
                for (final Skin skin : Skin.values()) {
                    event.register(piece.model(skin));
                }
            }
        });
        bus.addListener((final ModelEvent.BakingCompleted event) -> {
            for (final FramePiece piece : values()) {
                Arrays.fill(piece.corners, null);
            }
        });
    }

    private ModelResourceLocation model(final Skin skin) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(Schematica.MODID,
                "block/print_frame_" + name().toLowerCase(Locale.ROOT) + "_" + skin.getSerializedName()));
    }

    private float[] corners(final Skin skin) {
        float[] result = this.corners[skin.ordinal()];
        if (result == null) {
            final BakedModel model = Minecraft.getInstance().getModelManager().getModel(model(skin));
            final List<BakedQuad> all = model.getQuads(null, null, RandomSource.create(0), ModelData.EMPTY, null).stream()
                    .filter(quad -> ordinal() > ROPE.ordinal() || !isEnd(quad.getVertices())).toList();
            final List<BakedQuad> dark = all.stream().filter(quad -> !glows(quad, skin)).toList();
            final List<BakedQuad> bright = all.stream().filter(quad -> glows(quad, skin)).toList();
            result = new float[all.size() * 4 * STRIDE];
            int at = 0;
            for (final List<BakedQuad> quads : List.of(dark, bright)) {
                for (final BakedQuad quad : quads) {
                    final int[] data = quad.getVertices();
                    for (int i = 0; i < 4; i++) {
                        final int from = i * data.length / 4;
                        for (int k = 0; k < 3; k++) {
                            result[at + k] = Float.intBitsToFloat(data[from + k]);
                            result[at + 5 + k] = (byte) (data[from + 7] >> 8 * k) / 127F;
                        }
                        result[at + 3] = Float.intBitsToFloat(data[from + 4]);
                        result[at + 4] = Float.intBitsToFloat(data[from + 5]);
                        at += STRIDE;
                    }
                }
            }
            this.glowing[skin.ordinal()] = dark.size() * 4 * STRIDE;
            this.corners[skin.ordinal()] = result;
        }
        return result;
    }

    private static boolean glows(final BakedQuad quad, final Skin skin) {
        return skin == Skin.FUTURISTIC && quad.getSprite().contents().name().getPath().contains("_line_");
    }

    /** Whether the face is where the next piece begins. */
    private static boolean isEnd(final int[] data) {
        final float y = Float.intBitsToFloat(data[1]);
        for (int i = 1; i < 4; i++) {
            if (Math.abs(Float.intBitsToFloat(data[i * data.length / 4 + 1]) - y) > 1e-4F) {
                return false;
            }
        }
        return y < 1e-4F || y > 1 - 1e-4F;
    }

    /** Draws pieces of one look, seen from one place. */
    record Painter(VertexConsumer out, Skin skin, Vec3 camera) {
        void at(final FramePiece piece, final double x, final double y, final double z) {
            draw(piece, new Vec3(x, y, z), UP, SOUTH, 1, 1);
        }

        /** With its upper side towards one direction, and its southern side towards another. */
        void turned(final FramePiece piece, final Vec3 at, final Vec3 up, final Vec3 south, final double size) {
            draw(piece, at, up, south, size, size);
        }

        /** Repeated from one place to another. Returns how long each piece is. */
        double line(final FramePiece piece, final Vec3 from, final Vec3 to, final Vec3 south) {
            final Vec3 way = to.subtract(from);
            final double length = way.length();
            final int pieces = Math.clamp((int) Math.round(length), 1, MAX_PIECES);
            final Vec3 along = way.normalize();
            for (int i = 0; i < pieces && length > 0.01; i++) {
                draw(piece, from.add(way.scale((double) i / pieces)), along, south, 1, length / pieces);
            }
            return length / pieces;
        }

        /** A gear that turns around an axis. Without an angle, one of its teeth points up. */
        void gear(final Vec3 at, final Vec3 axis, final double angle, final double size) {
            final Vec3 side = axis.cross(UP);
            final double cos = Math.cos(angle);
            final double sin = Math.sin(angle);
            draw(GEAR, at, UP.scale(cos).add(side.scale(sin)), side.scale(cos).subtract(UP.scale(sin)), size, size);
        }

        private void draw(final FramePiece piece, final Vec3 at, final Vec3 up, final Vec3 south, final double size, final double length) {
            final Vec3 east = up.cross(south);
            final float x = (float) (at.x - this.camera.x);
            final float y = (float) (at.y - this.camera.y);
            final float z = (float) (at.z - this.camera.z);
            if (piece == RACK && x * x + y * y + z * z > TEETH_RANGE * TEETH_RANGE) {
                return;
            }
            final float ex = (float) east.x;
            final float ey = (float) east.y;
            final float ez = (float) east.z;
            final float ux = (float) up.x;
            final float uy = (float) up.y;
            final float uz = (float) up.z;
            final float sx = (float) south.x;
            final float sy = (float) south.y;
            final float sz = (float) south.z;
            final float[] corners = piece.corners(this.skin);
            final int glowing = piece.glowing[this.skin.ordinal()];
            for (int face = 0; face < corners.length; face += 4 * STRIDE) {
                final float na = corners[face + 5];
                final float nb = corners[face + 6];
                final float nc = corners[face + 7];
                final float nx = na * ex + nb * ux + nc * sx;
                final float ny = na * ey + nb * uy + nc * sy;
                final float nz = na * ez + nb * uz + nc * sz;
                for (int i = face; i < face + 4 * STRIDE; i += STRIDE) {
                    final float a = corners[i] * (float) size;
                    final float b = corners[i + 1] * (float) length;
                    final float c = corners[i + 2] * (float) size;
                    final float px = x + a * ex + b * ux + c * sx;
                    final float py = y + a * ey + b * uy + c * sy;
                    final float pz = z + a * ez + b * uz + c * sz;
                    if (i == face && px * nx + py * ny + pz * nz > 0) {
                        break; // it is seen from behind, which is about half of them
                    }
                    this.out.addVertex(px, py, pz, -1, corners[i + 3], corners[i + 4], OverlayTexture.NO_OVERLAY,
                            i < glowing ? LIGHT : LightTexture.FULL_BRIGHT, nx, ny, nz);
                }
            }
        }
    }
}
