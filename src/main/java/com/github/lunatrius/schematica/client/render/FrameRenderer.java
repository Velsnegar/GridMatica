package com.github.lunatrius.schematica.client.render;

import com.github.lunatrius.schematica.Perf;
import com.github.lunatrius.schematica.station.StationNetwork;
import com.github.lunatrius.schematica.station.StationNetwork.Frame;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.HashMap;
import java.util.Map;

/** The frame around a building in progress, with the head that puts the blocks in place. Nothing of it is really there. */
public final class FrameRenderer {
    /** The server repeats itself every second. After this long without a word, the print is over or far away. */
    private static final int EXPIRE_TICKS = 60;
    private static final double PIXEL = 1 / 16.0;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 EAST = new Vec3(1, 0, 0);
    private static final Vec3 SOUTH = new Vec3(0, 0, 1);
    /** A rack has four teeth in each piece, and a gear has eight. */
    private static final double TURN_PER_PIECE = Math.PI;
    /** With faster stations, the head does not follow each single block. */
    private static final int SLOW_TICKS = 5;
    private static final Map<BlockPos, Print> PRINTS = new HashMap<>();
    private static int ticks;

    private static final class Print {
        private Frame frame;
        private Vec3 from;
        private Vec3 to;
        private float start;
        private int seen;
        private int moved;
        /** From 0, waiting, to 1, at work, and how far that has turned the gears of the head. */
        private float work;
        private float turn;
        private float lastTurn;

        private void tick() {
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
            print.from = print.head(time);
            print.to = target;
            print.start = time;
            print.moved = ticks;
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
    }

    public static void onRenderStage(final RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || PRINTS.isEmpty()) {
            return;
        }
        final long begin = Perf.begin();
        final float time = ticks + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        SchematicRenderer.withCamera(event, () -> {
            for (final Print print : PRINTS.values()) {
                final Frame frame = print.frame;
                final AABB bounds = AABB.encapsulatingFullBlocks(frame.origin(), frame.origin().offset(frame.size())).inflate(2, 4, 2);
                if (event.getFrustum().isVisible(bounds)) {
                    draw(print, print.head(time), time, event.getCamera().getPosition());
                }
            }
        });
        Perf.FRAMES.end(begin);
    }

