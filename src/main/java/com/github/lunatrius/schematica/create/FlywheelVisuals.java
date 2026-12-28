package com.github.lunatrius.schematica.create;

import dev.engine_room.flywheel.api.visualization.VisualizerRegistry;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Only to be used when Flywheel is there. */
public final class FlywheelVisuals {
    private FlywheelVisuals() {}

    public static boolean draws(final BlockEntityType<?> type) {
        return VisualizerRegistry.getVisualizer(type) != null;
    }
}
