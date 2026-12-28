package com.github.lunatrius.schematica.client.render;

import com.github.lunatrius.schematica.Perf;
import com.github.lunatrius.schematica.client.ClientSchematic;
import com.github.lunatrius.schematica.client.Placement;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4fStack;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Draws the placed schematics. Other threads build the meshes, so that large schematics do not freeze the game. */
public final class SchematicRenderer {
    /** For copying the surroundings of new meshes and for handing the finished ones to the graphics card. */
    private static final long NANOS_PER_FRAME = 3_000_000;
    private static final int THREADS = Math.clamp(Runtime.getRuntime().availableProcessors() / 4, 1, 4);
    private static final int BUILDS = THREADS * 4;
    private static final ThreadPoolExecutor BUILDERS = builders();

    private static final Map<Placement, Hologram> HOLOGRAMS = new IdentityHashMap<>();
    /** The memory for building meshes that is not in use. */
    private static final Deque<MeshBuild> FREE = new ArrayDeque<>();
    private static final Queue<MeshBuild> FINISHED = new ConcurrentLinkedQueue<>();
    private static int running;
    /** Whether there is nothing to draw, so that perhaps no frame comes to take what the other threads finish. */
    private static volatile boolean idle = true;
    /** Those to draw in this frame, the active one first and then the nearest. */
    private static List<Hologram> drawn = List.of();

    private SchematicRenderer() {}

    private static ThreadPoolExecutor builders() {
        final ThreadPoolExecutor executor = new ThreadPoolExecutor(THREADS, THREADS, 10, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), task -> {
            final Thread thread = new Thread(task, "GridMatica preview");
            thread.setDaemon(true);
            thread.setPriority(Thread.NORM_PRIORITY - 1);
            return thread;
        });
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

    /** Throws all meshes away; they are built again as they come into view. */
    public static void rebuild() {
        HOLOGRAMS.values().forEach(Hologram::rebuild);
    }

    /** After the blocks of one changed. */
    public static void rebuild(final Placement placement) {
        change(placement, Hologram::rebuild);
    }

    public static void move(final Placement placement) {
        change(placement, Hologram::move);
    }

    public static void showLayers(final Placement placement) {
        change(placement, Hologram::showLayers);
    }

    /** One without a hologram gets it with the next frame. */
    private static void change(final Placement placement, final Consumer<Hologram> change) {
        final Hologram hologram = HOLOGRAMS.get(placement);
        if (hologram != null) {
            change.accept(hologram);
        }
    }

    /** Frees everything at once that belongs to schematics that are gone. */
    public static void removeUnloaded() {
        HOLOGRAMS.entrySet().removeIf(entry -> {
            if (ClientSchematic.all().contains(entry.getKey())) {
                return false;
            }
            entry.getValue().clear();
            return true;
        });
        drawn = List.of();
        idle = HOLOGRAMS.values().stream().allMatch(Hologram::isEmpty);
        discardFinished();
    }

    /** What is still being built when a world is left must not keep that world in memory. */
    private static void discardFinished() {
        if (idle) {
            acceptFinished(false, Long.MAX_VALUE);
        }
    }

    /** Not while another thread still builds something; then the next frame does it. */
    private static void freeMemory() {
        if (idle && running == 0 && !FREE.isEmpty()) {
            FREE.forEach(MeshBuild::close);
            FREE.clear();
        }
    }

    public static void onResourcesReloaded() {
        StandIns.forget();
        PreviewEntities.forgetBroken();
        rebuild();
    }

    public static void onWorldBlockChanged(final BlockPos worldPos) {
        HOLOGRAMS.values().forEach(hologram -> hologram.onWorldBlockChanged(worldPos));
    }

    public static void onWorldChunkLoaded(final ChunkAccess chunk) {
        HOLOGRAMS.values().forEach(hologram -> hologram.onWorldChunkLoaded(chunk));
    }

