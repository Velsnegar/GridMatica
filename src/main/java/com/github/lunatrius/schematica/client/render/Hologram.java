package com.github.lunatrius.schematica.client.render;

import com.github.lunatrius.schematica.client.ClientSchematic;
import com.github.lunatrius.schematica.client.Placement;
import com.github.lunatrius.schematica.config.ClientConfig;
import com.github.lunatrius.schematica.schematic.Schematic;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The meshes of one placed schematic. They are kept until its blocks change. Only used on the client thread. */
final class Hologram {
    /** The sections are only sorted again after the camera went this far. */
    private static final double SORT_DISTANCE = 2;

    private final Placement placement;
    private final Long2ObjectMap<RenderSection> sections = new Long2ObjectOpenHashMap<>();
    /** Those in range, the nearest first. */
    private final List<RenderSection> inRange = new ArrayList<>();
    /** Those in range and in view that have something to draw. */
    private final List<RenderSection> visible = new ArrayList<>();
    private boolean rebuild = true;
    @Nullable
    private ClientLevel builtFor;
    /** The world that the preview is in, as long as the schematic stays where it is. */
    @Nullable
    private PreviewLevel preview;
    private PreviewEntities entities = new PreviewEntities();
    @Nullable
    private Vec3 sortedFrom;
    private double sortedRange;
    private int pending;
    /** Whether the player wants to see it, and is in the right dimension. */
    private boolean shown;

    Hologram(final Placement placement) {
        this.placement = placement;
    }

    /** Throws all meshes away with the next frame; they are built again as they come into view. */
    void rebuild() {
        this.rebuild = true;
    }

    /** Frees the meshes at once, and with them the level that their block entities belong to. */
    void clear() {
        this.sections.values().forEach(RenderSection::close);
        this.sections.clear();
        this.inRange.clear();
        this.visible.clear();
        this.sortedFrom = null;
        this.builtFor = null;
        this.preview = null;
        this.entities = new PreviewEntities();
        this.rebuild = true;
        this.pending = 0;
        this.shown = false;
    }

    boolean isEmpty() {
        return this.sections.isEmpty();
    }

    boolean isShown() {
        return this.shown;
    }

    boolean isAnythingVisible() {
        return this.shown && (!this.visible.isEmpty() || !this.entities.isEmpty());
    }

    /** How many meshes in view are not up to date yet, or -1 before the next frame. */
    int pending() {
        return this.rebuild ? -1 : this.pending;
    }

    /** Brings all meshes up to date after the schematic moved. */
    void move() {
        if (this.preview != null) {
            // The entities follow at once, the blocks as soon as their meshes are built.
            this.preview = new PreviewLevel(this.builtFor, this.placement, this.preview);
            this.entities = new PreviewEntities();
            this.sections.values().forEach(section -> section.move(this.placement.getOrigin()));
            this.sortedFrom = null;
        }
    }

    void showLayers() {
        if (this.preview != null) {
            this.preview.showLayers(this.placement);
            this.sections.values().forEach(section -> section.showLayers(this.placement));
        }
    }

    void onWorldBlockChanged(final BlockPos worldPos) {
        if (this.sections.isEmpty()) {
            return;
        }
        final int localX = worldPos.getX() - this.placement.getOrigin().getX();
        final int localY = worldPos.getY() - this.placement.getOrigin().getY();
        final int localZ = worldPos.getZ() - this.placement.getOrigin().getZ();
        // The neighbours too: their border faces depend on this block.
        changed(localX - 1, localY - 1, localZ - 1, localX + 1, localY + 1, localZ + 1);
    }

    void onWorldChunkLoaded(final ChunkAccess chunk) {
        if (this.sections.isEmpty()) {
            return;
        }
        final int localX = chunk.getPos().getMinBlockX() - this.placement.getOrigin().getX();
        final int localZ = chunk.getPos().getMinBlockZ() - this.placement.getOrigin().getZ();
        // One block further on each side, because border faces depend on the neighbours.
        changed(localX - 1, 0, localZ - 1, localX + 16, this.placement.getSchematic().getHeight() - 1, localZ + 16);
    }

    private void changed(final int minX, final int minY, final int minZ, final int maxX, final int maxY, final int maxZ) {
        for (int x = minX >> 4; x <= maxX >> 4; x++) {
            for (int z = minZ >> 4; z <= maxZ >> 4; z++) {
                for (int y = minY >> 4; y <= maxY >> 4; y++) {
                    final RenderSection section = this.sections.get(SectionPos.asLong(x, y, z));
                    if (section != null) {
                        section.overlayDirty = true;
                    }
                }
            }
        }
    }

