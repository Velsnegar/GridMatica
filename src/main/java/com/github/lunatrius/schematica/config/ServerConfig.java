package com.github.lunatrius.schematica.config;

import com.github.lunatrius.schematica.wand.WandItem;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.ArrayList;
import java.util.List;

/** Per-world settings that let a server restrict its players. */
public final class ServerConfig {
    private static final String LANG = "schematica.config.";
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue PRINTER_ENABLED = BUILDER
            .comment("Allow players to use the printer.")
            .translation(LANG + "printerEnabled").define("printerEnabled", true);
    public static final ModConfigSpec.BooleanValue SAVE_ENABLED = BUILDER
            .comment("Allow players to save schematics.")
            .translation(LANG + "saveEnabled").define("saveEnabled", true);
    public static final ModConfigSpec.BooleanValue LOAD_ENABLED = BUILDER
            .comment("Allow players to load schematics.")
            .translation(LANG + "loadEnabled").define("loadEnabled", true);
    public static final ModConfigSpec.IntValue HEAT_PER_BLOCK = BUILDER
            .comment("Heat used for each printed block, in ticks of a furnace. Coal burns for 1600 and a lava bucket for 20000.")
            .translation(LANG + "heatPerBlock").defineInRange("heatPerBlock", 20, 0, 20000);
    public static final ModConfigSpec.BooleanValue LIQUID_FUEL = BUILDER
            .comment("Liquid plugs give the station liquids to burn. How long each one burns is in the data map gridmatica:central_fuels, which a data pack can change.")
            .translation(LANG + "liquidFuel").define("liquidFuel", true);
    public static final ModConfigSpec.BooleanValue LIQUID_MATERIAL = BUILDER
            .comment("Liquid plugs give the station the water, lava and other liquids of a schematic, 1000 mB for each block.")
            .translation(LANG + "liquidMaterial").define("liquidMaterial", true);
    public static final ModConfigSpec.IntValue LIQUID_BUFFER = BUILDER
            .comment("How much a liquid plug keeps of what comes through a pipe, in mB. The more, the longer the station prints at full speed before it has to wait for the pump.")
            .translation(LANG + "liquidBuffer").defineInRange("liquidBuffer", 16000, 1000, 1_000_000);
    public static final ModConfigSpec.IntValue LIQUID_FUEL_LIMIT = BUILDER
            .comment("The most that 1000 mB of a molten metal or another hot liquid give, in ticks of a furnace. The hotter, the more: a liquid like lava gives 20000. This does not change the data map.")
            .translation(LANG + "liquidFuelLimit").defineInRange("liquidFuelLimit", 30000, 1, 1_000_000);
    public static final ModConfigSpec.IntValue STRESS_PER_RPM = BUILDER
            .comment("With Create: the stress of a rotation hitch for each RPM without an upgrade. The upgrades raise it to 1.5, 2, 3, 4 and 6 times as much.")
            .translation(LANG + "stressPerRpm").defineInRange("stressPerRpm", 4, 0, 10000);
    public static final ModConfigSpec.IntValue PRINT_RANGE = BUILDER
            .comment("How far from the station it may build, in blocks.")
            .translation(LANG + "printRange").defineInRange("printRange", 512, 16, 10000);
    public static final ModConfigSpec.IntValue MAX_VOLUME = BUILDER
            .comment("The largest schematic a station accepts, as width x height x length.")
            .translation(LANG + "maxVolume").defineInRange("maxVolume", 16_000_000, 1000, 100_000_000);
    public static final ModConfigSpec.BooleanValue KEEP_LOADED = BUILDER
            .comment("While it prints, a station keeps the chunks it needs loaded, even when no player is near.")
            .translation(LANG + "keepLoaded").define("keepLoaded", true);
    public static final ModConfigSpec.IntValue MAX_CABLES = BUILDER
            .comment("How many cables one station can use.")
            .translation(LANG + "maxCables").defineInRange("maxCables", 1024, 16, 8192);
    public static final ModConfigSpec.IntValue WAND_DURABILITY = BUILDER
            .comment("How much an emerald wand can take before it breaks. Each block costs 1 or more, depending on its hardness. 0 means that it never breaks.")
            .translation(LANG + "wandDurability").defineInRange("wandDurability", WandItem.DURABILITY, 0, 1_000_000);
    public static final ModConfigSpec.IntValue WAND_AREA = BUILDER
            .comment("The widest area of an emerald wand in survival mode: 1, 3, 5, 7 or 9 blocks. In creative mode it is always 9.")
            .translation(LANG + "wandArea").defineInRange("wandArea", 5, 1, WandItem.MAX_SIZE);
    public static final ModConfigSpec.DoubleValue WAND_WEAR = BUILDER
            .comment("How much more an emerald wand wears for each point of hardness of the block. Each block costs at least 1. Stone has a hardness of 1.5 and obsidian of 50.")
            .translation(LANG + "wandWear").defineInRange("wandWear", 0.2, 0, 100);
    public static final ModConfigSpec.DoubleValue WAND_DELAY = BUILDER
            .comment("How many ticks an emerald wand rests in survival mode for each point of hardness of the hardest block it exchanged. 20 ticks are a second.")
            .translation(LANG + "wandDelay").defineInRange("wandDelay", 1.2, 0, 100);
    /** Blocks per second without an upgrade and with each of the five. */
    private static final List<ModConfigSpec.IntValue> SPEEDS;

