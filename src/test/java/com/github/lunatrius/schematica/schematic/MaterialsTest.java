package com.github.lunatrius.schematica.schematic;

import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MaterialsTest {
    @Test
    void liquidsNeedABucketForEachSource() {
        assertEquals(Map.of(Items.WATER_BUCKET, 1), PrintRules.materials(Blocks.WATER.defaultBlockState()));
        assertEquals(Map.of(Items.LAVA_BUCKET, 1), PrintRules.materials(Blocks.LAVA.defaultBlockState()));
        assertEquals(Map.of(), PrintRules.materials(Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 3)));
        assertEquals(Map.of(Items.WATER_BUCKET, 1), PrintRules.items(Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 3)));
    }

    @Test
    void waterInABlockIsCounted() {
        final var fence = Blocks.OAK_FENCE.defaultBlockState();
        assertEquals(Map.of(Items.OAK_FENCE, 1), PrintRules.materials(fence));
        assertEquals(Map.of(Items.OAK_FENCE, 1, Items.WATER_BUCKET, 1), PrintRules.materials(fence.setValue(BlockStateProperties.WATERLOGGED, true)));
    }
}
