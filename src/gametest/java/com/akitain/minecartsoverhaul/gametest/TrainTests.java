package com.akitain.minecartsoverhaul.gametest;

import com.akitain.minecartsoverhaul.registry.other.FixedFurnaceMinecartEntity;
import com.akitain.minecartsoverhaul.train.Couplings;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.MinecartChest;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

import static com.akitain.minecartsoverhaul.gametest.Tracks.LINE;
import static com.akitain.minecartsoverhaul.gametest.Tracks.cap;
import static com.akitain.minecartsoverhaul.gametest.Tracks.cart;
import static com.akitain.minecartsoverhaul.gametest.Tracks.chain;
import static com.akitain.minecartsoverhaul.gametest.Tracks.line;
import static com.akitain.minecartsoverhaul.gametest.Tracks.loco;
import static com.akitain.minecartsoverhaul.gametest.Tracks.runningTrain;
import static com.akitain.minecartsoverhaul.gametest.Tracks.track;

public final class TrainTests {
    // Tests run at random coordinates, millions of blocks out, where rounding errors on rail edges are the largest.
    @GameTest(structure = LINE)
    public void trainsStartFromAnyPointOfARail(GameTestHelper h) {
        line(h, Blocks.RAIL);
        for (double x = 10; x < 30; x += 0.5) {
            FixedFurnaceMinecartEntity loco = runningTrain(h, x, 0, 4);
            loco.tick();
            List<AbstractMinecart> train = List.copyOf(loco.getTrain());
            for (int t = 0; t < 50; t++) train.forEach(AbstractMinecart::tick);
            boolean whole = train.size() == 5;
            for (int i = 1; i < train.size(); i++) whole &= Math.abs(train.get(i - 1).getX() - train.get(i).getX() - 1.5) < 0.01;
            train.forEach(AbstractMinecart::discard);
            h.assertTrue(whole, "train starting at " + x + " keeps its carts in line");
        }
        h.succeed();
    }

