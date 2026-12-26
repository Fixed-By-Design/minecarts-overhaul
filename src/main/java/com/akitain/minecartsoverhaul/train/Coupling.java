package com.akitain.minecartsoverhaul.train;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.UUID;

/** Ties a cart to another one. Couplings made by an activator rail use {@link #ROPE} and give nothing back when cut. */
public record Coupling(UUID cart, Item chain) {
    public static final Item ROPE = Items.AIR;

    public static final Codec<Coupling> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("cart").forGetter(Coupling::cart),
            BuiltInRegistries.ITEM.byNameCodec().optionalFieldOf("chain", ROPE).forGetter(Coupling::chain)
    ).apply(instance, Coupling::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, Coupling> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, Coupling::cart,
            ByteBufCodecs.registry(Registries.ITEM), Coupling::chain,
            Coupling::new);

    public boolean isRope() {
        return chain == ROPE;
    }
}
