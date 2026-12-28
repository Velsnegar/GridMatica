package com.github.lunatrius.schematica.client;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.client.render.SchematicRenderer;
import com.github.lunatrius.schematica.config.ClientConfig;
import com.github.lunatrius.schematica.schematic.BlockSwaps;
import com.github.lunatrius.schematica.schematic.Schematic;
import com.github.lunatrius.schematica.schematic.SchematicTransform;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** A schematic placed in the world, with how much of it is shown. */
public final class Placement {
    /** Larger ones are changed by another thread, because that takes longer than a frame. */
    private static final int LARGE_VOLUME = 1 << 18;
    private static final int MAX_WAITING = 32;
    public static final int MAX_NAME = 64;

    /** What another thread worked out. */
    private record Made(Schematic schematic, @Nullable Map<Item, Integer> cost, int lost) {}

    /** @param work may run on any thread
     *  @param finish runs on the client thread, when the new blocks are there */
    private record Change(Supplier<Made> work, Consumer<Made> finish) {}

    /** In the folder for schematics if possible, so that it is found again when the folder moves. */
    private final String file;
    /** What the player calls it. */
    private String title;
    private boolean locked;
    private final Materials materials;
    /** As it was loaded. The one in use is made from this by exchanging blocks, then mirroring, then turning it upside down, then turning. */
    private final Schematic original;
    private final Map<String, Block> swaps;
    private boolean mirrored;
    private boolean upsideDown;
    private int turns;
    private Schematic schematic;
    private BlockPos origin = BlockPos.ZERO;
    /** Where the origin belongs to. The same coordinates in another dimension are a different place. */
    @Nullable
    private ResourceKey<Level> dimension;
    private LayerMode layerMode = LayerMode.ALL;
    private int layer;
    private boolean visible = true;
    /** An odd number of quarter turns so far. */
    private boolean sideways;
    /** While another thread works on the next change. The others wait for it, because each one begins where the last one ended. */
    private boolean changing;
    private final Deque<Supplier<Change>> waiting = new ArrayDeque<>();

    Placement(final Path path, final Schematic schematic) {
        final Path folder = ClientConfig.getSchematicDirectory().toAbsolutePath().normalize();
        final Path file = path.toAbsolutePath().normalize();
        this.file = (file.startsWith(folder) ? folder.relativize(file) : file).toString().replace('\\', '/');
        this.title = shorten(fileName());
        this.original = schematic;
        this.swaps = SwapStore.read(fileName());
        this.schematic = BlockSwaps.apply(schematic, this.swaps);
        this.materials = new Materials(fileName(), this, this.schematic);
    }

    /** As it was saved. On any thread. */
    Placement(final HologramStore.Saved saved, final Schematic schematic) {
        this.file = saved.file;
        this.title = shorten(saved.title == null || saved.title.isBlank() ? fileName() : saved.title);
        this.original = schematic;
        this.swaps = SwapStore.parse(saved.swaps);
        this.mirrored = saved.mirrored;
        this.upsideDown = saved.upsideDown;
        this.turns = saved.turns & 3;
        this.sideways = saved.sideways;
        this.schematic = make(schematic, this.swaps, this.mirrored, this.upsideDown, this.turns).schematic;
        this.materials = new Materials(fileName(), this, this.schematic);
        this.origin = new BlockPos(saved.x, saved.y, saved.z);
        final ResourceLocation id = ResourceLocation.tryParse(saved.dimension);
        this.dimension = id == null ? null : ResourceKey.create(Registries.DIMENSION, id);
        this.layerMode = Arrays.stream(LayerMode.values()).filter(mode -> mode.name().equals(saved.layerMode)).findFirst().orElse(LayerMode.ALL);
        this.layer = Mth.clamp(saved.layer, 0, this.schematic.getHeight() - 1);
        this.visible = saved.visible;
        this.locked = saved.locked;
    }

    HologramStore.Saved save() {
        final HologramStore.Saved saved = new HologramStore.Saved();
        saved.file = this.file;
        saved.title = this.title;
        saved.dimension = this.dimension == null ? null : this.dimension.location().toString();
        saved.x = this.origin.getX();
        saved.y = this.origin.getY();
        saved.z = this.origin.getZ();
        saved.mirrored = this.mirrored;
        saved.upsideDown = this.upsideDown;
        saved.turns = this.turns;
        saved.sideways = this.sideways;
        saved.layerMode = this.layerMode.name();
        saved.layer = this.layer;
        saved.visible = this.visible;
        saved.locked = this.locked;
        this.swaps.forEach((source, target) -> saved.swaps.put(source, BlockSwaps.id(target)));
        return saved;
    }