    static {
        BUILDER.comment("Blocks per second.").translation(LANG + "category.speed").push("speed");
        final int[] defaults = { 2, 4, 8, 16, 32, 64 };
        final List<ModConfigSpec.IntValue> speeds = new ArrayList<>();
        for (int level = 0; level < defaults.length; level++) {
            speeds.add(BUILDER.comment(level == 0 ? "Without an upgrade." : "With speed upgrade " + level + ".")
                    .translation(LANG + "speed" + level).defineInRange("speed" + level, defaults[level], 1, 1000));
        }
        SPEEDS = List.copyOf(speeds);
        BUILDER.pop();
    }

    public static final ModConfigSpec SPEC = BUILDER.build();

    /** Faster stations burn more for each block, not only more blocks in the same time. */
    private static final double[] HEAT_FACTORS = { 1, 1.2, 1.5, 2, 2.5, 3 };

    /** Ten seconds, for blocks of mods that are harder than anything else. */
    private static final int MAX_WAND_DELAY = 200;

    private static final float[] STRESS_FACTORS = { 1, 1.5F, 2, 3, 4, 6 };
    /** Without an upgrade and with each of them. */
    public static final int LEVELS = STRESS_FACTORS.length;

    public static int wandDurability() {
        return SPEC.isLoaded() ? WAND_DURABILITY.get() : WAND_DURABILITY.getDefault();
    }

    /** The widest area in survival mode. */
    public static int wandArea() {
        return SPEC.isLoaded() ? WAND_AREA.get() : WAND_AREA.getDefault();
    }

    /** How much of the wand one block of that hardness uses up. */
    public static int wandWear(final float hardness) {
        return 1 + (int) (hardness * (SPEC.isLoaded() ? WAND_WEAR.get() : WAND_WEAR.getDefault()));
    }

    /** For how many ticks the wand rests afterwards. */
    public static int wandDelay(final float hardness) {
        return (int) Math.min(MAX_WAND_DELAY, Math.ceil(hardness * WAND_DELAY.get()));
    }

    /** What a hitch asks of the network of Create for each RPM. */
    public static float stress(final int level) {
        return (SPEC.isLoaded() ? STRESS_PER_RPM.get() : STRESS_PER_RPM.getDefault()) * STRESS_FACTORS[level];
    }

    /** @param level of the upgrade, or 0 */
    public static int heatPerBlock(final int level) {
        return (int) Math.ceil(HEAT_PER_BLOCK.get() * HEAT_FACTORS[level]);
    }

    /** @param level of the upgrade, or 0 */
    public static int blocksPerSecond(final int level) {
        return SPEEDS.get(level).get();
    }

    private ServerConfig() {}
}
