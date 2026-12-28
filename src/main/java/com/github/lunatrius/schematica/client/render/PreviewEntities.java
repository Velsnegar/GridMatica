package com.github.lunatrius.schematica.client.render;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.client.Placement;
import com.github.lunatrius.schematica.config.ClientConfig;
import com.github.lunatrius.schematica.schematic.EntityPlacement;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

/** The entities of a placed schematic, such as item frames, paintings, armour stands and carts. They do not move. */
final class PreviewEntities {
    /** So that they are tried and logged only once. */
    private static final Set<EntityType<?>> BROKEN = new HashSet<>();

    private final List<Entity> entities = new ArrayList<>();
    /** Those that cannot be drawn. A box shows where they are. */
    private final List<Entity> broken = new ArrayList<>();
    /** How many of the schematic were looked at. */
    private int next;

    static void forgetBroken() {
        BROKEN.clear();
    }

    /** Makes those that are still missing, as long as there is time. */
    void create(final PreviewLevel preview, final long deadline) {
        final List<CompoundTag> tags = preview.getSchematic().getEntities();
        while (this.next < tags.size() && System.nanoTime() < deadline) {
            final CompoundTag tag = tags.get(this.next++);
            try {
                if (!EntityPlacement.isLeftOut(tag)) {
                    EntityPlacement.create(tag.copy(), preview, preview.getOrigin()).ifPresent(entity -> (BROKEN.contains(entity.getType()) ? this.broken : this.entities).add(entity));
                }
            } catch (final RuntimeException | LinkageError e) {
                Schematica.LOGGER.warn("Cannot preview the entity {}", tag.getString("id"), e);
            }
        }
    }

    boolean isEmpty() {
        return this.entities.isEmpty() && this.broken.isEmpty();
    }

    /** @param camera in the space where the entities were made */
    void draw(final Placement placement, final PreviewLevel preview, final Vec3 camera, final Vec3 moved, final Frustum frustum,
            final MultiBufferSource.BufferSource buffers, final float partialTick) {
        final EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        final double range = ClientConfig.RENDER_DISTANCE.get() * 16;
        dispatcher.setRenderShadow(false);
        try {
            for (int i = 0; i < this.entities.size(); i++) {
                final Entity entity = this.entities.get(i);
                if (!isShown(entity, placement, preview, camera, moved, frustum, range)) {
                    continue;
                }
                final PoseStack pose = new PoseStack();
                try {
                    dispatcher.render(entity, entity.getX() - camera.x, entity.getY() - camera.y, entity.getZ() - camera.z, entity.getYRot(), partialTick, pose, buffers,
                            LightTexture.FULL_BRIGHT);
                } catch (final RuntimeException | LinkageError e) {
                    SchematicRenderer.flushAfterFailure(buffers);
                    if (BROKEN.add(entity.getType())) {
                        Schematica.LOGGER.warn("Cannot preview the entity {}", entity.getType(), e);
                    }
                    this.entities.remove(i--);
                    this.broken.add(entity);
                }
            }
        } finally {
            dispatcher.setRenderShadow(true);
        }
        for (final Entity entity : this.broken) {
            if (isShown(entity, placement, preview, camera, moved, frustum, range)) {
                LevelRenderer.renderLineBox(new PoseStack(), buffers.getBuffer(RenderType.lines()), entity.getBoundingBox().move(camera.reverse()), 1, 0.4F, 1, 1);
            }
        }
    }

    private static boolean isShown(final Entity entity, final Placement placement, final PreviewLevel preview, final Vec3 camera, final Vec3 moved,
            final Frustum frustum, final double range) {
        final BlockPos local = entity.blockPosition().subtract(preview.getOrigin());
        final double dx = entity.getX() - camera.x;
        final double dz = entity.getZ() - camera.z;
        return dx * dx + dz * dz < range * range && placement.showsLayer(local.getY()) && entity.shouldRender(camera.x, camera.y, camera.z)
                && frustum.isVisible(entity.getBoundingBoxForCulling().inflate(0.5).move(moved));
    }
}
