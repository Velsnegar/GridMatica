package com.github.lunatrius.schematica.wand;

import com.github.lunatrius.schematica.Schematica;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.function.BiConsumer;

/** What the player asks of the wand in the main hand. Clicks on blocks are ordinary clicks, which the game sends itself. */
public final class WandNetwork {
    private WandNetwork() {}

    /** The block to place from now on. */
    public record Choose(Block block) implements CustomPacketPayload {
        public static final Type<Choose> TYPE = payloadType("wand_choose");
        static final StreamCodec<RegistryFriendlyByteBuf, Choose> CODEC = ByteBufCodecs.registry(Registries.BLOCK).map(Choose::new, Choose::block);

        @Override
        public Type<Choose> type() {
            return TYPE;
        }
    }

    public record Resize(int size) implements CustomPacketPayload {
        public static final Type<Resize> TYPE = payloadType("wand_size");
        static final StreamCodec<ByteBuf, Resize> CODEC = ByteBufCodecs.VAR_INT.map(Resize::new, Resize::size);

        @Override
        public Type<Resize> type() {
            return TYPE;
        }
    }

    public record TakeBack() implements CustomPacketPayload {
        public static final Type<TakeBack> TYPE = payloadType("wand_undo");
        static final StreamCodec<ByteBuf, TakeBack> CODEC = StreamCodec.unit(new TakeBack());

        @Override
        public Type<TakeBack> type() {
            return TYPE;
        }
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> payloadType(final String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Schematica.MODID, name));
    }

    /** Clients can send anything at any time, so all of it is checked here. */
    private static void withWand(final ServerPlayer player, final BiConsumer<ServerPlayer, ItemStack> action) {
        if (player.isAlive() && !player.isSpectator() && WandItem.isWand(player.getMainHandItem())) {
            action.accept(player, player.getMainHandItem());
        }
    }

    public static void register(final RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional()
                .playToServer(Choose.TYPE, Choose.CODEC, (payload, context) -> withWand((ServerPlayer) context.player(), (player, wand) -> {
                    if (WandRules.canChoose(payload.block())) {
                        WandItem.setBlock(wand, payload.block());
                    }
                }))
                .playToServer(Resize.TYPE, Resize.CODEC, (payload, context) -> withWand((ServerPlayer) context.player(),
                        (player, wand) -> WandItem.setSize(wand, Math.min(payload.size(), WandItem.maxSize(player)))))
                .playToServer(TakeBack.TYPE, TakeBack.CODEC, (payload, context) -> withWand((ServerPlayer) context.player(), (player, wand) -> WandSwap.undo(player)));
    }
}