    public static void onRenderStage(final RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            final long preparing = Perf.begin();
            prepare(event);
            Perf.PREPARE.end(preparing);
            if (!drawn.isEmpty()) {
                final long drawing = Perf.begin();
                withCamera(event, () -> {
                    for (int i = 0; i < drawn.size(); i++) {
                        drawn.get(i).drawSolid(event, i + 1);
                    }
                });
                Perf.DRAW_SOLID.end(drawing);
            }
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES && !drawn.isEmpty()) {
            final long drawing = Perf.begin();
            withCamera(event, () -> {
                // What can be seen through comes last where it is nearest.
                for (int i = drawn.size() - 1; i >= 0; i--) {
                    drawn.get(i).drawTranslucent(event, i + 1);
                }
            });
            Perf.DRAW_TRANSLUCENT.end(drawing);
        }
    }

    private static void prepare(final RenderLevelStageEvent event) {
        final ClientLevel level = Minecraft.getInstance().level;
        final long deadline = System.nanoTime() + NANOS_PER_FRAME;
        final List<Placement> placements = ClientSchematic.all();
        acceptFinished(level != null, deadline);
        if (level == null || placements.isEmpty()) {
            drawn = List.of();
            return;
        }
        final Vec3 camera = event.getCamera().getPosition();
        final List<Hologram> all = placements.stream()
                .sorted(Comparator.comparingDouble(placement -> placement == ClientSchematic.get() ? -1 : placement.getBounds().distanceToSqr(camera)))
                .map(placement -> HOLOGRAMS.computeIfAbsent(placement, Hologram::new)).toList();
        boolean complete = true;
        for (final Hologram hologram : all) {
            complete &= hologram.prepare(event, level, deadline);
        }
        for (int i = 0; complete && i < all.size(); i++) {
            complete = all.get(i).prepareRest(level, deadline);
        }
        idle = all.stream().allMatch(Hologram::isEmpty);
        drawn = all.stream().filter(Hologram::isAnythingVisible).toList();
    }

    /** Lets another thread bring the section up to date, if it has to be. Returns false when there is no room or no time for more. */
    static boolean build(final RenderSection section, final ClientLevel level, final PreviewLevel preview, final Placement placement, final long deadline) {
        if (section.building || !section.isDirty()) {
            return true;
        }
        if (running >= BUILDS || System.nanoTime() > deadline) {
            return false;
        }
        final MeshBuild build = FREE.isEmpty() ? new MeshBuild() : FREE.pop();
        if (!build.prepare(section, level, preview, placement, deadline)) {
            build.reset();
            FREE.push(build);
            return false;
        }
        section.blocksDirty = false;
        section.overlayDirty = false;
        section.building = true;
        running++;
        BUILDERS.execute(() -> {
            try {
                build.run();
            } finally {
                FINISHED.add(build);
                if (idle) {
                    Minecraft.getInstance().execute(SchematicRenderer::discardFinished);
                }
            }
        });
        return true;
    }

    private static void acceptFinished(final boolean keep, final long deadline) {
        MeshBuild build;
        while (System.nanoTime() < deadline && (build = FINISHED.poll()) != null) {
            running--;
            build.section.building = false;
            if (keep && !build.section.closed) {
                final long begin = Perf.begin();
                build.section.accept(build);
                Perf.MESH_UPLOAD.end(begin);
            }
            build.reset();
            FREE.push(build);
        }
        freeMemory();
    }

    /** For measurements: how many meshes in view are not up to date yet, or -1 before the next frame. */
    public static int pending() {
        if (HOLOGRAMS.size() != ClientSchematic.all().size() || HOLOGRAMS.values().stream().anyMatch(hologram -> hologram.pending() < 0)) {
            return -1;
        }
        return HOLOGRAMS.values().stream().mapToInt(Hologram::pending).sum();
    }

    public static void withCamera(final RenderLevelStageEvent event, final Runnable draw) {
        final Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.set(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        try {
            draw.run();
        } finally {
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    /** A renderer that stopped in the middle of a vertex would otherwise take the next one that uses the same buffer with it. */
    static void flushAfterFailure(final MultiBufferSource.BufferSource buffers) {
        while (true) {
            try {
                buffers.endBatch();
                return;
            } catch (final IllegalStateException e) {
                // The broken part is out of the way now.
            }
        }
    }
}