    /** Finds out what to draw, and has the meshes built that are missing in view. Returns false if there is more to do there. */
    boolean prepare(final RenderLevelStageEvent event, final ClientLevel level, final long deadline) {
        final boolean here = this.placement.isHere();
        if (this.rebuild || !here || this.builtFor != level) {
            clear();
            if (here) {
                this.rebuild = false;
                this.builtFor = level;
                this.preview = new PreviewLevel(level, this.placement, null);
                createSections();
            }
        }
        this.visible.clear();
        this.pending = 0;
        this.shown = here && this.placement.isVisible();
        if (!this.shown) {
            return true;
        }

        if (this.preview.createWanted(deadline)) {
            this.entities.create(this.preview, deadline);
        }
        sortSections(event.getCamera().getPosition());
        for (final RenderSection section : this.inRange) {
            if (event.getFrustum().isVisible(section.bounds)) {
                if (section.hasSomethingToDraw()) {
                    this.visible.add(section);
                }
                this.pending += section.isDirty() || section.building ? 1 : 0;
                SchematicRenderer.build(section, level, this.preview, this.placement, deadline);
            }
        }
        return this.pending == 0;
    }

    /** Also what is behind the player, so that it is there when they turn around. Returns false when there is no time for more. */
    boolean prepareRest(final ClientLevel level, final long deadline) {
        if (this.shown) {
            for (final RenderSection section : this.inRange) {
                if (!SchematicRenderer.build(section, level, this.preview, this.placement, deadline)) {
                    return false;
                }
            }
        }
        return true;
    }

    private void sortSections(final Vec3 camera) {
        final double range = ClientConfig.RENDER_DISTANCE.get() * 16 + 8;
        if (this.sortedFrom != null && this.sortedRange == range && this.sortedFrom.distanceToSqr(camera) < SORT_DISTANCE * SORT_DISTANCE) {
            return;
        }
        this.sortedFrom = camera;
        this.sortedRange = range;
        this.inRange.clear();
        for (final RenderSection section : this.sections.values()) {
            final double dx = section.origin.getX() + 8 - camera.x;
            final double dy = section.origin.getY() + 8 - camera.y;
            final double dz = section.origin.getZ() + 8 - camera.z;
            if (dx * dx + dz * dz <= range * range) {
                section.distance = dx * dx + dy * dy + dz * dz;
                this.inRange.add(section);
            }
        }
        this.inRange.sort(Comparator.comparingDouble(section -> section.distance));
    }

    private void createSections() {
        final Schematic schematic = this.placement.getSchematic();
        for (int x = 0; x <= schematic.getWidth() - 1 >> 4; x++) {
            for (int y = 0; y <= schematic.getHeight() - 1 >> 4; y++) {
                for (int z = 0; z <= schematic.getLength() - 1 >> 4; z++) {
                    this.sections.put(SectionPos.asLong(x, y, z), new RenderSection(new BlockPos(x << 4, y << 4, z << 4), this.placement));
                }
            }
        }
    }

    void drawSolid(final RenderLevelStageEvent event, final int depth) {
        drawLayer(event, 0, depth);
        drawLayer(event, 1, depth);
        drawLayer(event, 2, depth);
        drawBlockEntities(event);
    }

    void drawTranslucent(final RenderLevelStageEvent event, final int depth) {
        drawLayer(event, 3, depth);
        drawLayer(event, 4, depth);
        drawOverlay(event);
        drawOutline(event);
    }

