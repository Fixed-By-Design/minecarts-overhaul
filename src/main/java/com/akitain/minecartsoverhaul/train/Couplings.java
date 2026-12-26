package com.akitain.minecartsoverhaul.train;

import com.akitain.minecartsoverhaul.MinecartsOverhaul;
import com.akitain.minecartsoverhaul.registry.other.FixedFurnaceMinecartEntity;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.MinecartFurnace;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Couplings between carts. A string of coupled carts, with or without a locomotive, is called a rake. */
public final class Couplings {
    public static final double SPACING = 1.5;
    /** Where couplings hang, above the rail. */
    public static final double HITCH_HEIGHT = 0.3;
    private static final int MAX_PER_CART = 2;
    private static final double SNAP_DISTANCE = 6.0;
    private static final double SLACK = 0.02;
    private static final double STIFFNESS = 0.3;
    private static final double MAX_PULL = 0.3;

    private static final AttachmentType<List<Coupling>> COUPLINGS = AttachmentRegistry.<List<Coupling>>builder()
            .persistent(Coupling.CODEC.listOf())
            .syncWith(Coupling.STREAM_CODEC.apply(ByteBufCodecs.list()), AttachmentSyncPredicate.all())
            .buildAndRegister(MinecartsOverhaul.id("couplings"));

    private static final Set<AbstractMinecart> LOADED = new HashSet<>();

    private Couplings() {}

