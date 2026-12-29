package com.github.lunatrius.schematica.schematic;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/** Files that are cut off, damaged, or lie about their size. They may only fail, and must not take the memory of the game. */
class DamagedFilesTest {
    private static final int VERSION = SharedConstants.getCurrentVersion().getDataVersion().getVersion();

    @TempDir
    Path folder;

    private static CompoundTag named(final String name) {
        final CompoundTag tag = new CompoundTag();
        tag.putString("Name", name);
        return tag;
    }

    private static CompoundTag xyz(final int x, final int y, final int z) {
        final CompoundTag tag = new CompoundTag();
        tag.putInt("x", x);
        tag.putInt("y", y);
        tag.putInt("z", z);
        return tag;
    }

    private static ListTag ints(final int... values) {
        final ListTag list = new ListTag();
        for (final int value : values) {
            list.add(IntTag.valueOf(value));
        }
        return list;
    }

    private static CompoundTag structure(final int x, final int y, final int z) {
        final CompoundTag tag = new CompoundTag();
        tag.putInt("DataVersion", VERSION);
        tag.put("size", ints(x, y, z));
        final ListTag palette = new ListTag();
        palette.add(named("minecraft:stone"));
        palette.add(named("missingmod:thing"));
        palette.add(named("minecraft:chest"));
        tag.put("palette", palette);
        final ListTag blocks = new ListTag();
        for (int i = 0; i < 6; i++) {
            final CompoundTag block = new CompoundTag();
            block.put("pos", ints(i % 2, i / 2, 0));
            block.putInt("state", i % 3);
            if (i % 3 == 2) {
                final CompoundTag chest = new CompoundTag();
                chest.putString("id", "minecraft:chest");
                block.put("nbt", chest);
            }
            blocks.add(block);
        }
        tag.put("blocks", blocks);
        return tag;
    }

    private static CompoundTag litematic(final int x, final int y, final int z) {
        final CompoundTag region = new CompoundTag();
        region.put("Position", xyz(0, 0, 0));
        region.put("Size", xyz(x, y, z));
        final ListTag palette = new ListTag();
        palette.add(named("minecraft:air"));
        palette.add(named("minecraft:stone"));
        palette.add(named("missingmod:thing"));
        region.put("BlockStatePalette", palette);
        region.putLongArray("BlockStates", new long[] { 0b011001, 0 });
        final CompoundTag regions = new CompoundTag();
        regions.put("a", region);
        final CompoundTag tag = new CompoundTag();
        tag.putInt("MinecraftDataVersion", VERSION);
        tag.putInt("Version", 6);
        tag.put("Regions", regions);
        return tag;
    }

    private static CompoundTag sponge(final int x, final int y, final int z) {
        final CompoundTag tag = new CompoundTag();
        tag.putInt("Version", 2);
        tag.putInt("DataVersion", VERSION);
        tag.putShort("Width", (short) x);
        tag.putShort("Height", (short) y);
        tag.putShort("Length", (short) z);
        final CompoundTag palette = new CompoundTag();
        palette.putInt("minecraft:stone", 0);
        palette.putInt("minecraft:oak_stairs[facing=west,half=top]", 1);
        tag.put("Palette", palette);
        tag.putByteArray("BlockData", new byte[] { 0, 1, 0, 1, 1, 0 });
        return tag;
    }

    private static CompoundTag legacy(final int x, final int y, final int z) {
        final CompoundTag tag = new CompoundTag();
        tag.putString("Materials", "Alpha");
        tag.putShort("Width", (short) x);
        tag.putShort("Height", (short) y);
        tag.putShort("Length", (short) z);
        tag.putByteArray("Blocks", new byte[] { 1, 2, 64, 64, 3, 0 });
        tag.putByteArray("Data", new byte[] { 0, 0, 0, 8, 0, 0 });
        return tag;
    }

    private static Map<String, CompoundTag> all(final int x, final int y, final int z) {
        final Map<String, CompoundTag> all = new LinkedHashMap<>();
        all.put("a.nbt", structure(x, y, z));
        all.put("a.litematic", litematic(x, y, z));
        all.put("a.schem", sponge(x, y, z));
        all.put("a.schematic", legacy(x, y, z));
        return all;
    }

