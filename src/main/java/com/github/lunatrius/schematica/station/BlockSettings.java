package com.github.lunatrius.schematica.station;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.schematic.ModdedBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Which data of a machine a station copies: how it is set, never what is in it. Mods that work with Create's
 * schematicannon say that themselves. For all others, only what is named like a setting gets through.
 */
final class BlockSettings {
    /** For data packs: blocks in which nothing is that a player could take out, so that everything is copied. */
    private static final TagKey<Block> COPIED = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(Schematica.MODID, "copies_all_settings"));
    private static final int MAX_BYTES = 1 << 16;
    private static final int MAX_DEPTH = 8;
    private static final Pattern SETTING = words("mode|modes|speed|filter|filters|config|configuration|configs|setting|settings|options?|redstone|control|sides?|direction|directions"
            + "|colou?r|range|radius|delay|interval|priority|whitelist|blacklist|allowlist|denylist|invert|inverted|enabled|disabled|auto|eject|input|output|match|ignore|threshold|rpm");
    /** What counts, stores or belongs to somebody. */
    private static final Pattern NEVER = words("items?|inventory|inventories|slots?|stacks?|contents?|fluids?|tanks?|gas|gases|chemicals?|amount|count|energy|power|stored|storage|buffer|charge|mana|essence"
            + "|xp|experience|fuel|burn|progress|loot|upgrades?|owner|players?|team|uuid|id|ids|access|password|secret|key|token|network|commands?|entity|entities|spawn|x|y|z|pos|position|target|link|linked|components?");

    private BlockSettings() {}

    private static Pattern words(final String words) {
        return Pattern.compile(words);
    }

    /** Whether anything but the block itself may matter. The game's own blocks are not for this. */
    static boolean mayHave(final BlockState state) {
        return state.getBlock() instanceof EntityBlock && !BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("minecraft");
    }

    /** What is worth sending, or null. */
    @Nullable
    static CompoundTag toSend(final CompoundTag original) {
        final CompoundTag tag = original.copy();
        List.of("id", "x", "y", "z").forEach(tag::remove);
        return tag.isEmpty() || tag.sizeInBytes() > MAX_BYTES ? null : tag;
    }

    /** @param original from a client, so it can be anything */
    static ModdedBlocks.Settings of(final ServerLevel level, final BlockPos pos, final BlockState state, final CompoundTag original) {
        try {
            if (state.getBlock() instanceof GameMasterBlock || !(state.getBlock() instanceof EntityBlock block)) {
                return ModdedBlocks.Settings.NONE;
            }
            final ModdedBlocks.Settings known = ModdedBlocks.instance.settings(level, pos, state, original);
            if (known != null) {
                return known;
            }
            final BlockEntity blockEntity = block.newBlockEntity(pos, state);
            if (blockEntity == null || blockEntity.onlyOpCanSetNbt()) {
                return ModdedBlocks.Settings.NONE;
            }
            final CompoundTag tag = state.is(COPIED) ? original.copy() : onlySettings(original);
            return tag.isEmpty() ? ModdedBlocks.Settings.NONE : new ModdedBlocks.Settings(tag, null);
        } catch (final RuntimeException | LinkageError e) {
            Schematica.LOGGER.warn("Cannot copy the settings of {} at {}", state, pos, e);
            return ModdedBlocks.Settings.NONE;
        }
    }

    static CompoundTag onlySettings(final CompoundTag original) {
        final CompoundTag result = new CompoundTag();
        for (final String key : original.getAllKeys()) {
            if (has(SETTING, key)) {
                final Tag value = clean(key, original.get(key), 0);
                if (value != null) {
                    result.put(key, value);
                }
            }
        }
        return result;
    }

    /** Null if there is something in it that is not a setting. */
    @Nullable
    private static Tag clean(final String key, @Nullable final Tag value, final int depth) {
        if (value == null || depth > MAX_DEPTH || has(NEVER, key)) {
            return null;
        }
        if (value instanceof NumericTag || value instanceof StringTag || value instanceof ByteArrayTag || value instanceof IntArrayTag) {
            return value.copy();
        }
        if (value instanceof ListTag list) {
            final ListTag result = new ListTag();
            for (final Tag entry : list) {
                final Tag clean = clean("", entry, depth + 1);
                if (clean == null) {
                    return null; // the place in the list can matter
                }
                result.add(clean);
            }
            return result;
        }
        if (value instanceof CompoundTag compound) {
            // An item, a liquid or an entity: with a name of what it is.
            if (compound.contains("id") || compound.contains("Id")) {
                return null;
            }
            final CompoundTag result = new CompoundTag();
            for (final String name : compound.getAllKeys()) {
                final Tag clean = clean(name, compound.get(name), depth + 1);
                if (clean != null) {
                    result.put(name, clean);
                }
            }
            return result.isEmpty() && !compound.isEmpty() ? null : result;
        }
        return null;
    }

    /** Looks at each word of names like "redstoneMode", "redstone_mode" and "RedstoneMode". */
    private static boolean has(final Pattern words, final String key) {
        for (final String word : key.split("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])|[^A-Za-z0-9]+")) {
            if (words.matcher(word.toLowerCase(Locale.ROOT)).matches()) {
                return true;
            }
        }
        return false;
    }
}
