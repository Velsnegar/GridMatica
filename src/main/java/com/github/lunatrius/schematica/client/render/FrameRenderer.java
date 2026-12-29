package com.github.lunatrius.schematica.client.render;

import com.github.lunatrius.schematica.Perf;
import com.github.lunatrius.schematica.station.StationNetwork;
import com.github.lunatrius.schematica.station.StationNetwork.Frame;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** The frame around a building in progress, with the head that puts the blocks in place. Nothing of it is really there. */
public final class FrameRenderer {
    /** The server repeats itself every second. After this long without a word, the print is over or far away. */
    private static final int EXPIRE_TICKS = 60;
    /** The head does not grow as much as the rest, because blocks do not. */
    private static final double MAX_HEAD = 2;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 EAST = new Vec3(1, 0, 0);
    private static final Vec3 SOUTH = new Vec3(0, 0, 1);
    /** A rack has four teeth in each piece, and a gear has eight. */
    private static final double TURN_PER_PIECE = Math.PI;
    /** With faster stations, the head does not follow each single block. */
    private static final int SLOW_TICKS = 5;
    /** How often the feet look for the ground, and how far down. */
    private static final int GROUND_TICKS = 20;
    private static final int GROUND_RANGE = 64;
    private static final Map<BlockPos, Print> PRINTS = new HashMap<>();
    private static int ticks;

    /** Where the middle of the beams is, and how thick they are. */
    private record Shape(double size, double x0, double y0, double z0, double x1, double top, double z1) {
        private static Shape of(final Frame frame) {
            final BlockPos origin = frame.origin();
            final Vec3i blocks = frame.size();
            final double size = Math.clamp(Math.pow(Math.max(blocks.getX(), Math.max(blocks.getY(), blocks.getZ())) / 10.0, 0.65), 1, 6);
            final double beside = 0.25 + 0.5 * size;
            return new Shape(size, origin.getX() - beside, origin.getY(), origin.getZ() - beside,
                    origin.getX() + blocks.getX() + beside, origin.getY() + blocks.getY() + 0.9 + 1.6 * size, origin.getZ() + blocks.getZ() + beside);
        }

        /** What a foot at this place stands on. Around a floating building, as low as the building. */
        private double ground(final double x, final double z) {
            final Level level = Minecraft.getInstance().level;
            if (level == null) {
                return this.y0;
            }
            final BlockPos start = BlockPos.containing(x, this.y0, z);
            final double inside = surface(level, start);
            if (!Double.isNaN(inside)) {
                // On top of what is there, but not higher than leaves room for a leg.
                double result = inside;
                for (BlockPos pos = start.above(); pos.getY() < this.top - 3 * this.size; pos = pos.above()) {
                    final double next = surface(level, pos);
                    if (Double.isNaN(next)) {
                        return result;
                    }
                    result = next;
                }
                return this.y0;
            }
            for (int i = 1; i <= GROUND_RANGE; i++) {
                final double below = surface(level, start.below(i));
                if (!Double.isNaN(below)) {
                    return below;
                }
            }
            return this.y0;
        }