    private static byte[] bytes(final CompoundTag tag) throws IOException {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        NbtIo.write(tag, new DataOutputStream(out));
        return out.toByteArray();
    }

    /** Anything that is not an exception would have failed the test. */
    private boolean opens(final byte[] bytes) throws IOException {
        final Path file = this.folder.resolve("test.nbt");
        Files.write(file, bytes);
        try {
            assertNotNull(SchematicReader.read(file, DataFixers.getDataFixer()).schematic());
            return true;
        } catch (final IOException | RuntimeException e) {
            return false;
        }
    }

    @Test
    void theSamplesAreGood() throws IOException {
        for (final Map.Entry<String, CompoundTag> entry : all(2, 3, 1).entrySet()) {
            assertTrue(opens(bytes(entry.getValue())), entry.getKey());
        }
    }

    @Test
    void cutOffAtAnyPlace() throws IOException {
        for (final Map.Entry<String, CompoundTag> entry : all(2, 3, 1).entrySet()) {
            final byte[] plain = bytes(entry.getValue());
            for (int length = 0; length < plain.length; length += 11) {
                assertFalse(opens(Arrays.copyOf(plain, length)), entry.getKey() + " with " + length);
            }
            final ByteArrayOutputStream zipped = new ByteArrayOutputStream();
            NbtIo.writeCompressed(entry.getValue(), zipped);
            for (int length = 0; length < zipped.size() - 8; length += 17) {
                opens(Arrays.copyOf(zipped.toByteArray(), length));
            }
        }
    }

    private static void collect(final Tag tag, final List<Runnable> changes, final Supplier<Tag> other) {
        if (tag instanceof CompoundTag compound) {
            for (final String key : compound.getAllKeys()) {
                changes.add(() -> compound.put(key, other.get()));
                changes.add(() -> compound.remove(key));
                collect(compound.get(key), changes, other);
            }
        } else if (tag instanceof ListTag list) {
            for (int i = 0; i < list.size(); i++) {
                final int index = i;
                changes.add(() -> list.setTag(index, other.get()));
                changes.add(() -> list.remove(index));
                collect(list.get(i), changes, other);
            }
        }
    }

    @Test
    void anyValueDamaged() {
        final int[] numbers = { -1, 0, 1, 2, 3, 7, 255, 300, 40000, 1 << 24, Integer.MIN_VALUE, Integer.MAX_VALUE };
        final Random random = new Random(5);
        final Supplier<Tag> other = () -> switch (random.nextInt(8)) {
            case 0 -> new CompoundTag();
            case 1 -> new ListTag();
            case 2 -> StringTag.valueOf("minecraft:stone");
            case 3 -> StringTag.valueOf("");
            case 4 -> new ByteArrayTag(new byte[] { -1, 0, 1 });
            default -> IntTag.valueOf(numbers[random.nextInt(numbers.length)]);
        };
        for (final Map.Entry<String, CompoundTag> entry : all(2, 3, 1).entrySet()) {
            for (int i = 0; i < 5000; i++) {
                final CompoundTag bad = entry.getValue().copy();
                for (int k = random.nextInt(3); k >= 0; k--) {
                    final List<Runnable> changes = new ArrayList<>();
                    collect(bad, changes, other);
                    changes.get(random.nextInt(changes.size())).run();
                }
                final String text = bad.toString();
                try {
                    SchematicReader.read(bad, DataFixers.getDataFixer());
                } catch (final IOException | RuntimeException e) {
                    // The only things that may be thrown.
                } catch (final Error e) {
                    fail(entry.getKey() + " " + text, e);
                }
            }
        }
    }

    @Test
    void sizesThatCannotBe() throws IOException {
        final int[][] sizes = { { 0, 1, 1 }, { -1, 3, 2 }, { 2, -3, 1 }, { Integer.MIN_VALUE, 1, 1 }, { Integer.MAX_VALUE, 2, 2 }, { 65536, 65536, 1 } };
        for (final int[] size : sizes) {
            assertFalse(opens(bytes(structure(size[0], size[1], size[2]))), "nbt " + Arrays.toString(size));
        }
        for (final int[] size : new int[][] { { 0, 1, 1 }, { Integer.MIN_VALUE, 1, 1 }, { Integer.MAX_VALUE, 2, 2 }, { 65536, 65536, 1 } }) {
            assertFalse(opens(bytes(litematic(size[0], size[1], size[2]))), "litematic " + Arrays.toString(size));
        }
    }