    private String fileName() {
        return this.file.substring(this.file.lastIndexOf('/') + 1);
    }

    public String getName() {
        return this.title;
    }

    public void rename(final String name) {
        if (!name.isBlank()) {
            this.title = shorten(name.strip());
            ClientSchematic.changed();
        }
    }

    private static String shorten(final String name) {
        return name.length() <= MAX_NAME ? name : name.substring(0, MAX_NAME);
    }

    /** A locked one stays where it is, however it is touched. */
    public boolean isLocked() {
        return this.locked;
    }

    public void toggleLocked() {
        this.locked = !this.locked;
        ClientSchematic.changed();
    }

    /** Tells the player about it. */
    private boolean refuseLocked() {
        final Player player = Minecraft.getInstance().player;
        if (this.locked && player != null) {
            player.displayClientMessage(Component.translatable("schematica.message.locked", this.title).withStyle(ChatFormatting.YELLOW), true);
        }
        return this.locked;
    }

    @Nullable
    public ResourceKey<Level> getDimension() {
        return this.dimension;
    }

    public Schematic getOriginal() {
        return this.original;
    }

    /** The replacement for each exchanged block, by the name of the original. Air leaves the block out. */
    public Map<String, Block> getSwaps() {
        return Collections.unmodifiableMap(this.swaps);
    }

    /** @param target null to use the original block again */
    public void swap(final String source, @Nullable final Block target) {
        if (target == null) {
            this.swaps.remove(source);
        } else {
            this.swaps.put(source, target);
        }
        SwapStore.write(fileName(), this.swaps);
        ClientSchematic.changed();
        change(() -> remake(this.upsideDown, made -> {}));
    }

    /** From the original. With how many blocks were left out because they would fall off upside down. */
    private Change remake(final boolean over, final Consumer<Made> finish) {
        final Map<String, Block> exchanged = new HashMap<>(this.swaps);
        final boolean mirror = this.mirrored;
        final int quarters = this.turns;
        return new Change(() -> {
            final Made made = make(this.original, exchanged, mirror, over, quarters);
            return new Made(made.schematic, Materials.count(made.schematic), made.lost);
        }, made -> {
            this.upsideDown = over;
            finish.accept(made);
        });
    }

    private static Made make(final Schematic original, final Map<String, Block> swaps, final boolean mirror, final boolean over, final int quarters) {
        Schematic result = BlockSwaps.apply(original, swaps);
        if (mirror) {
            result = SchematicTransform.mirror(result, Direction.Axis.X);
        }
        int lost = 0;
        if (over) {
            final int before = result.countBlocks();
            result = SchematicTransform.mirror(result, Direction.Axis.Y);
            lost = before - result.countBlocks();
        }
        for (int i = 0; i < quarters; i++) {
            result = SchematicTransform.rotate(result);
        }
        return new Made(result, null, lost);
    }

    /** Whether the blocks are about to change, so that this is no time to print them. */
    public boolean isChanging() {
        return this.changing;
    }

