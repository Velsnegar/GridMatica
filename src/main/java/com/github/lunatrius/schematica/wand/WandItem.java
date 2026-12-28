package com.github.lunatrius.schematica.wand;

import com.github.lunatrius.schematica.config.ServerConfig;
import com.github.lunatrius.schematica.station.StationContent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.Tags;

import java.util.List;

/** Exchanges blocks for the one it remembers. The server does the work, see {@link WandSwap}. */
public class WandItem extends Item {
    public static final int DURABILITY = 1561;
    public static final int MAX_SIZE = 9;

    public WandItem(final Properties properties) {
        super(properties);
    }

    public static boolean isWand(final ItemStack stack) {
        return stack.getItem() instanceof WandItem;
    }

    /** The block it puts in place, or air if none is chosen or its mod is gone. */
    public static Block getBlock(final ItemStack wand) {
        final var id = wand.get(StationContent.WAND_BLOCK);
        return id == null ? Blocks.AIR : BuiltInRegistries.BLOCK.getOptional(id).filter(WandRules::canChoose).orElse(Blocks.AIR);
    }

    static void setBlock(final ItemStack wand, final Block block) {
        wand.set(StationContent.WAND_BLOCK, BuiltInRegistries.BLOCK.getKey(block));
    }

    /** How many blocks wide the area is: an odd number, so that the block clicked is in the middle. */
    public static int getSize(final ItemStack wand) {
        return validSize(wand.getOrDefault(StationContent.WAND_SIZE, 1));
    }

    /** In survival mode the server allows less. */
    public static int getSize(final ItemStack wand, final Player player) {
        return Math.min(getSize(wand), maxSize(player));
    }

    public static int maxSize(final Player player) {
        return player.hasInfiniteMaterials() ? MAX_SIZE : validSize(ServerConfig.wandArea());
    }

    static void setSize(final ItemStack wand, final int size) {
        wand.set(StationContent.WAND_SIZE, validSize(size));
    }

    /** The next smaller odd number, if it is even. */
    public static int validSize(final int size) {
        return Math.clamp(size, 1, MAX_SIZE) - 1 | 1;
    }

    /** Before the block gets to see the click, so that a crafting table can be exchanged. A chest still opens. */
    @Override
    public InteractionResult onItemUseFirst(final ItemStack stack, final UseOnContext context) {
        final Player player = context.getPlayer();
        if (player == null || context.getHand() != InteractionHand.MAIN_HAND || player.isSecondaryUseActive()
                || !WandRules.canReplace(context.getLevel(), context.getClickedPos())) {
            return InteractionResult.PASS;
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResult.FAIL;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            WandSwap.swap(serverPlayer, stack, context.getClickedPos(), context.getClickedFace());
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    /** Only for blocks that did nothing with the click themselves. */
    @Override
    public InteractionResult useOn(final UseOnContext context) {
        if (context.getHand() == InteractionHand.MAIN_HAND && context.getPlayer() instanceof ServerPlayer player && !player.isSecondaryUseActive()) {
            WandSwap.tell(player, Component.translatable("schematica.wand.cannot").withStyle(ChatFormatting.RED));
        }
        return InteractionResult.PASS;
    }

    @Override
    public int getMaxDamage(final ItemStack stack) {
        final int durability = ServerConfig.wandDurability();
        return durability == 0 ? super.getMaxDamage(stack) : durability;
    }

    @Override
    public boolean isValidRepairItem(final ItemStack wand, final ItemStack material) {
        return material.is(Tags.Items.GEMS_EMERALD);
    }

    /** As good as diamond tools. */
    @Override
    public int getEnchantmentValue(final ItemStack stack) {
        return 10;
    }

    /** Besides those for everything that wears out. Not fortune, which would make more out of blocks. */
    @Override
    public boolean supportsEnchantment(final ItemStack stack, final Holder<Enchantment> enchantment) {
        return enchantment.is(Enchantments.SILK_TOUCH) || super.supportsEnchantment(stack, enchantment);
    }

    /** Neither wear nor another block to place should make the hand go down and up again. */
    @Override
    public boolean shouldCauseReequipAnimation(final ItemStack before, final ItemStack now, final boolean slotChanged) {
        return slotChanged || !now.is(before.getItem());
    }

    @Override
    public void appendHoverText(final ItemStack stack, final TooltipContext context, final List<Component> tooltip, final TooltipFlag flag) {
        final Block block = getBlock(stack);
        if (block != Blocks.AIR) {
            tooltip.add(Component.translatable("schematica.wand.block", block.getName()).withStyle(ChatFormatting.GREEN));
        }
        for (final String line : new String[] { ".tooltip", ".tooltip2", ".tooltip3", ".tooltip4", ".tooltip5" }) {
            tooltip.add(Component.translatable(getDescriptionId() + line).withStyle(ChatFormatting.GRAY));
        }
    }
}
