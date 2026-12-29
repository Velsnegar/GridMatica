package com.github.lunatrius.schematica.station;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

import java.util.List;
import java.util.Map;

/** Fixes the cable to the clicked surface. Without one, or with a sneaking player, it is a loose cable. */
public class CableItem extends BlockItem {
    public CableItem(final Properties properties) {
        super(StationContent.CABLE.get(), properties);
    }

    @Nullable
    @Override
    protected BlockState getPlacementState(final BlockPlaceContext context) {
        final BlockState relief = ReliefCableBlock.placed(context);
        return relief != null && canPlace(context, relief) ? relief : super.getPlacementState(context);
    }

    @Override
    public void registerBlocks(final Map<Block, Item> blocks, final Item item) {
        super.registerBlocks(blocks, item);
        blocks.put(StationContent.RELIEF_CABLE.get(), item);
    }

    @Override
    public void appendHoverText(final ItemStack stack, final TooltipContext context, final List<Component> tooltip, final TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
    }
}
