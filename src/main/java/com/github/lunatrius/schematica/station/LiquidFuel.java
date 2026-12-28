package com.github.lunatrius.schematica.station;

import com.github.lunatrius.schematica.config.ServerConfig;
import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

import java.util.Set;

/** What a station can do with a liquid: how long a bucket of it burns, and whether it can be placed as a block. */
public final class LiquidFuel {
    /** Not the id of the mod, which is an old name that worlds depend on. */
    private static final String NAMESPACE = "gridmatica";
    /** Ticks for each 1000 mB. 0 means that it never burns. */
    public static final DataMapType<Fluid, Integer> FUELS = DataMapType.builder(id("central_fuels"), Registries.FLUID, Codec.intRange(0, 1_000_000)).build();
    public static final TagKey<Fluid> BLACKLIST = TagKey.create(Registries.FLUID, id("fuel_blacklist"));

    private static final int LAVA_TICKS = 20000;
    private static final int LAVA_TEMPERATURE = 1300;
    public static final int HOT = 1000;
    /** The temperature of a liquid whose mod did not set one. */
    private static final int UNSET_TEMPERATURE = 300;
    private static final String MOLTEN = "molten_";
    /** Molten, but no metals. They burn if they are hot enough. */
    private static final Set<String> NO_METALS = Set.of("amethyst", "clay", "coal", "diamond", "emerald", "ender", "glass", "glowstone", "lapis", "obsidian",
            "plastic", "porcelain", "quartz", "redstone", "rubber", "salt", "slag", "slime", "stone", "sulfur");

    private LiquidFuel() {}

    private static ResourceLocation id(final String path) {
        return ResourceLocation.fromNamespaceAndPath(NAMESPACE, path);
    }

    /** Flowing lava in a tank is lava. */
    static Fluid source(final Fluid fluid) {
        return fluid instanceof FlowingFluid flowing ? flowing.getSource() : fluid;
    }

    /** For each 1000 mB, or 0 if it is no fuel. Only known on the server. */
    public static int ticks(final FluidStack liquid) {
        if (liquid.isEmpty() || !ServerConfig.LIQUID_FUEL.get()) {
            return 0;
        }
        final Holder<Fluid> fluid = source(liquid.getFluid()).builtInRegistryHolder();
        if (isBlocked(liquid)) {
            return 0;
        }
        final Integer listed = fluid.getData(FUELS);
        if (listed != null) {
            return listed;
        }
        final int temperature = liquid.getFluidType().getTemperature(liquid);
        final boolean metal = fluid.tags().anyMatch(LiquidFuel::isMetal);
        return metal || temperature >= HOT ? fromTemperature(temperature, ServerConfig.LIQUID_FUEL_LIMIT.get()) : 0;
    }

    static boolean isBlocked(final FluidStack liquid) {
        return liquid.is(BLACKLIST) || source(liquid.getFluid()).builtInRegistryHolder().is(BLACKLIST);
    }

    static int fromTemperature(final int temperature, final int limit) {
        final int ticks = temperature <= UNSET_TEMPERATURE ? LAVA_TICKS : (int) Math.min(Integer.MAX_VALUE, (long) LAVA_TICKS * temperature / LAVA_TEMPERATURE);
        return Math.min(ticks, limit);
    }

    static boolean isMetal(final TagKey<Fluid> tag) {
        final ResourceLocation name = tag.location();
        return name.getNamespace().equals("c") && name.getPath().startsWith(MOLTEN) && !NO_METALS.contains(name.getPath().substring(MOLTEN.length()));
    }

    /** Whether there is a block of it, so that it can be a part of a building. */
    public static boolean isMaterial(final FluidStack liquid) {
        return !liquid.isEmpty() && ServerConfig.LIQUID_MATERIAL.get()
                && source(liquid.getFluid()).defaultFluidState().createLegacyBlock().getBlock() instanceof LiquidBlock;
    }
}