    @GameTest
    public void fuelCapKeepsItem(GameTestHelper h) {
        track(h, Blocks.RAIL);
        FixedFurnaceMinecartEntity loco = loco(h, 4);
        loco.load(TagValueInput.create(ProblemReporter.DISCARDING, h.getLevel().registryAccess(), withFuel(h, loco, 20000)));
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COAL_BLOCK, 3));
        loco.interact(p, InteractionHand.MAIN_HAND, Vec3.ZERO);
        h.assertValueEqual(p.getMainHandItem().getCount(), 3, "coal block not eaten above the cap");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LAVA_BUCKET));
        loco.load(TagValueInput.create(ProblemReporter.DISCARDING, h.getLevel().registryAccess(), withFuel(h, loco, 0)));
        loco.interact(p, InteractionHand.MAIN_HAND, Vec3.ZERO);
        h.assertTrue(p.getMainHandItem().is(Items.BUCKET), "lava bucket returns a bucket");
        h.succeed();
    }

    @GameTest(maxTicks = 60)
    public void destroyingLocoFreesTrailers(GameTestHelper h) {
        track(h, Blocks.RAIL);
        FixedFurnaceMinecartEntity loco = loco(h, 4.5);
        chain(h, loco, cart(h, EntityType.CHEST_MINECART, 3.0));
        h.runAfterDelay(10, () -> {
            h.assertTrue(loco.getTrain().size() > 1, "setup: train size " + loco.getTrain().size());
            AbstractMinecart trailer = loco.getTrain().get(1);
            h.assertTrue(trailer.entityTags().contains("train"), "setup: attached");
            loco.discard();
            h.assertFalse(trailer.entityTags().contains("train"), "trailer released");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 60)
    public void trainLeavesNoGhostProbe(GameTestHelper h) {
        track(h, Blocks.RAIL);
        chain(h, loco(h, 4), cart(h, EntityType.CHEST_MINECART, 2.5));
        h.runAfterDelay(30, () -> {
            int carts = h.getLevel().getEntitiesOfClass(AbstractMinecart.class, new net.minecraft.world.phys.AABB(h.absolutePos(new BlockPos(4, 2, 4))).inflate(5)).size();
            h.assertValueEqual(carts, 2, "carts in the world");
            h.succeed();
        });
    }

    @GameTest(maxTicks = 100)
    public void trainWaitsForTrailersThatLoadLate(GameTestHelper h) {
        track(h, Blocks.RAIL);
        MinecartChest trailer = (MinecartChest) cart(h, EntityType.CHEST_MINECART, 2.5);
        CompoundTag savedTrailer = save(h, trailer);
        CompoundTag savedLoco = withTrailers(h, trailer.getUUID());
        trailer.discard();

        FixedFurnaceMinecartEntity loco = restore(h, savedLoco, 4);
        Vec3 parked = loco.position();
        h.runAfterDelay(15, () -> {
            h.assertTrue(loco.position().distanceTo(parked) < 0.01, "a lit locomotive waits instead of leaving");
            h.assertValueEqual(save(h, loco).getShortOr("TrainLength", (short) 0), (short) 2, "train length saved while waiting");
            MinecartChest late = EntityType.CHEST_MINECART.create(h.getLevel(), EntitySpawnReason.LOAD);
            late.load(TagValueInput.create(ProblemReporter.DISCARDING, h.getLevel().registryAccess(), savedTrailer));
            h.getLevel().addFreshEntity(late);
            h.runAfterDelay(3, () -> {
                boolean joined = loco.getTrain().contains(late) && Couplings.areCoupled(loco, late);
                loco.discard();
                late.discard();
                h.assertTrue(joined, "the late trailer is part of the train");
                h.succeed();
            });
        });
    }

    @GameTest(maxTicks = 120)
    public void trainLeavesWithoutATrailerThatNoLongerExists(GameTestHelper h) {
        track(h, Blocks.RAIL);
        FixedFurnaceMinecartEntity loco = restore(h, withTrailers(h, UUID.randomUUID()), 2);
        Vec3 parked = loco.position();
        h.runAfterDelay(75, () -> {
            double distance = loco.position().distanceTo(parked);
            loco.discard();
            h.assertTrue(distance > 0.5, "the locomotive gives up waiting and leaves, moved " + distance);
            h.succeed();
        });
    }

    private static CompoundTag withTrailers(GameTestHelper h, UUID trailer) {
        FixedFurnaceMinecartEntity loco = (FixedFurnaceMinecartEntity) (Object) EntityType.FURNACE_MINECART.create(h.getLevel(), EntitySpawnReason.COMMAND);
        CompoundTag tag = withFuel(h, loco, 2000);
        tag.putBoolean("Lit", true);
        tag.putShort("TrainLength", (short) 2);
        tag.putString("Train1", trailer.toString());
        return tag;
    }

    private static CompoundTag withFuel(GameTestHelper h, FixedFurnaceMinecartEntity loco, int fuel) {
        CompoundTag tag = save(h, loco);
        tag.putShort("Fuel", (short) fuel);
        return tag;
    }

    private static FixedFurnaceMinecartEntity restore(GameTestHelper h, CompoundTag tag, double x) {
        FixedFurnaceMinecartEntity loco = (FixedFurnaceMinecartEntity) (Object) EntityType.FURNACE_MINECART.create(h.getLevel(), EntitySpawnReason.LOAD);
        loco.load(TagValueInput.create(ProblemReporter.DISCARDING, h.getLevel().registryAccess(), tag));
        loco.setPos(h.absoluteVec(new Vec3(x, 2.0625, 4.5)));
        h.getLevel().addFreshEntity(loco);
        return loco;
    }

    private static CompoundTag save(GameTestHelper h, AbstractMinecart cart) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, h.getLevel().registryAccess());
        cart.saveWithoutId(output);
        return output.buildResult();
    }
}
