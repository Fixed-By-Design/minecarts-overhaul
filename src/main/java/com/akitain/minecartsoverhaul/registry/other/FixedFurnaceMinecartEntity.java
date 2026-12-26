package com.akitain.minecartsoverhaul.registry.other;

import com.akitain.minecartsoverhaul.network.TrainPayload;
import com.akitain.minecartsoverhaul.registry.block.Track;
import com.akitain.minecartsoverhaul.train.Coupling;
import com.akitain.minecartsoverhaul.train.Couplings;
import com.akitain.minecartsoverhaul.train.StationStop;
import com.akitain.minecartsoverhaul.train.TrainBanner;
import com.akitain.minecartsoverhaul.train.TrainRules;
import com.akitain.minecartsoverhaul.train.TrainTickets;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.players.PlayerList;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecartContainer;
import net.minecraft.world.entity.vehicle.minecart.MinecartChest;
import net.minecraft.world.entity.vehicle.minecart.MinecartFurnace;
import net.minecraft.world.entity.vehicle.minecart.MinecartHopper;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class FixedFurnaceMinecartEntity extends MinecartFurnace {

    private static final int FUEL_PULL_THRESHOLD = 100;
    private static final int FUEL_CAP = 32000;
    private static final double BROADCAST_RANGE = 100.0;
    private static final int HEARTBEAT_TICKS = 20;
    private static final double SNAP_DISTANCE_SQR = 4.0;
    private static final double DISCONNECT_DISTANCE_SQR = 9.0;
    private static final double GROUND_STOP_THRESHOLD = 0.01;
    private static final double PROPULSION_PER_TICK = 1.0 / 40.0;
    // Weight compared to the locomotive's own. It slows acceleration and climbing, never the top speed.
    private static final double CART_WEIGHT = 0.5;
    private static final double CARGO_WEIGHT = 0.25;
    private static final double SLOPE_PULL = 0.01;
    private static final double EMPTY_HORIZONTAL_DECAY = 0.75;
    // Negative age triggers ExperimentalMinecartControllerMixin.getSpeedRetention to coast at 0.975
    // so a freshly dropped trailer decays smoothly instead of snapping to vanilla retention.
    private static final int DISCONNECT_AGE_OFFSET = -50;
    // Bumps the cart past the 60-tick auto-cleanup window faster when it has clearly fallen behind.
    private static final int DRIFT_AGE_OFFSET = 10;
    // Matches the age at which a frozen trailer drops its train tags and rolls free on its own.
    private static final int RESTORE_TIMEOUT_TICKS = 60;
    // Skip re-attach scanning right after a portal so a locomotive doesn't grab carts mid-teleport.
    private static final int PORTAL_COOLDOWN_GUARD = 6;
    // A train resting in a station stays loaded this long, so a departure signal can reach it with nobody around.
    private static final int STATION_WAIT_TICKS = 1200;
    private static final String TAG_TRAIN = "train";
    private static final String TAG_TRAIN_MOVE = "trainMove";
    private static final String TAG_TRAIN_TP = "trainTP";

    // train[0] is always this locomotive; trailers follow in order.
    private final ArrayList<AbstractMinecart> train = new ArrayList<>();
    // Restored from NBT on load and applied once every trailer's chunk has loaded its entities.
    private final ArrayList<UUID> pendingTrailerUuids = new ArrayList<>();
    private int restoreWaitTicks;
    private int fuel;
    private double trainWeight = 1.0;
    private int restingTicks = STATION_WAIT_TICKS;
    private boolean onLitActivatorRail;
    // Sentinel set externally by ExperimentalMinecartControllerMixin when the cart enters a powered rail:
    //  1 = rail powered, -1 = rail unpowered, 0 = nothing pending. Consumed once per tick.
    public int powerRailSetLit = 0;

    public FixedFurnaceMinecartEntity(EntityType<? extends MinecartFurnace> entityType, Level world) {
        super(entityType, world);
    }

    public ArrayList<AbstractMinecart> getTrain() {
        return train;
    }

    /** Whether a locomotive sets the position of this cart every tick. */
    public static boolean isDriven(AbstractMinecart cart) {
        return cart.entityTags().contains(TAG_TRAIN);
    }

    public void setTrain(ArrayList<UUID> trainUuids) {
        if (trainUuids.isEmpty()) return;
        train.clear();
        for (UUID uuid : trainUuids) {
            if (this.level().getEntity(uuid) instanceof AbstractMinecart minecart) train.add(minecart);
        }
    }

    public static void sendToAround(PlayerList playerManager, @Nullable Player player,
                                    double x, double y, double z, double distance,
                                    ResourceKey<Level> worldKey, CustomPacketPayload payload) {
        double rangeSqr = distance * distance;
        for (ServerPlayer recipient : playerManager.getPlayers()) {
            if (recipient == player) continue;
            if (recipient.level().dimension() != worldKey) continue;
            double dx = x - recipient.getX();
            double dy = y - recipient.getY();
            double dz = z - recipient.getZ();
            if (dx * dx + dy * dy + dz * dz >= rangeSqr) continue;
            ServerPlayNetworking.send(recipient, payload);
        }
    }

    @Override
    public void tick() {
        if (this.level() instanceof ServerLevel serverWorld) {
            if (isWaitingForTrailers(serverWorld)) return;
            restorePendingTrain(serverWorld);
            broadcastIfHeartbeat(serverWorld);
            restingTicks = hasFuel() ? 0 : Math.min(restingTicks + 1, STATION_WAIT_TICKS);
            if (restingTicks < STATION_WAIT_TICKS) TrainTickets.keepLoaded(serverWorld, this);
        }

        super.tick();

        if (this.level() instanceof ServerLevel serverWorld) {
            ensureTrainContainsSelf();
            autoPullFuelFromFirstTrailer();
            applyPoweredRailLitToggle();
            consumeFuelAndUpdateLit();
            cullDisconnectedTrailers(serverWorld);
            runTrainCascade(serverWorld);
        }

        emitSmokeWhenLit();
    }

    // Trailers in a neighbouring chunk can load a few ticks later: hold the locomotive instead of leaving them behind.
    private boolean isWaitingForTrailers(ServerLevel world) {
        boolean allLoaded = pendingTrailerUuids.stream().allMatch(uuid -> world.getEntity(uuid) != null);
        return !allLoaded && restoreWaitTicks++ < RESTORE_TIMEOUT_TICKS;
    }

    private void restorePendingTrain(ServerLevel world) {
        if (pendingTrailerUuids.isEmpty()) return;
        train.clear();
        train.add(this);
        for (UUID uuid : pendingTrailerUuids) {
            Entity entity = world.getEntity(uuid);
            if (!(entity instanceof AbstractMinecart minecart)) continue;
            BlockState state = world.getBlockState(minecart.getCurrentBlockPosOrRailBelow());
            minecart.setOnRails(BaseRailBlock.isRail(state));
            minecart.addTag(TAG_TRAIN);
            minecart.addTag(TAG_TRAIN_MOVE);
            minecart.tickCount = 0;
            // Trains saved before couplings existed.
            if (!Couplings.areCoupled(train.getLast(), minecart)) Couplings.couple(world, train.getLast(), minecart, Coupling.ROPE);
            train.add(minecart);
        }
        pendingTrailerUuids.clear();
        broadcastTrain(world);
    }

    private void broadcastIfHeartbeat(ServerLevel world) {
        if (world.getGameTime() % HEARTBEAT_TICKS != 0) return;
        broadcastTrain(world);
        refreshTrailers();
    }

    private void refreshTrailers() {
        ItemStack banner = TrainBanner.flownBy(this);
        trainWeight = 1.0;
        for (AbstractMinecart cart : Couplings.rake(this)) {
            if (cart == this) continue;
            TrainBanner.follow(cart, banner);
            trainWeight += CART_WEIGHT + CARGO_WEIGHT * cargoShare(cart);
        }
    }

    private static double cargoShare(AbstractMinecart trailer) {
        return trailer instanceof AbstractMinecartContainer container ? AbstractContainerMenu.getRedstoneSignalFromContainer(container) / 15.0 : 0.0;
    }

    private void ensureTrainContainsSelf() {
        if (train.isEmpty()) train.add(this);
    }

    private void autoPullFuelFromFirstTrailer() {
        if (train.size() <= 1 || fuel >= FUEL_PULL_THRESHOLD) return;
        NonNullList<ItemStack> inv = trailerInventory(train.get(1));
        if (inv == null) return;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.get(i);
            if (!this.level().fuelValues().isFuel(stack)) continue;
            int burnTicks = this.level().fuelValues().burnDuration(stack);
            if (stack.is(Items.LAVA_BUCKET)) {
                inv.set(i, Items.BUCKET.getDefaultInstance());
            } else {
                stack.shrink(1);
            }
            fuel += burnTicks;
            return;
        }
    }

    @Nullable
    private static NonNullList<ItemStack> trailerInventory(AbstractMinecart trailer) {
        if (trailer instanceof MinecartChest chest) return chest.getItemStacks();
        if (trailer instanceof MinecartHopper hopper) return hopper.getItemStacks();
        return null;
    }

    private void applyPoweredRailLitToggle() {
        if (powerRailSetLit == 0) return;
        if (fuel > 0) this.setHasFuel(powerRailSetLit == 1);
        powerRailSetLit = 0;
    }

    private void consumeFuelAndUpdateLit() {
        if (fuel > 0 && this.hasFuel()) fuel--;
        if (fuel <= 0) this.setHasFuel(false);
    }

    private void runTrainCascade(ServerLevel world) {
        AbstractMinecart probe = createProbe(world);
        placeProbeAt(probe, this);
        probe.setDeltaMovement(reverseYawVector(probe.getYRot(), Couplings.SPACING));

        // stillOnRail latches false the moment any trailer is off-track so the rest of the chain
        // takes the off-rail branch in the same tick (avoids a half-on/half-off snake).
        // cascadeContinues latches false when a trailer drifts past the snap radius so the
        // remainder keeps its own momentum for one tick instead of being snapped forward.
        boolean stillOnRail = true;
        boolean cascadeContinues = true;
        for (int i = 1; i < train.size(); i++) {
            AbstractMinecart trailer = train.get(i);
            AbstractMinecart prev = train.get(i - 1);
            trailer.removeTag(TAG_TRAIN_MOVE);
            if (cascadeContinues) {
                CascadeStep step = cascadeOneTrailer(world, trailer, probe, stillOnRail);
                stillOnRail = step.stillOnRail;
                cascadeContinues = step.cascadeContinues;
            }
            if (trailer.position().distanceToSqr(prev.position()) > DISCONNECT_DISTANCE_SQR) {
                trailer.tickCount += DRIFT_AGE_OFFSET;
            }
        }

        if (this.getPortalCooldown() < PORTAL_COOLDOWN_GUARD) {
            if (onLitActivatorRail) coupleCartsBehind(world, probe);
            attachCoupledCarts(world, probe);
        }
        onLitActivatorRail = false;
        probe.remove(Entity.RemovalReason.DISCARDED);
    }

    private record CascadeStep(boolean stillOnRail, boolean cascadeContinues) {}

    private CascadeStep cascadeOneTrailer(ServerLevel world, AbstractMinecart trailer,
                                          AbstractMinecart probe, boolean stillOnRail) {
        BlockState state = world.getBlockState(trailer.getCurrentBlockPosOrRailBelow());
        boolean trailerOnRail = BaseRailBlock.isRail(state);
        trailer.setOnRails(trailerOnRail);
        boolean nowOnRail = stillOnRail && trailerOnRail;
        int previousAge = trailer.tickCount;
        trailer.tickCount = 0;

        if (!nowOnRail) {
            trailer.tick();
            applyYawAlignedHorizontalSpeed(trailer, this.getDeltaMovement().horizontalDistance());
            trailer.addTag(TAG_TRAIN_MOVE);
            return new CascadeStep(false, true);
        }

        trailer.addTag(TAG_TRAIN_MOVE);
        trailer.getBehavior().moveAlongTrack(world);

        if (!this.isOnRails()) {
            applyYawAlignedHorizontalSpeed(trailer, this.getDeltaMovement().horizontalDistance());
            return new CascadeStep(true, true);
        }

        probe.getBehavior().moveAlongTrack(world);
        if (trailer.position().distanceToSqr(probe.position()) >= SNAP_DISTANCE_SQR) {
            trailer.tickCount = previousAge + DRIFT_AGE_OFFSET;
            return new CascadeStep(true, false);
        }

        snapTrailerToProbe(trailer, probe);
        return new CascadeStep(true, true);
    }

    private static AbstractMinecart createProbe(ServerLevel world) {
        AbstractMinecart probe = new MinecartChest(EntityType.CHEST_MINECART, world);
        probe.noPhysics = true;
        probe.addTag(TAG_TRAIN);
        return probe;
    }

    private void snapTrailerToProbe(AbstractMinecart trailer, AbstractMinecart probe) {
        trailer.setPos(probe.position());
        trailer.setXRot(probe.getXRot());
        trailer.setYRot((probe.getYRot() + 360) % 360);
        Vec3 horizontal = probe.getDeltaMovement().horizontal().normalize()
                .scale(-this.getDeltaMovement().horizontalDistance());
        trailer.setDeltaMovement(horizontal.x, trailer.getDeltaMovement().y, horizontal.z);
    }

    private void applyYawAlignedHorizontalSpeed(AbstractMinecart m, double speed) {
        Vec3 horizontal = forwardYawVector(m.getYRot(), speed);
        m.setDeltaMovement(horizontal.x, m.getDeltaMovement().y, horizontal.z);
    }

    private static Vec3 reverseYawVector(float yawDeg, double magnitude) {
        return new Vec3(-magnitude, 0, 0).yRot((float) (yawDeg * Math.PI / 180f));
    }

    private static Vec3 forwardYawVector(float yawDeg, double magnitude) {
        return new Vec3(1, 0, 0).yRot((float) (yawDeg * Math.PI / 180f))
                .horizontal().normalize().scale(magnitude);
    }

    private void broadcastTrain(ServerLevel world) {
        ArrayList<UUID> ids = new ArrayList<>(train.size());
        for (AbstractMinecart m : train) ids.add(m.getUUID());
        TrainPayload payload = new TrainPayload(ids);
        sendToAround(world.getServer().getPlayerList(), null,
                this.getX(), this.getY(), this.getZ(),
                BROADCAST_RANGE, world.dimension(), payload);
    }

    private void placeProbeAt(AbstractMinecart probe, AbstractMinecart anchor) {
        probe.setPos(anchor.position());
        probe.setOnRails(true);
        probe.setXRot(anchor.getXRot());
        probe.setYRot((anchor.getYRot() + 360) % 360);
        probe.setDeltaMovement(anchor.getDeltaMovement());
    }

    @Override
    public void activateMinecart(ServerLevel level, int x, int y, int z, boolean powered) {
        onLitActivatorRail = powered;
    }

    private void coupleCartsBehind(ServerLevel world, AbstractMinecart probe) {
        AbstractMinecart last = train.getLast();
        if (!last.isOnRails()) return;
        moveProbeBehind(world, probe, last);
        candidatesIn(world, probe.getBoundingBox().deflate(0.2)).stream()
                .filter(this::isOnRail)
                .findFirst()
                .ifPresent(cart -> Couplings.couple(world, last, cart, Coupling.ROPE));
    }

    private void attachCoupledCarts(ServerLevel world, AbstractMinecart probe) {
        while (train.size() < maxTrainSize(world)) {
            AbstractMinecart last = train.getLast();
            AbstractMinecart next = nextCoupledCart(last);
            if (next == null || !last.isOnRails() || !isOnRail(next)) return;
            moveProbeBehind(world, probe, last);
            if (next.position().distanceToSqr(probe.position()) >= SNAP_DISTANCE_SQR) return;
            attachTrailer(next, probe);
        }
    }

    // Carts coupled in front of the locomotive are pushed by the coupling itself, see Couplings.pull.
    @Nullable
    private AbstractMinecart nextCoupledCart(AbstractMinecart last) {
        for (AbstractMinecart cart : Couplings.neighbours(last)) {
            if (cart instanceof MinecartFurnace || isDriven(cart)) continue;
            if (last == this && cart.position().subtract(this.position()).dot(forward()) > 0.0) continue;
            return cart;
        }
        return null;
    }

    private void moveProbeBehind(ServerLevel world, AbstractMinecart probe, AbstractMinecart cart) {
        placeProbeAt(probe, cart);
        probe.setDeltaMovement(reverseYawVector(probe.getYRot(), Couplings.SPACING));
        probe.getBehavior().moveAlongTrack(world);
    }

    private static int maxTrainSize(ServerLevel world) {
        return world.getGameRules().get(TrainRules.MAX_TRAIN_CARTS) + 1;
    }

    private List<AbstractMinecart> candidatesIn(ServerLevel world, net.minecraft.world.phys.AABB box) {
        return world.getEntitiesOfClass(AbstractMinecart.class, box,
                e -> e != null
                        && !(e instanceof MinecartFurnace)
                        && !e.entityTags().contains(TAG_TRAIN));
    }

    private boolean isOnRail(AbstractMinecart m) {
        return BaseRailBlock.isRail(this.level().getBlockState(m.getCurrentBlockPosOrRailBelow()));
    }

    private void attachTrailer(AbstractMinecart trailer, AbstractMinecart anchor) {
        trailer.setOnRails(true);
        trailer.addTag(TAG_TRAIN);
        trailer.addTag(TAG_TRAIN_MOVE);
        // +0.1 on Y nudges the trailer off the rail surface so the next physics tick reseats it
        // cleanly instead of clipping into the block below.
        trailer.setDeltaMovement(train.get(train.size() - 1).getDeltaMovement().add(0, 0.1, 0));
        trailer.setPos(anchor.position());
        trailer.setXRot(anchor.getXRot());
        if (trailer instanceof DispencerMinecartEntity dispenser) {
            float yawDelta = trailer.getYRot() - anchor.getYRot();
            if (Math.acos(Math.cos(yawDelta)) > Math.PI / 2) dispenser.setDispenseFlipped(!dispenser.isDispenseFlipped());
        }
        trailer.setYRot((anchor.getYRot() + 360) % 360);
        trailer.tickCount = 0;
        train.add(trailer);
        refreshTrailers();
        trailer.level().playSound(trailer, trailer.blockPosition(),
                SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    private void cullDisconnectedTrailers(ServerLevel world) {
        for (int i = 1; i < train.size(); i++) {
            if (Couplings.areCoupled(train.get(i - 1), train.get(i)) && !shouldDisconnect(train.get(i))) continue;
            dropRope(world, train.get(i - 1), train.get(i));
            while (train.size() > i) {
                AbstractMinecart dropped = train.get(i);
                dropped.removeTag(TAG_TRAIN);
                dropped.removeTag(TAG_TRAIN_MOVE);
                TrainBanner.follow(dropped, ItemStack.EMPTY);
                dropped.tickCount = DISCONNECT_AGE_OFFSET;
                world.playSound(dropped, dropped.blockPosition(), SoundEvents.BAMBOO_BREAK,
                        SoundSource.BLOCKS, 1.0F, 1.0F);
                train.remove(i);
            }
            refreshTrailers();
            return;
        }
    }

    // Chains hold on to a cart that left the rails, ropes do not.
    private static void dropRope(ServerLevel world, AbstractMinecart cart, AbstractMinecart lost) {
        Couplings.of(cart).stream()
                .filter(coupling -> coupling.isRope() && coupling.cart().equals(lost.getUUID()))
                .findFirst()
                .ifPresent(coupling -> Couplings.uncouple(world, cart, coupling));
    }

    private static boolean shouldDisconnect(@Nullable AbstractMinecart trailer) {
        if (trailer == null) return true;
        if (trailer.isRemoved()) return true;
        if (trailer.onGround() && trailer.getDeltaMovement().horizontalDistance() < GROUND_STOP_THRESHOLD) return true;
        return !trailer.entityTags().contains(TAG_TRAIN);
    }

    private void emitSmokeWhenLit() {
        if (!this.hasFuel() || this.random.nextInt(4) != 0) return;
        this.level().addParticle(ParticleTypes.LARGE_SMOKE,
                this.getX(), this.getY() + 0.8, this.getZ(), 0.0, 0.0, 0.0);
    }

    @Override
    protected Vec3 applyNaturalSlowdown(Vec3 velocity) {
        if (!this.hasFuel()) return velocity.multiply(EMPTY_HORIZONTAL_DECAY, 0.0, EMPTY_HORIZONTAL_DECAY);
        return velocity.add(forward().scale(PROPULSION_PER_TICK / trainWeight));
    }

    private Vec3 forward() {
        return forwardYawVector((this.getYRot() + 360) % 360, 1.0);
    }

    // Proportional to speed: a climb wears a heavy train down to a crawl but never sends it backwards.
    public static Vec3 applySlope(Vec3 velocity, RailShape shape) {
        Direction uphill = Track.uphill(shape);
        if (uphill == null) return velocity;
        return velocity.subtract(uphill.getUnitVec3().scale(velocity.horizontalDistance() * SLOPE_PULL));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput view) {
        super.addAdditionalSaveData(view);
        view.putShort("Fuel", (short) this.fuel);
        List<UUID> trailers = trailerUuids();
        view.putShort("TrainLength", (short) (trailers.size() + 1));
        for (int i = 0; i < trailers.size(); i++) {
            view.putString("Train" + (i + 1), trailers.get(i).toString());
        }
        view.putBoolean("Lit", hasFuel());
    }

    // A save made while still waiting for trailers must not forget them.
    private List<UUID> trailerUuids() {
        if (!pendingTrailerUuids.isEmpty()) return pendingTrailerUuids;
        return train.stream().skip(1).map(Entity::getUUID).toList();
    }

    @Override
    protected void readAdditionalSaveData(ValueInput view) {
        super.readAdditionalSaveData(view);
        this.fuel = view.getShortOr("Fuel", (short) 0);
        int len = view.getShortOr("TrainLength", (short) 0);
        for (int i = 1; i < len; i++) {
            String raw = view.getStringOr("Train" + i, "");
            if (raw.isEmpty()) continue;
            pendingTrailerUuids.add(UUID.fromString(raw));
        }
        setHasFuel(view.getBooleanOr("Lit", false));
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
        ItemStack stack = player.getItemInHand(hand);
        if (TrainBanner.isBanner(stack)) return flyBanner(player, stack);
        if (stack.is(Items.SHEARS) && !TrainBanner.flownBy(this).isEmpty()) return cutBanner(player, hand, stack);
        if (fuel > 0) this.setHasFuel(true);
        if (!this.level().fuelValues().isFuel(stack)) return InteractionResult.SUCCESS;
        int burnTicks = this.level().fuelValues().burnDuration(stack);
        if (fuel + burnTicks > FUEL_CAP) return InteractionResult.SUCCESS;
        fuel += burnTicks;
        this.setHasFuel(true);
        if (stack.is(Items.LAVA_BUCKET)) {
            if (player.hasInfiniteMaterials()) return InteractionResult.SUCCESS;
            ItemStack swapped = ItemUtils.createFilledResult(stack, player, Items.BUCKET.getDefaultInstance());
            player.setItemInHand(hand, swapped);
            return InteractionResult.SUCCESS;
        }
        stack.consume(1, player);
        return InteractionResult.SUCCESS;
    }

    private InteractionResult flyBanner(Player player, ItemStack stack) {
        if (!(this.level() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        dropBanner(level);
        TrainBanner.fly(this, stack.copyWithCount(1));
        stack.consume(1, player);
        refreshTrailers();
        level.playSound(null, this.blockPosition(), SoundEvents.WOOL_PLACE, SoundSource.NEUTRAL, 1.0F, 1.0F);
        return InteractionResult.SUCCESS;
    }

    private InteractionResult cutBanner(Player player, InteractionHand hand, ItemStack shears) {
        if (!(this.level() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        dropBanner(level);
        refreshTrailers();
        shears.hurtAndBreak(1, player, hand.asEquipmentSlot());
        level.playSound(null, this.blockPosition(), SoundEvents.SHEARS_SNIP, SoundSource.NEUTRAL, 1.0F, 1.0F);
        return InteractionResult.SUCCESS;
    }

    private void dropBanner(ServerLevel level) {
        ItemStack banner = TrainBanner.flownBy(this);
        if (!banner.isEmpty()) this.spawnAtLocation(level, banner);
        TrainBanner.fly(this, ItemStack.EMPTY);
    }

    @Override
    public void destroy(ServerLevel level, Item dropItem) {
        if (level.getGameRules().get(GameRules.ENTITY_DROPS)) dropBanner(level);
        super.destroy(level, dropItem);
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        for (AbstractMinecart trailer : train) {
            if (trailer == null) continue;
            trailer.removeTag(TAG_TRAIN);
            trailer.removeTag(TAG_TRAIN_MOVE);
            TrainBanner.follow(trailer, ItemStack.EMPTY);
        }
        super.remove(reason);
    }

    @Override
    public Entity teleport(TeleportTransition teleportTarget) {
        if (this.level() instanceof ServerLevel serverWorld) {
            serverWorld.resetEmptyTime();
            serverWorld.getChunkSource().addTicketWithRadius(TicketType.PORTAL,
                    ChunkPos.containing(this.blockPosition()), 3);
        }
        for (AbstractMinecart trailer : train) {
            if (trailer == null) continue;
            trailer.removeTag(TAG_TRAIN);
            trailer.removeTag(TAG_TRAIN_MOVE);
            TrainBanner.follow(trailer, ItemStack.EMPTY);
            trailer.addTag(TAG_TRAIN_TP);
        }
        train.clear();
        return super.teleport(teleportTarget);
    }

    private Vec3 heading() {
        Vec3 movement = this.getDeltaMovement().horizontal();
        return movement.lengthSqr() > 1.0E-6 ? movement : forward();
    }

    @Override
    protected double getMaxSpeed(ServerLevel world) {
        return Math.min(super.getMaxSpeed(world), StationStop.speedLimit(world, this, heading()));
    }
}