    private void change(final Supplier<Change> next) {
        if (this.changing) {
            if (this.waiting.size() < MAX_WAITING) {
                this.waiting.add(next);
            }
            return;
        }
        final Change change = next.get();
        if ((long) this.original.getWidth() * this.original.getHeight() * this.original.getLength() <= LARGE_VOLUME) {
            finish(change, change.work.get());
            return;
        }
        this.changing = true;
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.player.displayClientMessage(Component.translatable("schematica.message.changing"), true);
        }
        CompletableFuture.supplyAsync(change.work, Util.ioPool()).whenCompleteAsync((made, error) -> {
            this.changing = false;
            if (!ClientSchematic.all().contains(this)) {
                this.waiting.clear(); // unloaded in the meantime
                return;
            }
            if (error != null) {
                Schematica.LOGGER.error("Cannot change the schematic", error);
                this.waiting.clear();
                ClientSchematic.tell(Component.translatable("schematica.message.changeFailed").withStyle(ChatFormatting.RED));
                return;
            }
            finish(change, made);
            if (this.waiting.isEmpty() && made.lost == 0 && minecraft.player != null) {
                minecraft.player.displayClientMessage(Component.empty(), true);
            }
            while (!this.changing && !this.waiting.isEmpty()) {
                change(this.waiting.remove());
            }
        }, minecraft);
    }

    private void finish(final Change change, final Made made) {
        change.finish.accept(made);
        if (made.cost != null) {
            this.materials.update(made.cost);
        } else if (this.materials.isCounting()) {
            this.materials.startCounting(); // the places are others now
        }
        this.schematic = made.schematic;
        SchematicRenderer.rebuild(this);
        ClientSchematic.changed();
    }

    public Schematic getSchematic() {
        return this.schematic;
    }

    public Materials getMaterials() {
        return this.materials;
    }

    public BlockPos getOrigin() {
        return this.origin;
    }

    public AABB getBounds() {
        return AABB.encapsulatingFullBlocks(this.origin, this.origin.offset(this.schematic.getSize()).offset(-1, -1, -1));
    }

    public LayerMode getLayerMode() {
        return this.layerMode;
    }

    public int getLayer() {
        return this.layer;
    }

    public boolean isVisible() {
        return this.visible;
    }

    public boolean showsLayer(final int localY) {
        return this.layerMode.shows(localY, this.layer);
    }

    /** Whether the player is in the dimension the schematic was placed in. */
    public boolean isHere() {
        final Level level = Minecraft.getInstance().level;
        return level != null && level.dimension().equals(this.dimension);
    }

    /** Moves it within the dimension the player is in, or into it. */
    public void setOrigin(final BlockPos origin) {
        final Level level = Minecraft.getInstance().level;
        if ((!origin.equals(this.origin) || !isHere()) && !refuseLocked()) {
            this.dimension = level == null ? null : level.dimension();
            this.origin = origin.immutable();
            SchematicRenderer.move(this);
            ClientSchematic.changed();
        }
    }

    /** A quarter turn clockwise around its own centre. */
    public void rotate() {
        if (refuseLocked()) {
            return;
        }
        change(() -> {
            final Schematic before = this.schematic;
            return new Change(() -> new Made(SchematicTransform.rotate(before), null, 0), made -> {
                final int difference = before.getWidth() - before.getLength();
                // Rounded so that the second turn takes back exactly what the first one moved.
                final int shift = this.sideways ? -Math.floorDiv(-difference, 2) : Math.floorDiv(difference, 2);
                this.sideways = !this.sideways;
                this.turns = this.turns + 1 & 3;
                this.origin = this.origin.offset(shift, 0, -shift);
            });
        });
    }

    /** Swaps left and right as seen by the player. */
    public void mirror(final Player player) {
        mirror(player.getDirection().getClockWise().getAxis());
    }

    /** Swaps both ends of an axis of the world. Doing it again takes it back. */
    public void mirror(final Direction.Axis axis) {
        if (refuseLocked()) {
            return;
        }
        if (axis == Direction.Axis.Y) {
            change(() -> remake(!this.upsideDown, made -> {
                final Player player = Minecraft.getInstance().player;
                if (made.lost > 0 && player != null) {
                    player.displayClientMessage(Component.translatable("schematica.message.unsupported", made.lost), true);
                }
            }));
            return;
        }
        change(() -> {
            final Schematic before = this.schematic;
            return new Change(() -> new Made(SchematicTransform.mirror(before, axis), null, 0), made -> {
                // Mirroring a turned building is the same as turning the mirrored one the other way. Mirroring along Z is
                // the same as along X and half a turn.
                this.mirrored = !this.mirrored;
                this.turns = (axis == Direction.Axis.X ? 4 : 2) - this.turns & 3;
            });
        });
    }

    public void setLayerMode(final LayerMode layerMode) {
        this.layerMode = layerMode;
        SchematicRenderer.showLayers(this);
        ClientSchematic.changed();
    }

    public void setLayer(final int layer) {
        final int clamped = Mth.clamp(layer, 0, this.schematic.getHeight() - 1);
        if (clamped != this.layer) {
            this.layer = clamped;
            SchematicRenderer.showLayers(this);
            ClientSchematic.changed();
        }
    }

    public void toggleVisible() {
        this.visible = !this.visible;
        ClientSchematic.changed();
    }

    /** Puts the nearest corner next to the player, in the quarter they are looking at. */
    public void moveTo(final Player player) {
        final BlockPos feet = player.blockPosition();
        final int width = this.schematic.getWidth();
        final int length = this.schematic.getLength();
        setOrigin(switch (Mth.floor(player.getYRot() / 90) & 3) {
            case 0 -> feet.offset(-width, 0, 1);
            case 1 -> feet.offset(-width, 0, -length);
            case 2 -> feet.offset(1, 0, -length);
            default -> feet.offset(1, 0, 1);
        });
    }
}
