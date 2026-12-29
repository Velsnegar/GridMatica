package com.github.lunatrius.schematica.create;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.station.Skin;
import com.github.lunatrius.schematica.station.StationBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import com.simibubi.create.content.kinetics.base.OrientedRotatingVisual;
import dev.engine_room.flywheel.api.visualization.VisualizationManager;
import dev.engine_room.flywheel.lib.model.Models;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import java.util.EnumMap;
import java.util.Map;

/** The turning shaft in the front of a hitch, with a gear on it. */
public final class HitchRenderer extends KineticBlockEntityRenderer<HitchBlockEntity> {
    private static final Map<Skin, PartialModel> SHAFTS = new EnumMap<>(Map.of(Skin.INDUSTRIAL, shaft("rotation_hitch_shaft"), Skin.FUTURISTIC, shaft("rotation_hitch_shaft_futuristic")));

    private HitchRenderer(final BlockEntityRendererProvider.Context context) {
        super(context);
    }

    private static PartialModel shaft(final String name) {
        return PartialModel.of(ResourceLocation.fromNamespaceAndPath(Schematica.MODID, "block/" + name));
    }

    private static PartialModel shaft(final BlockState state) {
        return SHAFTS.get(state.getValue(StationBlock.SKIN));
    }

    public static void register(final IEventBus modBus) {
        modBus.addListener((final EntityRenderersEvent.RegisterRenderers event) -> event.registerBlockEntityRenderer(CreateSupport.HITCH_ENTITY.get(), HitchRenderer::new));
        modBus.addListener((final FMLClientSetupEvent event) -> event.enqueueWork(() -> SimpleBlockEntityVisualizer.builder(CreateSupport.HITCH_ENTITY.get())
                .factory((context, hitch, partialTick) -> new OrientedRotatingVisual<>(context, hitch, partialTick, Direction.SOUTH,
                        hitch.getBlockState().getValue(HitchBlock.FACING), Models.partial(shaft(hitch.getBlockState())))).skipVanillaRender(hitch -> true).apply()));
    }

    @Override
    protected void renderSafe(final HitchBlockEntity hitch, final float partialTicks, final PoseStack poses, final MultiBufferSource buffers, final int light, final int overlay) {
        if (!VisualizationManager.supportsVisualization(hitch.getLevel())) {
            final BlockState state = hitch.getBlockState();
            standardKineticRotationTransform(CachedBuffers.partialFacing(shaft(state), state, state.getValue(HitchBlock.FACING)), hitch, light)
                    .renderInto(poses, buffers.getBuffer(RenderType.cutoutMipped()));
        }
    }
}
