package com.akitain.minecartsoverhaul.train;

import com.akitain.minecartsoverhaul.MinecartsOverhaul;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.UUID;

/** Chains couple two carts, one click on each, the way a lead ties a mob to a fence. Axes cut the coupling on the side they hit. */
public final class CouplingTools {
    private static final double REACH = 5.0;
    private static final int AIM_STEPS = 16;
    private static final double AIM_TOLERANCE = 0.15;

    private static final AttachmentType<UUID> CHAINED_CART = AttachmentRegistry.<UUID>builder()
            .syncWith(UUIDUtil.STREAM_CODEC, AttachmentSyncPredicate.all())
            .buildAndRegister(MinecartsOverhaul.id("chained_cart"));

    private CouplingTools() {}

    public static void register() {
        UseEntityCallback.EVENT.register(CouplingTools::use);
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> cutInSight(player, level, hand, hit.getLocation().distanceTo(player.getEyePosition())));
        UseItemCallback.EVENT.register((player, level, hand) -> cutInSight(player, level, hand, player.entityInteractionRange()));
    }

    /** Whether the player has clicked this cart with a chain and still holds the other end. */
    public static boolean holds(Player player, AbstractMinecart cart) {
        return cart.getUUID().equals(player.getAttached(CHAINED_CART))
                && player.isHolding(stack -> stack.is(ItemTags.CHAINS)) && player.distanceTo(cart) <= REACH * 2;
    }

    private static InteractionResult use(Player player, Level level, InteractionHand hand, Entity entity, @Nullable EntityHitResult hit) {
        if (player.isSpectator() || !(entity instanceof AbstractMinecart cart)) return InteractionResult.PASS;
        ItemStack stack = player.getItemInHand(hand);
        boolean cuts = stack.is(ItemTags.AXES) && !Couplings.of(cart).isEmpty();
        if (!cuts && !stack.is(ItemTags.CHAINS)) return InteractionResult.PASS;
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;

        if (cuts) cutNearest(server, player, hand, cart, hit == null ? player.position() : hit.getLocation());
        else chain(server, player, stack, cart);
        return InteractionResult.SUCCESS;
    }

    private static void chain(ServerLevel level, Player player, ItemStack stack, AbstractMinecart cart) {
        UUID held = player.removeAttached(CHAINED_CART);
        if (cart.getUUID().equals(held)) {
            play(level, cart, SoundEvents.CHAIN_FALL);
            return;
        }
        if (held == null || !(level.getEntity(held) instanceof AbstractMinecart first) || first.distanceTo(cart) > REACH) {
            player.setAttached(CHAINED_CART, cart.getUUID());
            play(level, cart, SoundEvents.CHAIN_HIT);
            return;
        }
        boolean coupled = Couplings.couple(level, first, cart, stack.getItem());
        if (coupled) stack.consume(1, player);
        play(level, cart, coupled ? SoundEvents.CHAIN_PLACE : SoundEvents.CHAIN_FALL);
    }

    private static void cutNearest(ServerLevel level, Player player, InteractionHand hand, AbstractMinecart cart, Vec3 hit) {
        Vec3 side = hit.subtract(cart.position());
        Couplings.of(cart).stream()
                .max(Comparator.comparingDouble(coupling -> level.getEntity(coupling.cart()) instanceof Entity other
                        ? other.position().subtract(cart.position()).dot(side) : Double.NEGATIVE_INFINITY))
                .ifPresent(coupling -> cut(level, player, hand, cart, coupling));
    }

    private static void cut(ServerLevel level, Player player, InteractionHand hand, AbstractMinecart cart, Coupling coupling) {
        Couplings.uncouple(level, cart, coupling);
        player.getItemInHand(hand).hurtAndBreak(1, player, hand.asEquipmentSlot());
    }

    // The coupling hangs between two carts, where there is no entity to click and an axe would scrape the rail behind it.
    private static InteractionResult cutInSight(Player player, Level level, InteractionHand hand, double reach) {
        if (player.isSpectator() || !player.getItemInHand(hand).is(ItemTags.AXES)) return InteractionResult.PASS;
        for (AbstractMinecart cart : level.getEntitiesOfClass(AbstractMinecart.class, player.getBoundingBox().inflate(reach + 1.0))) {
            for (Coupling coupling : Couplings.of(cart)) {
                if (!(level.getEntity(coupling.cart()) instanceof AbstractMinecart other) || !looksBetween(player, cart, other, reach)) continue;
                if (level instanceof ServerLevel server) cut(server, player, hand, cart, coupling);
                return InteractionResult.SUCCESS;
            }
        }
        return InteractionResult.PASS;
    }

    private static boolean looksBetween(Player player, AbstractMinecart a, AbstractMinecart b, double reach) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        for (int step = 0; step <= AIM_STEPS; step++) {
            Vec3 point = a.position().lerp(b.position(), (double) step / AIM_STEPS).add(0.0, Couplings.HITCH_HEIGHT, 0.0);
            double distance = point.subtract(eye).dot(look);
            if (distance > 0.0 && distance < reach && eye.add(look.scale(distance)).distanceTo(point) < AIM_TOLERANCE) return true;
        }
        return false;
    }

    private static void play(ServerLevel level, AbstractMinecart cart, SoundEvent sound) {
        level.playSound(null, cart.blockPosition(), sound, SoundSource.NEUTRAL, 1.0F, 1.0F);
    }
}
