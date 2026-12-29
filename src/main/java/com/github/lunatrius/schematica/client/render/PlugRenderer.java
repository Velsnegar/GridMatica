package com.github.lunatrius.schematica.client.render;

import com.github.lunatrius.schematica.client.gui.Ui;
import com.github.lunatrius.schematica.station.PlugBlock;
import com.github.lunatrius.schematica.station.PlugBlockEntity;
import com.github.lunatrius.schematica.station.PlugView;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.List;

/** The liquid behind the window of a plug, and what it is good for beside the crosshair. */
public final class PlugRenderer implements BlockEntityRenderer<PlugBlockEntity> {
    /** Where the liquid is in the block: from the front to the back, and how far from the edge beside the axis. */
    private static final float FRONT = 7.85F / 16;
    private static final float BACK = 11.75F / 16;
    private static final float BESIDE = 3.55F / 16;
    /** A little liquid can still be seen. */
    private static final float LEAST = 0.12F;

    public PlugRenderer(final BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(final PlugBlockEntity plug, final float partialTick, final PoseStack poses, final MultiBufferSource buffers, final int light, final int overlay) {
        final BlockState state = plug.getBlockState();
        final PlugView view = plug.getView();
        final FluidStack liquid = view.liquid();
        if (!state.getValue(PlugBlock.WINDOW) || liquid.isEmpty()) {
            return;
        }
        final IClientFluidTypeExtensions look = IClientFluidTypeExtensions.of(liquid.getFluid());
        final TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(look.getStillTexture(liquid));
        final int tint = look.getTintColor(liquid);
        final int color = (tint >>> 24) == 0 ? 0xFF000000 | tint : tint;
        final int glow = liquid.getFluidType().getLightLevel(liquid);
        final int brightness = LightTexture.pack(Math.max(LightTexture.block(light), glow), LightTexture.sky(light));

        final Direction front = state.getValue(PlugBlock.FACING);
        final Direction.Axis axis = front.getAxis();
        final boolean positive = front.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        final float[] from = new float[3];
        final float[] to = new float[3];
        for (final Direction.Axis each : Direction.Axis.values()) {
            from[each.ordinal()] = each != axis ? BESIDE : positive ? 1 - BACK : FRONT;
            to[each.ordinal()] = each != axis ? 1 - BESIDE : positive ? 1 - FRONT : BACK;
        }
        to[1] = Mth.lerp(Math.max(LEAST, view.level()), from[1], to[1]);
        final VertexConsumer buffer = buffers.getBuffer(Sheets.translucentCullBlockSheet());
        for (final Direction side : Direction.values()) {
            if (side.getAxis() != axis || side == Direction.UP) {
                face(buffer, poses.last(), side, from, to, sprite, color, brightness);
            }
        }
    }

    /** One side of the box, with the piece of the texture that a whole block would show there. */
    private static void face(final VertexConsumer buffer, final PoseStack.Pose pose, final Direction side, final float[] from, final float[] to,
            final TextureAtlasSprite sprite, final int color, final int light) {
        final int normal = side.getAxis().ordinal();
        final int across = side.getAxis() == Direction.Axis.X ? 2 : 0;
        final int up = side.getAxis() == Direction.Axis.Y ? 2 : 1;
        final boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        // Counterclockwise from outside.
        final boolean turned = positive == (side.getAxis() == Direction.Axis.Z);
        for (int i = 0; i < 4; i++) {
            final int corner = turned ? i : 3 - i;
            final float[] point = new float[3];
            point[normal] = positive ? to[normal] : from[normal];
            point[across] = corner == 1 || corner == 2 ? to[across] : from[across];
            point[up] = corner >= 2 ? to[up] : from[up];
            buffer.addVertex(pose, point[0], point[1], point[2]).setColor(color).setUv(sprite.getU(point[across]), sprite.getV(1 - point[up]))
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, side.getStepX(), side.getStepY(), side.getStepZ());
        }
    }

    public static void onRenderGui(final RenderGuiEvent.Post event) {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.options.hideGui || minecraft.screen != null || minecraft.getDebugOverlay().showDebugScreen()
                || !(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                || !(minecraft.level.getBlockEntity(hit.getBlockPos()) instanceof PlugBlockEntity plug)) {
            return;
        }
        final List<Component> lines = plug.getView().lines();
        final int width = lines.stream().mapToInt(minecraft.font::width).max().orElse(0);
        final int x = event.getGuiGraphics().guiWidth() / 2 + 14;
        final int y = event.getGuiGraphics().guiHeight() / 2 + 8;
        Ui.note(event.getGuiGraphics(), x, y, width + 13, lines.size() * 11 + 6, plug.getView().isUseful() ? 0xFF6EE59A : 0xFFFF7B7B, () -> {
            for (int i = 0; i < lines.size(); i++) {
                event.getGuiGraphics().drawString(minecraft.font, lines.get(i), x + 7, y + 4 + i * 11, 0xFFFFFF);
            }
        });
    }
}