    /** @param layer the number in {@link MeshBuild#TYPES}
     *  @param depth how far behind, so that holograms in the same place do not flicker */
    private void drawLayer(final RenderLevelStageEvent event, final int layer, final int depth) {
        final RenderType type = MeshBuild.TYPES[layer];
        final Vec3 camera = event.getCamera().getPosition();
        final boolean transparent = ClientConfig.ALPHA_ENABLED.get();
        type.setupRenderState();
        if (transparent) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1, 1, 1, ClientConfig.ALPHA.get().floatValue());
        }
        // Slightly behind, so that real blocks win over the this.preview in the same place.
        RenderSystem.enablePolygonOffset();
        RenderSystem.polygonOffset(depth, depth);

        final ShaderInstance shader = RenderSystem.getShader();
        shader.setDefaultUniforms(VertexFormat.Mode.QUADS, event.getModelViewMatrix(), event.getProjectionMatrix(), Minecraft.getInstance().getWindow());
        shader.apply();
        // Nearest first for solid layers, farthest first for translucent ones.
        final boolean backToFront = type == RenderType.translucent();
        for (int i = 0; i < this.visible.size(); i++) {
            final RenderSection section = this.visible.get(backToFront ? this.visible.size() - 1 - i : i);
            final VertexBuffer buffer = section.layers[layer];
            if (buffer == null) {
                continue;
            }
            if (shader.CHUNK_OFFSET != null) {
                shader.CHUNK_OFFSET.set((float) (section.origin.getX() - camera.x), (float) (section.origin.getY() - camera.y), (float) (section.origin.getZ() - camera.z));
                shader.CHUNK_OFFSET.upload();
            }
            buffer.bind();
            buffer.draw();
        }
        if (shader.CHUNK_OFFSET != null) {
            shader.CHUNK_OFFSET.set(0F, 0F, 0F);
        }
        shader.clear();
        VertexBuffer.unbind();

        RenderSystem.polygonOffset(0, 0);
        RenderSystem.disablePolygonOffset();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        if (transparent) {
            RenderSystem.disableBlend();
        }
        type.clearRenderState();
    }

    private void drawBlockEntities(final RenderLevelStageEvent event) {
        final Vec3 camera = event.getCamera().getPosition();
        final MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        final float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (final RenderSection section : this.visible) {
            // The camera in the space where the block entities were created, in case the schematic has moved since.
            final Vec3 eye = camera.subtract(Vec3.atLowerCornerOf(section.origin.subtract(section.builtOrigin)));
            section.blockEntities.removeIf(blockEntity -> !drawBlockEntity(section, blockEntity, eye, buffers, partialTick));
        }
        if (this.preview != null) {
            this.entities.draw(this.placement, this.preview, camera, Vec3.ZERO, event.getFrustum(), buffers, partialTick);
        }
        buffers.endBatch();
    }

    /** Returns false if the renderer failed or did nothing, so that it is not tried again every frame. */
    private <E extends BlockEntity> boolean drawBlockEntity(final RenderSection section, final E blockEntity, final Vec3 camera,
            final MultiBufferSource.BufferSource buffers, final float partialTick) {
        final BlockEntityRenderer<E> renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(blockEntity);
        if (renderer == null || !renderer.shouldRender(blockEntity, camera)) {
            return true;
        }
        final BlockPos pos = blockEntity.getBlockPos();
        final PoseStack pose = new PoseStack();
        pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
        final BlockState state = blockEntity.getBlockState();
        // What the player sees of all others is their model.
        final boolean alone = state.getRenderShape() == RenderShape.ENTITYBLOCK_ANIMATED;
        try {
            if (!alone || !StandIns.isUnsure(state)) {
                renderer.render(blockEntity, partialTick, pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                return true;
            }
            final boolean[] drawn = new boolean[1];
            renderer.render(blockEntity, partialTick, pose, type -> {
                drawn[0] = true;
                return buffers.getBuffer(type);
            }, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            if (!StandIns.watch(state, drawn[0])) {
                return true;
            }
        } catch (final RuntimeException | LinkageError e) {
            SchematicRenderer.flushAfterFailure(buffers);
            if (!StandIns.fallBack(state, "its renderer failed", e)) {
                return false;
            }
        }
        // All of its kind get a cube.
        this.sections.values().stream().filter(other -> other.blockEntities.stream().anyMatch(one -> one.getBlockState() == state)).forEach(other -> other.blocksDirty = true);
        section.blocksDirty = true;
        return false;
    }

    private void drawOverlay(final RenderLevelStageEvent event) {
        final Vec3 camera = event.getCamera().getPosition();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        final ShaderInstance shader = GameRenderer.getPositionColorShader();
        shader.setDefaultUniforms(VertexFormat.Mode.QUADS, event.getModelViewMatrix(), event.getProjectionMatrix(), Minecraft.getInstance().getWindow());
        shader.apply();
        final Matrix4f matrix = new Matrix4f();
        for (int i = this.visible.size() - 1; i >= 0; i--) {
            final RenderSection section = this.visible.get(i);
            if (section.overlay == null) {
                continue;
            }
            if (shader.MODEL_VIEW_MATRIX != null) {
                matrix.set(event.getModelViewMatrix()).translate(
                        (float) (section.origin.getX() - camera.x), (float) (section.origin.getY() - camera.y), (float) (section.origin.getZ() - camera.z));
                shader.MODEL_VIEW_MATRIX.set(matrix);
                shader.MODEL_VIEW_MATRIX.upload();
            }
            section.overlay.bind();
            section.overlay.draw();
        }
        shader.clear();
        VertexBuffer.unbind();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    private void drawOutline(final RenderLevelStageEvent event) {
        final boolean active = ClientSchematic.get() == this.placement;
        final Vec3 camera = event.getCamera().getPosition();
        final MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        final AABB box = this.placement.getBounds().inflate(ClientConfig.BLOCK_DELTA.get()).move(camera.reverse());
        if (active) {
            LevelRenderer.renderLineBox(new PoseStack(), buffers.getBuffer(RenderType.lines()), box, 0.75F, 0, 0.75F, 0.5F);
        } else {
            LevelRenderer.renderLineBox(new PoseStack(), buffers.getBuffer(RenderType.lines()), box, 0.5F, 0.55F, 0.6F, 0.35F);
        }
        buffers.endBatch(RenderType.lines());
    }
}
