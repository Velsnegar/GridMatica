package com.github.lunatrius.schematica.station;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What a player sees of a plug. The server decides it, because only the server knows the fuels.
 *
 * @param liquid what it has or what is in front of it; the amount is that of the plug and the tank together
 * @param capacity of both together
 * @param ticks how long 1000 mB burn, or 0
 * @param material whether it can be a part of a building
 */
public record PlugView(FluidStack liquid, int capacity, int ticks, boolean material, Problem problem) {
    /** Why the station gets nothing out of it, or why the liquid is no fuel. */
    public enum Problem {
        NONE,
        /** Not fixed to a station. */
        NO_STATION,
        /** There is a tank, but it does not give its liquid away on this side. */
        LOCKED,
        BLOCKED,
        COLD,
        /** Switched off by the server. */
        DISABLED;

        private static final Problem[] VALUES = values();
    }

    static final PlugView EMPTY = new PlugView(FluidStack.EMPTY, 0, 0, false, Problem.NONE);

    /** Whether the station can use it for anything. */
    public boolean isUseful() {
        return (this.ticks > 0 || this.material) && this.problem != Problem.LOCKED && this.problem != Problem.NO_STATION;
    }

    /** Between 0 and 1. */
    public float level() {
        return this.liquid.isEmpty() || this.capacity <= 0 ? 0 : Math.min(1, (float) this.liquid.getAmount() / this.capacity);
    }

    boolean matches(final PlugView other) {
        return this.capacity == other.capacity && this.ticks == other.ticks && this.material == other.material && this.problem == other.problem
                && FluidStack.matches(this.liquid, other.liquid);
    }

    static MutableComponent amount(final Component name, final int amount) {
        return Component.translatable("schematica.plug.amount", name, String.format("%,d", amount));
    }

    /** Line by line. */
    public List<Component> lines() {
        final List<Component> lines = new ArrayList<>();
        if (this.liquid.isEmpty()) {
            lines.add(Component.translatable("schematica.plug.empty").withStyle(ChatFormatting.GRAY));
        } else {
            lines.add(amount(this.liquid.getHoverName(), this.liquid.getAmount()));
            if (this.problem != Problem.LOCKED) {
                lines.add(use());
            }
            if (this.ticks > 0) {
                lines.add(Component.translatable("schematica.plug.ticks", String.format("%,d", this.ticks)).withStyle(ChatFormatting.GRAY));
            }
        }
        if (this.problem != Problem.NONE) {
            lines.add(Component.translatable("schematica.plug.problem." + this.problem.name().toLowerCase(Locale.ROOT))
                    .withStyle(this.material && this.problem != Problem.LOCKED && this.problem != Problem.NO_STATION ? ChatFormatting.GRAY : ChatFormatting.RED));
        }
        return lines;
    }

    private Component use() {
        final String use = this.ticks > 0 ? this.material ? "both" : "fuel" : this.material ? "material" : "none";
        return Component.translatable("schematica.plug.use." + use).withStyle(this.ticks > 0 || this.material ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    /** All in one line. */
    Component summary() {
        final MutableComponent text = Component.empty();
        final List<Component> lines = lines();
        for (int i = 0; i < lines.size(); i++) {
            text.append(i == 0 ? "" : "  |  ").append(lines.get(i));
        }
        return text;
    }

    CompoundTag save(final HolderLookup.Provider registries) {
        final CompoundTag tag = new CompoundTag();
        tag.put("liquid", this.liquid.saveOptional(registries));
        tag.putInt("capacity", this.capacity);
        tag.putInt("ticks", this.ticks);
        tag.putBoolean("material", this.material);
        tag.putByte("problem", (byte) this.problem.ordinal());
        return tag;
    }

    static PlugView load(final HolderLookup.Provider registries, final CompoundTag tag) {
        return new PlugView(FluidStack.parseOptional(registries, tag.getCompound("liquid")), tag.getInt("capacity"), tag.getInt("ticks"), tag.getBoolean("material"),
                Problem.VALUES[Math.floorMod(tag.getByte("problem"), Problem.VALUES.length)]);
    }
}
