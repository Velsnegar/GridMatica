package com.github.lunatrius.schematica.client.render;

import com.github.lunatrius.schematica.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Sparks and a click where the head of a station puts a block. However many stations there are, it never gets more than this. */
final class PrintEffects {
    private static final int SPARKS = 4;
    private static final int SPARK_TICKS = 3;
    private static final int CLICK_TICKS = 5;
    /** From here nobody sees or hears it any more. */
    private static final double SPARK_RANGE = 32;
    private static final double CLICK_RANGE = 14;
    private static int lastSparks;
    private static int lastClick;

    private PrintEffects() {}

    /** @param at the upper side of the block */
    static void strike(final Vec3 at, final int now) {
        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft.level;
        if (level == null) {
            return;
        }
        final double distance = minecraft.gameRenderer.getMainCamera().getPosition().distanceTo(at);
        final ParticleStatus amount = minecraft.options.particles().get();
        if (ClientConfig.PRINT_SPARKS.get() && amount != ParticleStatus.MINIMAL && distance < SPARK_RANGE && now - lastSparks >= SPARK_TICKS) {
            lastSparks = now;
            sparks(minecraft, level.random, at, amount == ParticleStatus.DECREASED ? SPARKS / 2 : SPARKS);
        }
        if (ClientConfig.PRINT_SOUND.get() && distance < CLICK_RANGE && now - lastClick >= CLICK_TICKS) {
            lastClick = now;
            level.playLocalSound(at.x, at.y, at.z, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.12F, 1.5F + 0.3F * level.random.nextFloat(), false);
        }
    }

    private static void sparks(final Minecraft minecraft, final RandomSource random, final Vec3 at, final int count) {
        for (int i = 0; i < count; i++) {
            final double angle = random.nextDouble() * 2 * Math.PI;
            final double x = Math.cos(angle);
            final double z = Math.sin(angle);
            final Particle spark = minecraft.particleEngine.createParticle(ParticleTypes.ELECTRIC_SPARK, at.x + 0.3 * x, at.y + 0.08, at.z + 0.3 * z, 0.4 * x, 0.2 + 0.4 * random.nextDouble(), 0.4 * z);
            if (spark != null) {
                spark.setColor(1, 0.65F + 0.25F * random.nextFloat(), 0.25F);
                spark.setLifetime(5 + random.nextInt(6));
            }
        }
    }

    static void clear() {
        lastSparks = 0;
        lastClick = 0;
    }
}