    private static void draw(final Print print, final Vec3 head, final float time, final Vec3 camera) {
        final Frame frame = print.frame;
        final MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        final RenderType type = RenderType.entitySolid(InventoryMenu.BLOCK_ATLAS);
        final FramePiece.Painter painter = new FramePiece.Painter(buffers.getBuffer(type), frame.skin(), camera);
        final double x0 = frame.origin().getX() - 0.75;
        final double y0 = frame.origin().getY();
        final double z0 = frame.origin().getZ() - 0.75;
        final double x1 = frame.origin().getX() + frame.size().getX() + 0.75;
        final double z1 = frame.origin().getZ() + frame.size().getZ() + 0.75;
        final double top = y0 + frame.size().getY() + 2.5;
        final double rail = top + 3.2 * PIXEL;
        final double bridge = rail + 2.4 * PIXEL;
        final double turn = Mth.lerp(time - (float) Math.floor(time), print.lastTurn, print.turn);

        for (final double z : new double[] { z0, z1 }) {
            painter.line(FramePiece.BEAM, new Vec3(x0, top, z), new Vec3(x1, top, z), UP);
        }
        painter.line(FramePiece.RAIL, new Vec3(x0, bridge, head.z), new Vec3(x1, bridge, head.z), UP);
        final double bridgePiece = painter.line(FramePiece.RACK, new Vec3(x0, bridge + 2.4 * PIXEL, head.z), new Vec3(x1, bridge + 2.4 * PIXEL, head.z), UP);
        for (final double x : new double[] { x0, x1 }) {
            painter.line(FramePiece.BEAM, new Vec3(x, top, z0), new Vec3(x, top, z1), UP);
            final double piece = painter.line(FramePiece.RACK, new Vec3(x, rail, z0), new Vec3(x, rail, z1), UP);
            painter.at(FramePiece.TROLLEY, x, rail, head.z);
            gears(painter, new Vec3(x, rail, head.z), SOUTH, (head.z - z0) / piece, piece);

            // The counterweight outside goes up when the arm goes down.
            final double out = x + (x == x0 ? -0.75 : 0.75);
            final double weight = Math.clamp(y0 + top - head.y - 0.5, y0 + 0.8, Math.max(y0 + 0.8, top - 1.8));
            painter.line(FramePiece.ARM, new Vec3(x, top + 0.45, head.z), new Vec3(out, top + 0.45, head.z), UP);
            painter.gear(new Vec3(out + (x == x0 ? 0.17 : -0.17), top + 0.45, head.z), SOUTH, (x == x0 ? -1 : 1) * weight / 0.17, 0.5);
            painter.line(FramePiece.ROPE, new Vec3(out, weight + 1, head.z), new Vec3(out, top + 0.45, head.z), SOUTH);
            painter.at(FramePiece.WEIGHT, out, weight, head.z);
        }

        // Braces in the upper corners, against the wall of air on each side and flat on top.
        final double reach = Math.clamp(Math.min(top - y0, Math.min(x1 - x0, z1 - z0)) / 3, 0.8, 4);
        for (final double x : new double[] { x0, x1 }) {
            final double inX = x + (x == x0 ? reach : -reach);
            for (final double z : new double[] { z0, z1 }) {
                final double inZ = z + (z == z0 ? reach : -reach);
                painter.at(FramePiece.FOOT, x, y0 + 0.01, z);
                painter.line(FramePiece.BEAM, new Vec3(x, y0 + 0.1, z), new Vec3(x, top, z), SOUTH);
                painter.at(FramePiece.JOINT, x, top, z);
                final Vec3 low = new Vec3(x, top - reach, z);
                final Vec3 alongX = new Vec3(inX, top, z);
                final Vec3 alongZ = new Vec3(x, top, inZ);
                painter.line(FramePiece.BRACE, low, alongX, SOUTH);
                painter.line(FramePiece.BRACE, low, alongZ, EAST);
                painter.line(FramePiece.BRACE, alongX, alongZ, UP);
                painter.turned(FramePiece.CUFF, low, UP, SOUTH, 1);
                painter.turned(FramePiece.CUFF, alongX, EAST, UP, 1);
                painter.turned(FramePiece.CUFF, alongZ, SOUTH, UP, 1);
            }
        }

        // The carriage runs along the bridge, and the arm goes down to the block.
        final Vec3 carriage = new Vec3(head.x, bridge + 2.4 * PIXEL, head.z);
        painter.turned(FramePiece.TROLLEY, carriage, UP, EAST, 1);
        gears(painter, carriage, EAST, (head.x - x0) / bridgePiece, bridgePiece);
        final double press = print.press(time);
        final double tip = head.y + 0.1 + 0.08 * (1 - press);
        painter.at(FramePiece.NOZZLE, head.x, tip + 0.1 * (1 - press), head.z);
        painter.at(FramePiece.HEAD, head.x, tip, head.z);
        painter.line(FramePiece.ARM, new Vec3(head.x, tip + 0.8, head.z), new Vec3(head.x, Math.max(tip + 0.8, top + 0.1), head.z), SOUTH);
        for (final int side : new int[] { -1, 1 }) {
            painter.gear(new Vec3(head.x, tip + 0.5, head.z + side * 5 * PIXEL), SOUTH, turn * side, 0.75);
        }
        buffers.endBatch(type);
    }

    /** The two gears of something that rides on a rack: as far as it went, so far they have turned. */
    private static void gears(final FramePiece.Painter painter, final Vec3 middle, final Vec3 way, final double pieces, final double piece) {
        for (final int side : new int[] { -1, 1 }) {
            final double ahead = side * 9 * PIXEL;
            painter.gear(middle.add(way.scale(ahead)).add(0, 5.7 * PIXEL, 0), UP.cross(way), (pieces + ahead / piece) * TURN_PER_PIECE, 1);
        }
    }
}
