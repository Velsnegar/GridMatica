package com.github.lunatrius.schematica.client.gui;

import com.github.lunatrius.schematica.client.WandClient;
import com.github.lunatrius.schematica.wand.WandRules;
import com.github.lunatrius.schematica.wand.WandSwap;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Every block the emerald wand can place. Those in the inventory come first. */
public final class WandScreen extends BlockPickerScreen {
    public WandScreen(final Player player, final Block current) {
        super(null, null, current == Blocks.AIR ? Component.translatable("schematica.wand.choose") : Component.translatable("schematica.wand.chooseother", current.getName()),
                WandRules::canChoose, block -> WandSwap.count(player, block.asItem()) > 0 ? 1 : 0, WandClient::choose);
    }
}
