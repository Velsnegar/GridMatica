package com.github.lunatrius.schematica.schematic;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Makes the entities of a schematic. */
public final class EntityPlacement {
    private EntityPlacement() {}

    /** Monsters that happened to be there when the area was saved are not part of the building. */
    public static boolean isLeftOut(final CompoundTag tag) {
        return EntityType.by(tag).filter(type -> type.getCategory() == MobCategory.MONSTER).isPresent();
    }

    /** @param tag is changed on the way */
    public static Optional<Entity> create(final CompoundTag tag, final Level level, final BlockPos origin) {
        final ListTag local = tag.getList("Pos", Tag.TAG_DOUBLE);
        final double x = local.getDouble(0) + origin.getX();
        final double y = local.getDouble(1) + origin.getY();
        final double z = local.getDouble(2) + origin.getZ();
        tag.remove("UUID");
        tag.remove("Pos");
        if (tag.contains("TileX")) {
            BlockPos tile = BlockPos.containing(x, y, z);
            if (tag.contains("facing")) {
                // The centre of a painting with an even size is on the edge of the block that holds it.
                final Vec3 side = Vec3.atLowerCornerOf(Direction.from2DDataValue(tag.getByte("facing")).getCounterClockWise().getNormal());
                tile = BlockPos.containing(new Vec3(x, y - 0.25, z).subtract(side.scale(0.25)));
            }
            tag.putInt("TileX", tile.getX());
            tag.putInt("TileY", tile.getY());
            tag.putInt("TileZ", tile.getZ());
            final ListTag pos = new ListTag();
            pos.add(DoubleTag.valueOf(x));
            pos.add(DoubleTag.valueOf(y));
            pos.add(DoubleTag.valueOf(z));
            tag.put("Pos", pos);
        }
        final Optional<Entity> made = EntityType.create(tag, level);
        made.filter(entity -> !tag.contains("TileX")).ifPresent(entity -> entity.moveTo(x, y, z, entity.getYRot(), entity.getXRot()));
        return made;
    }
}
