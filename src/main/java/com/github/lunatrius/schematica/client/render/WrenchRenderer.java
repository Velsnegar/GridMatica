package com.github.lunatrius.schematica.client.render;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.station.StationContent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;

import javax.annotation.Nullable;

/** Closes and opens the jaw of the wrench when it is used. Only the drawing knows about it. */
public final class WrenchRenderer extends BlockEntityWithoutLevelRenderer {
    private static final ModelResourceLocation BODY = part("wrench_body");
    private static final ModelResourceLocation JAW = part("wrench_jaw");
    private static final ModelResourceLocation NUT = part("wrench_nut");
    private static final long MILLIS = 350;
    /** How far the jaw goes until the teeth nearly touch, and the axis of the nut. */
    private static final float WAY = 1.4F / 16;
    private static final float NUT_X = 6.125F / 16;
    private static final float NUT_Z = 0.5F;

    private static long usedAt = -MILLIS;
    /** Who holds the wrench that is drawn next. The game asks for the model right before it draws it. */
    @Nullable
    private static LivingEntity holder;

    private WrenchRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static void register(final IEventBus bus) {
        bus.addListener((final ModelEvent.RegisterAdditional event) -> {
            event.register(BODY);
            event.register(JAW);
            event.register(NUT);
        });
        bus.addListener((final ModelEvent.ModifyBakingResult event) ->
                event.getModels().computeIfPresent(ModelResourceLocation.inventory(StationContent.WRENCH.getId()), (id, model) -> new Whole(model)));
        bus.addListener((final RegisterClientExtensionsEvent event) -> event.registerItem(new IClientItemExtensions() {
            @Nullable
            private WrenchRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (this.renderer == null) {
                    this.renderer = new WrenchRenderer();
                }
                return this.renderer;
            }
        }, StationContent.WRENCH.get()));
    }

    private static ModelResourceLocation part(final String name) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(Schematica.MODID, "item/" + name));
    }

    /** For the clicks that select an area, which do not swing the arm. */
    public static void use() {
        usedAt = Util.getMillis();
    }

    /** From 0, open, to 1, closed. */
    private static float closed(final ItemDisplayContext context) {
        if (holder == null || context == ItemDisplayContext.GUI || context == ItemDisplayContext.GROUND || context == ItemDisplayContext.FIXED) {
            return 0;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        float closed = Mth.sin(holder.getAttackAnim(minecraft.getTimer().getGameTimeDeltaPartialTick(true)) * Mth.PI);
        final long since = Util.getMillis() - usedAt;
        if (holder == minecraft.player && since < MILLIS) {
            closed = Math.max(closed, Mth.sin((float) since / MILLIS * Mth.PI));
        }
        return Math.max(0, closed);
    }

    @Override
    public void renderByItem(final ItemStack stack, final ItemDisplayContext context, final PoseStack poses, final MultiBufferSource buffers,
            final int light, final int overlay) {
        final float closed = closed(context);
        draw(BODY, stack, poses, buffers, light, overlay);
        poses.pushPose();
        poses.translate(0, -WAY * closed, 0);
        draw(JAW, stack, poses, buffers, light, overlay);
        poses.popPose();
        poses.pushPose();
        poses.translate(NUT_X, 0, NUT_Z);
        poses.mulPose(Axis.YP.rotationDegrees(180 * closed));
        poses.translate(-NUT_X, 0, -NUT_Z);
        draw(NUT, stack, poses, buffers, light, overlay);
        poses.popPose();
    }

    private static void draw(final ModelResourceLocation part, final ItemStack stack, final PoseStack poses, final MultiBufferSource buffers, final int light, final int overlay) {
        final Minecraft minecraft = Minecraft.getInstance();
        minecraft.getItemRenderer().renderModelLists(minecraft.getModelManager().getModel(part), stack, light, overlay, poses,
                ItemRenderer.getFoilBufferDirect(buffers, Sheets.cutoutBlockSheet(), true, stack.hasFoil()));
    }

    /** The wrench in one piece, with its poses, which hands the drawing over. */
    private static final class Whole extends BakedModelWrapper<BakedModel> {
        private final ItemOverrides overrides = new ItemOverrides() {
            @Override
            public BakedModel resolve(final BakedModel model, final ItemStack stack, @Nullable final ClientLevel level, @Nullable final LivingEntity entity, final int seed) {
                holder = entity;
                return model;
            }
        };

        private Whole(final BakedModel model) {
            super(model);
        }

        @Override
        public boolean isCustomRenderer() {
            return true;
        }

        @Override
        public ItemOverrides getOverrides() {
            return this.overrides;
        }

        @Override
        public BakedModel applyTransform(final ItemDisplayContext context, final PoseStack poses, final boolean leftHand) {
            super.applyTransform(context, poses, leftHand);
            return this;
        }
    }
}
