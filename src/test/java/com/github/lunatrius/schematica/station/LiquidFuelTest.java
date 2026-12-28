package com.github.lunatrius.schematica.station;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidFuelTest {
    private static final int LIMIT = 30000;

    @Test
    void hotterBurnsLongerUpToTheLimit() {
        assertEquals(20000, LiquidFuel.fromTemperature(1300, LIMIT));
        assertEquals(15384, LiquidFuel.fromTemperature(1000, LIMIT));
        assertEquals(8076, LiquidFuel.fromTemperature(525, LIMIT));
        assertEquals(LIMIT, LiquidFuel.fromTemperature(5000, LIMIT));
        assertEquals(LIMIT, LiquidFuel.fromTemperature(Integer.MAX_VALUE, LIMIT));
        // Not set by its mod, so it counts as lava.
        assertEquals(20000, LiquidFuel.fromTemperature(300, LIMIT));
        assertEquals(20000, LiquidFuel.fromTemperature(0, LIMIT));
        assertEquals(500, LiquidFuel.fromTemperature(300, 500));
    }

    @Test
    void knowsMetalsByTheirTag() {
        assertTrue(isMetal("c", "molten_iron"));
        assertTrue(isMetal("c", "molten_cast_iron"));
        assertFalse(isMetal("c", "molten_glass"));
        assertFalse(isMetal("c", "lava"));
        assertFalse(isMetal("tconstruct", "molten_iron"));
    }

    private static boolean isMetal(final String namespace, final String path) {
        return LiquidFuel.isMetal(TagKey.create(Registries.FLUID, ResourceLocation.fromNamespaceAndPath(namespace, path)));
    }

    @Test
    void findsTheLiquidOfABlock() {
        final BlockState air = Blocks.AIR.defaultBlockState();
        final Map<Item, Integer> stone = Map.of(Items.STONE, 1);
        assertSame(Fluids.WATER, StationRules.liquid(Blocks.WATER.defaultBlockState(), air, Map.of(Items.WATER_BUCKET, 1)));
        assertSame(Fluids.LAVA, StationRules.liquid(Blocks.LAVA.defaultBlockState(), air, Map.of(Items.LAVA_BUCKET, 1)));
        assertNull(StationRules.liquid(Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 3), air, Map.of()));
        assertNull(StationRules.liquid(Blocks.STONE.defaultBlockState(), air, stone));
        final BlockState slab = Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
        assertSame(Fluids.WATER, StationRules.liquid(slab, air, StationRules.cost(slab, air, null)));
        assertNull(StationRules.liquid(slab, Blocks.WATER.defaultBlockState(), StationRules.cost(slab, Blocks.WATER.defaultBlockState(), null)));
        assertEquals(Map.of(Items.OAK_SLAB, 1), StationRules.withoutBucket(StationRules.cost(slab, air, null), Fluids.WATER));
        assertEquals(Map.of(), StationRules.withoutBucket(Map.of(Items.LAVA_BUCKET, 1), Fluids.LAVA));
        assertEquals(stone, StationRules.withoutBucket(stone, Fluids.LAVA));
    }

    @Test
    void knowsWhatIsInABucket() {
        assertSame(Fluids.LAVA, StationRules.liquidIn(Items.LAVA_BUCKET));
        assertNull(StationRules.liquidIn(Items.BUCKET));
        assertNull(StationRules.liquidIn(Items.COD_BUCKET));
        assertNull(StationRules.liquidIn(Items.STONE));
    }
}