    /** 1.7 billion places in a file of less than 300 bytes. */
    @Test
    void sizesTheFileCannotFill() throws IOException {
        for (final Map.Entry<String, CompoundTag> entry : all(1200, 1200, 1200).entrySet()) {
            if (entry.getKey().equals("a.nbt")) {
                continue; // It lists only some of its blocks, so nothing tells whether the size is true.
            }
            try {
                assertFalse(opens(bytes(entry.getValue())), entry.getKey());
            } catch (final OutOfMemoryError e) {
                fail(entry.getKey() + " takes all memory");
            }
        }
    }

    @Test
    void placesAndNumbersOutside() throws IOException {
        final CompoundTag outside = structure(2, 3, 1);
        outside.getList("blocks", Tag.TAG_COMPOUND).getCompound(0).put("pos", ints(-1, 700, Integer.MAX_VALUE));
        assertTrue(opens(bytes(outside)));
        final CompoundTag noPosition = structure(2, 3, 1);
        noPosition.getList("blocks", Tag.TAG_COMPOUND).getCompound(0).remove("pos");
        opens(bytes(noPosition));
        for (final int state : new int[] { -1, 3, Integer.MAX_VALUE }) {
            final CompoundTag number = structure(2, 3, 1);
            number.getList("blocks", Tag.TAG_COMPOUND).getCompound(0).putInt("state", state);
            assertFalse(opens(bytes(number)));
        }
        final CompoundTag region = litematic(2, 3, 1);
        region.getCompound("Regions").getCompound("a").putLongArray("BlockStates", new long[] { -1, -1 });
        assertFalse(opens(bytes(region)));
        final CompoundTag schem = sponge(2, 3, 1);
        schem.putByteArray("BlockData", new byte[] { 0, 1, 2, 1, 1, 0 });
        assertFalse(opens(bytes(schem)));
        schem.putByteArray("BlockData", new byte[] { -1, -1, -1, -1, -1, -1, -1, -1 });
        assertFalse(opens(bytes(schem)));
    }

    @Test
    void savedAndReadAgainIsTheSame() throws IOException {
        final Random random = new Random(9);
        final List<net.minecraft.world.level.block.Block> blocks = net.minecraft.core.registries.BuiltInRegistries.BLOCK.stream().toList();
        Schematic schematic = new Schematic(17, 13, 19);
        for (final BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 16, 12, 18)) {
            final var states = blocks.get(random.nextInt(blocks.size())).getStateDefinition().getPossibleStates();
            schematic.setBlockState(pos, states.get(random.nextInt(states.size())));
        }
        final CompoundTag chest = new CompoundTag();
        chest.putString("id", "minecraft:chest");
        chest.putString("CustomName", "\"Baú de peças\"");
        schematic.setBlockState(new BlockPos(3, 4, 5), Blocks.CHEST.defaultBlockState());
        schematic.addUpgradedBlockEntity(new BlockPos(3, 4, 5), chest);
        for (final Schematic changed : List.of(schematic, SchematicTransform.rotate(schematic), SchematicTransform.mirror(schematic, Direction.Axis.X))) {
            final Path file = this.folder.resolve("saved.nbt");
            SchematicWriter.write(changed, file);
            final Schematic read = SchematicReader.read(file, DataFixers.getDataFixer()).schematic();
            assertEquals(changed.getSize(), read.getSize());
            for (final BlockPos pos : BlockPos.betweenClosed(BlockPos.ZERO, new BlockPos(changed.getSize()).offset(-1, -1, -1))) {
                // The three kinds of air are the same to the mod.
                if (!changed.getBlockState(pos).isAir() || !read.getBlockState(pos).isAir()) {
                    assertSame(changed.getBlockState(pos), read.getBlockState(pos), pos.toShortString());
                }
            }
            assertEquals(changed.getBlockEntities(), read.getBlockEntities());
        }
    }
}