    public static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof AbstractMinecart cart) LOADED.add(cart);
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (!(entity instanceof AbstractMinecart cart)) return;
            LOADED.remove(cart);
            Entity.RemovalReason reason = cart.getRemovalReason();
            if (reason != null && reason.shouldDestroy()) of(cart).forEach(coupling -> uncouple(level, cart, coupling));
        });
        // Once every cart has moved, otherwise the gaps measured would depend on which one ticks first.
        ServerTickEvents.END_LEVEL_TICK.register(level -> List.copyOf(LOADED).stream()
                .filter(cart -> cart.level() == level)
                .forEach(cart -> pull(level, cart)));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> LOADED.clear());
    }

    public static List<Coupling> of(AbstractMinecart cart) {
        return cart.getAttachedOrElse(COUPLINGS, List.of());
    }

    /** The carts coupled to this one, leaving out those that are not loaded. */
    public static List<AbstractMinecart> neighbours(AbstractMinecart cart) {
        List<AbstractMinecart> neighbours = new ArrayList<>(MAX_PER_CART);
        for (Coupling coupling : of(cart)) {
            if (cart.level().getEntity(coupling.cart()) instanceof AbstractMinecart neighbour) neighbours.add(neighbour);
        }
        return neighbours;
    }

    public static boolean areCoupled(AbstractMinecart a, AbstractMinecart b) {
        return of(a).stream().anyMatch(coupling -> coupling.cart().equals(b.getUUID()));
    }

    /** Every cart held together with this one, itself first. */
    public static Set<AbstractMinecart> rake(AbstractMinecart cart) {
        Set<AbstractMinecart> rake = new LinkedHashSet<>();
        Deque<AbstractMinecart> queue = new ArrayDeque<>(List.of(cart));
        while (!queue.isEmpty()) {
            AbstractMinecart next = queue.poll();
            if (rake.add(next)) queue.addAll(neighbours(next));
        }
        return rake;
    }

    public static boolean couple(ServerLevel level, AbstractMinecart a, AbstractMinecart b, Item chain) {
        if (!canCouple(level, a, b)) return false;
        add(a, new Coupling(b.getUUID(), chain));
        add(b, new Coupling(a.getUUID(), chain));
        return true;
    }

    private static boolean canCouple(ServerLevel level, AbstractMinecart a, AbstractMinecart b) {
        if (neighbours(a).size() >= MAX_PER_CART || neighbours(b).size() >= MAX_PER_CART) return false;
        Set<AbstractMinecart> rake = rake(a);
        if (rake.contains(b)) return false;
        rake.addAll(rake(b));
        long locomotives = rake.stream().filter(MinecartFurnace.class::isInstance).count();
        return locomotives <= 1 && rake.size() - locomotives <= level.getGameRules().get(TrainRules.MAX_TRAIN_CARTS);
    }

    // Carts destroyed while this one was unloaded leave a dead coupling behind: make room by dropping those.
    private static void add(AbstractMinecart cart, Coupling coupling) {
        List<Coupling> couplings = new ArrayList<>(of(cart));
        couplings.removeIf(old -> cart.level().getEntity(old.cart()) == null);
        couplings.add(coupling);
        cart.setAttached(COUPLINGS, List.copyOf(couplings));
    }

    private static void remove(AbstractMinecart cart, Entity other) {
        List<Coupling> left = of(cart).stream().filter(coupling -> !coupling.cart().equals(other.getUUID())).toList();
        cart.setAttached(COUPLINGS, left.isEmpty() ? null : left);
    }

    public static void uncouple(ServerLevel level, AbstractMinecart cart, Coupling coupling) {
        if (!(level.getEntity(coupling.cart()) instanceof AbstractMinecart other)) {
            cart.setAttached(COUPLINGS, of(cart).stream().filter(kept -> !kept.equals(coupling)).toList());
            return;
        }
        remove(cart, other);
        remove(other, cart);
        forgetBanner(cart);
        forgetBanner(other);
        Vec3 middle = cart.position().lerp(other.position(), 0.5);
        level.playSound(null, middle.x, middle.y, middle.z, coupling.isRope() ? SoundEvents.LEAD_BREAK : SoundEvents.CHAIN_BREAK, SoundSource.NEUTRAL, 1.0F, 1.0F);
        if (coupling.isRope() || !level.getGameRules().get(GameRules.ENTITY_DROPS)) return;
        level.addFreshEntity(new ItemEntity(level, middle.x, middle.y + 0.5, middle.z, new ItemStack(coupling.chain())));
    }

    private static void forgetBanner(AbstractMinecart cart) {
        Set<AbstractMinecart> rake = rake(cart);
        if (rake.stream().noneMatch(MinecartFurnace.class::isInstance)) rake.forEach(member -> TrainBanner.follow(member, ItemStack.EMPTY));
    }

    /** Keeps a cart and its neighbours at the right distance. Each pair is handled once, by the lower UUID of the two. */
    private static void pull(ServerLevel level, AbstractMinecart cart) {
        for (Coupling coupling : of(cart)) {
            if (cart.getUUID().compareTo(coupling.cart()) >= 0) continue;
            if (!(level.getEntity(coupling.cart()) instanceof AbstractMinecart other)) continue;
            if (cart.distanceTo(other) > SNAP_DISTANCE) uncouple(level, cart, coupling);
            else pullTogether(cart, other);
        }
    }

    // Both carts end up at the same speed, plus what it takes to close the gap. A cart driven by its locomotive does not give way.
    private static void pullTogether(AbstractMinecart a, AbstractMinecart b) {
        boolean aYields = yields(a);
        boolean bYields = yields(b);
        if (!aYields && !bYields) return;

        Vec3 towardsB = b.position().subtract(a.position()).horizontal().normalize();
        double gap = a.distanceTo(b) - SPACING;
        double closing = Math.abs(gap) < SLACK ? 0.0 : Mth.clamp(gap * STIFFNESS, -MAX_PULL, MAX_PULL);
        double drift = b.getDeltaMovement().subtract(a.getDeltaMovement()).dot(towardsB);
        Vec3 impulse = towardsB.scale((drift + closing) * (aYields && bYields ? 0.5 : 1.0));
        if (aYields) a.setDeltaMovement(a.getDeltaMovement().add(impulse));
        if (bYields) b.setDeltaMovement(b.getDeltaMovement().subtract(impulse));
    }

    private static boolean yields(AbstractMinecart cart) {
        return !(cart instanceof MinecartFurnace) && !FixedFurnaceMinecartEntity.isDriven(cart);
    }
}