        /** The upper side of a block, or no number if nothing can stand on it. Trees do not count. */
        private static double surface(final Level level, final BlockPos pos) {
            final BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS)) {
                return Double.NaN;
            }
            final VoxelShape shape = state.getCollisionShape(level, pos);
            return shape.isEmpty() ? Double.NaN : pos.getY() + shape.max(Direction.Axis.Y);
        }
    }

    private static final class Print {
        private Frame frame;
        private Shape shape;
        /** Below the four legs: two at the western side, then two at the eastern side, the northern one first. */
        private final double[] ground = new double[4];
        private Vec3 from;
        private Vec3 to;
        private float start;
        private int seen;
        private int moved;
        /** From 0, waiting, to 1, at work, and how far that has turned the gears of the head. */
        private float work;
        private float turn;
        private float lastTurn;

        private void lookForGround() {
            for (int i = 0; i < this.ground.length; i++) {
                this.ground[i] = this.shape.ground(i < 2 ? this.shape.x0 : this.shape.x1, i % 2 == 0 ? this.shape.z0 : this.shape.z1);
            }
        }

        private void tick() {
            if (ticks % GROUND_TICKS == 0) {
                lookForGround();
            }
            this.work += 0.2F * ((ticks - this.moved <= this.frame.ticks() + 10 ? 1 : 0) - this.work);
            this.lastTurn = this.turn;
            this.turn += 0.4F * this.work;
        }

        /** From 0, up, to 1, down on the block. Up while it moves on to the next one. */
        private double press(final float time) {
            final double rest = this.frame.ticks() < SLOW_TICKS ? Math.sin(time * 0.6)
                    : Math.cos(Math.PI * Math.clamp((time - this.start) / this.frame.ticks(), 0, 1));
            return 1 - this.work * (1 - rest * rest);
        }

        /** Where the tip of the head is. */
        private Vec3 head(final float time) {
            return this.from.lerp(this.to, Math.clamp((time - this.start) / Math.max(1, this.frame.ticks()), 0, 1));
        }
    }

    private FrameRenderer() {}

    public static void register(final IEventBus bus) {
        FramePiece.register(bus);
        StationNetwork.frameHandler = FrameRenderer::update;
    }

    private static void update(final Frame frame) {
        if (frame.ticks() < 0) {
            PRINTS.remove(frame.station());
            return;
        }
        final float time = ticks + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        final Vec3 target = Vec3.atBottomCenterOf(frame.head()).add(0, 1, 0);
        Print print = PRINTS.get(frame.station());
        if (print == null || !print.frame.origin().equals(frame.origin())) {
            print = new Print();
            print.from = target;
            print.to = target;
            print.moved = ticks;
            PRINTS.put(frame.station().immutable(), print);
        } else if (!target.equals(print.to)) {
            // It leaves a block when that is in place.
            PrintEffects.strike(print.to, ticks);
            print.from = print.head(time);
            print.to = target;
            print.start = time;
            print.moved = ticks;
        }
        if (print.frame == null || !print.frame.size().equals(frame.size())) {
            print.shape = Shape.of(frame);
            print.frame = frame;
            print.lookForGround();
        }
        print.frame = frame;
        print.seen = ticks;
    }

    public static void onTick() {
        if (!Minecraft.getInstance().isPaused()) {
            ticks++;
            PRINTS.values().removeIf(print -> ticks - print.seen > EXPIRE_TICKS);
            PRINTS.values().forEach(Print::tick);
        }
    }

    public static void clear() {
        PRINTS.clear();
        PrintEffects.clear();
    }

    public static void onRenderStage(final RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || PRINTS.isEmpty()) {
            return;
        }
        final long begin = Perf.begin();
        final float time = ticks + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        SchematicRenderer.withCamera(event, () -> {
            for (final Print print : PRINTS.values()) {
                final Shape shape = print.shape;
                final AABB bounds = new AABB(shape.x0, Math.min(shape.y0, Arrays.stream(print.ground).min().orElseThrow()), shape.z0, shape.x1, shape.top, shape.z1)
                        .inflate(1.5 * shape.size);
                if (event.getFrustum().isVisible(bounds)) {
                    draw(print, print.head(time), time, event.getCamera().getPosition());
                }
            }
        });
        Perf.FRAMES.end(begin);
    }

    private static void draw(final Print print, final Vec3 head, final float time, final Vec3 camera) {
        final Shape shape = print.shape;
        final double size = shape.size;
        final double pixel = size / 16;
        final double x0 = shape.x0;
        final double x1 = shape.x1;
        final double z0 = shape.z0;
        final double z1 = shape.z1;
        final double top = shape.top;
        final double rail = top + 3.2 * pixel;
        final double bridge = rail + 2.4 * pixel;
        final MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        final RenderType type = RenderType.entitySolid(InventoryMenu.BLOCK_ATLAS);
        final FramePiece.Painter painter = new FramePiece.Painter(buffers.getBuffer(type), size, camera);

        for (final double z : new double[] { z0, z1 }) {
            painter.line(FramePiece.BEAM, new Vec3(x0, top, z), new Vec3(x1, top, z), UP);
        }
        painter.line(FramePiece.RAIL, new Vec3(x0, bridge, head.z), new Vec3(x1, bridge, head.z), UP);
        final double bridgePiece = painter.line(FramePiece.RACK, new Vec3(x0, bridge + 2.4 * pixel, head.z), new Vec3(x1, bridge + 2.4 * pixel, head.z), UP);
        for (final double x : new double[] { x0, x1 }) {
            painter.line(FramePiece.BEAM, new Vec3(x, top, z0), new Vec3(x, top, z1), UP);
            final double piece = painter.line(FramePiece.RACK, new Vec3(x, rail, z0), new Vec3(x, rail, z1), UP);
            painter.at(FramePiece.TROLLEY, x, rail, head.z);
            gears(painter, new Vec3(x, rail, head.z), SOUTH, (head.z - z0) / piece, piece);

            // The counterweight outside goes up when the arm goes down.
            final double outwards = x == x0 ? -size : size;
            final double out = x + 0.75 * outwards;
            final double beam = top + 0.45 * size;
            final double high = top - 1.8 * size;
            final int leg = x == x0 ? 0 : 2;
            final double low = Math.min(high, Math.max(shape.y0, Math.max(print.ground[leg], print.ground[leg + 1])) + 0.8 * size);
            final double weight = Math.clamp(shape.y0 + top - head.y - 0.5, low, high);
            painter.line(FramePiece.ARM, new Vec3(x, beam, head.z), new Vec3(out, beam, head.z), UP);
            painter.sized(0.5 * size).gear(new Vec3(out - 0.17 * outwards, beam, head.z), SOUTH, weight / (0.17 * outwards));
            painter.line(FramePiece.ROPE, new Vec3(out, weight + size, head.z), new Vec3(out, beam, head.z), SOUTH);
            painter.at(FramePiece.WEIGHT, out, weight, head.z);
        }

        // Braces in the upper corners, against the wall of air on each side.
        final double highest = Math.max(shape.y0, Arrays.stream(print.ground).max().orElseThrow());
        final double reach = Math.clamp(Math.min(top - highest, Math.min(x1 - x0, z1 - z0)) / 3, 0.8 * size, 4 * size);
        for (int leg = 0; leg < 4; leg++) {
            final double x = leg < 2 ? x0 : x1;
            final double z = leg % 2 == 0 ? z0 : z1;
            painter.at(FramePiece.FOOT, x, print.ground[leg] + 0.01, z);
            painter.line(FramePiece.BEAM, new Vec3(x, print.ground[leg] + 0.1 * size, z), new Vec3(x, top, z), SOUTH);
            painter.at(FramePiece.JOINT, x, top, z);
            final Vec3 low = new Vec3(x, top - reach, z);
            final Vec3 alongX = new Vec3(x + (leg < 2 ? reach : -reach), top, z);
            final Vec3 alongZ = new Vec3(x, top, z + (leg % 2 == 0 ? reach : -reach));
            painter.line(FramePiece.BRACE, low, alongX, SOUTH);
            painter.line(FramePiece.BRACE, low, alongZ, EAST);
            painter.turned(FramePiece.CUFF, low, UP, SOUTH);
            painter.turned(FramePiece.CUFF, alongX, EAST, UP);
            painter.turned(FramePiece.CUFF, alongZ, SOUTH, UP);
        }

        // The carriage runs along the bridge, and the arm goes down to the block.
        final Vec3 carriage = new Vec3(head.x, bridge + 2.4 * pixel, head.z);
        painter.turned(FramePiece.TROLLEY, carriage, UP, EAST);
        gears(painter, carriage, EAST, (head.x - x0) / bridgePiece, bridgePiece);
        final double headSize = Math.min(size, MAX_HEAD);
        final FramePiece.Painter part = painter.sized(headSize);
        final double press = print.press(time);
        final double tip = head.y + 0.1 + 0.08 * headSize * (1 - press);
        part.at(FramePiece.NOZZLE, head.x, tip + 0.1 * headSize * (1 - press), head.z);
        part.at(FramePiece.HEAD, head.x, tip, head.z);
        part.line(FramePiece.ARM, new Vec3(head.x, tip + 0.8 * headSize, head.z), new Vec3(head.x, Math.max(tip + 0.8 * headSize, top + 0.1 * size), head.z), SOUTH);
        final double turn = Mth.lerp(time - (float) Math.floor(time), print.lastTurn, print.turn);
        for (final int side : new int[] { -1, 1 }) {
            part.sized(0.75 * headSize).gear(new Vec3(head.x, tip + 0.5 * headSize, head.z + side * headSize * 5 / 16), SOUTH, turn * side);
        }
        buffers.endBatch(type);
    }

    /** The two gears of something that rides on a rack: as far as it went, so far they have turned. */
    private static void gears(final FramePiece.Painter painter, final Vec3 middle, final Vec3 way, final double pieces, final double piece) {
        for (final int side : new int[] { -1, 1 }) {
            final double ahead = side * 9 * painter.size() / 16;
            painter.gear(middle.add(way.scale(ahead)).add(0, 5.7 * painter.size() / 16, 0), UP.cross(way), (pieces + ahead / piece) * TURN_PER_PIECE);
        }
    }
}
