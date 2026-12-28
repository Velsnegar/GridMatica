package com.github.lunatrius.schematica.wand;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.List;

class WandRulesTest {
    @BeforeAll
    static void setUp() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void onlyBlocksWithAnItemOfTheirOwnCanBeChosen() {
        for (final Block block : List.of(Blocks.STONE, Blocks.OAK_STAIRS, Blocks.TORCH, Blocks.CHEST, Blocks.BEDROCK)) {
            assertTrue(WandRules.canChoose(block), block.toString());
        }
        for (final Block block : List.of(Blocks.AIR, Blocks.WATER, Blocks.OAK_DOOR, Blocks.RED_BED, Blocks.SUNFLOWER, Blocks.WALL_TORCH,
                Blocks.POWDER_SNOW, Blocks.FARMLAND, Blocks.FIRE)) {
            assertFalse(WandRules.canChoose(block), block.toString());
        }
    }

    @Test
    void keepsWhatBothBlocksHaveInCommon() {
        final BlockState stairs = Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST)
                .setValue(BlockStateProperties.HALF, Half.TOP);
        assertEquals(Blocks.BRICK_STAIRS.withPropertiesOf(stairs), WandRules.convert(stairs, Blocks.BRICK_STAIRS));
        final BlockState slab = Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE);
        assertEquals(SlabType.DOUBLE, WandRules.convert(slab, Blocks.STONE_SLAB).getValue(BlockStateProperties.SLAB_TYPE));
        final BlockState log = Blocks.OAK_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
        assertEquals(Direction.Axis.X, WandRules.convert(log, Blocks.BONE_BLOCK).getValue(BlockStateProperties.AXIS));
    }

    @Test
    void doesNotCopySignalsOrGrowth() {
        final BlockState lever = Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.POWERED, true);
        assertFalse(WandRules.convert(lever, Blocks.STONE_BUTTON).getValue(BlockStateProperties.POWERED));
        final BlockState lamp = Blocks.REDSTONE_LAMP.defaultBlockState().setValue(BlockStateProperties.LIT, true);
        assertFalse(WandRules.convert(lamp, Blocks.FURNACE).getValue(BlockStateProperties.LIT));
        final BlockState wheat = Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 7);
        assertEquals(0, WandRules.convert(wheat, Blocks.CARROTS).getValue(BlockStateProperties.AGE_7));
    }

    @Test
    void findsWhatABlockHolds() throws Exception {
        for (final String full : List.of("{Item:{id:\"minecraft:gold_block\",count:1}}", "{bees:[{entity_data:{id:\"minecraft:bee\"}}]}",
                "{Tank:{Fluid:{id:\"minecraft:lava\",amount:5}}}", "{LootTable:\"minecraft:chests/igloo_chest\"}")) {
            assertTrue(WandRules.holdsSomething(TagParser.parseTag(full)), full);
        }
        for (final String empty : List.of("{}", "{Speed:32.0f,Network:{Id:5L}}", "{Item:{}}", "{Item:{id:\"minecraft:air\"}}", "{bees:[]}")) {
            assertFalse(WandRules.holdsSomething(TagParser.parseTag(empty)), empty);
        }
        assertFalse(WandRules.holdsSomething(new CompoundTag()));
    }

    @Test
    void sizeIsOddAndWithinLimits() {
        assertEquals(1, WandItem.validSize(Integer.MIN_VALUE));
        assertEquals(1, WandItem.validSize(1));
        assertEquals(3, WandItem.validSize(3));
        assertEquals(9, WandItem.validSize(9));
        assertEquals(9, WandItem.validSize(Integer.MAX_VALUE));
    }

    @Test
    void knowsOresByName() {
        for (final String ore : List.of("iron_ore", "deepslate_zinc_ore", "ores/tin_ore", "ore")) {
            assertTrue(WandRules.isOreName(ore), ore);
        }
        for (final String other : List.of("core", "spore", "stone", "ore_crusher", "bookstore", "iron_ore_bricks")) {
            assertFalse(WandRules.isOreName(other), other);
        }
    }
}
