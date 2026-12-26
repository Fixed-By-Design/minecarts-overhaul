package com.akitain.minecartsoverhaul.gametest;

import com.akitain.minecartsoverhaul.MinecartsOverhaul;
import com.akitain.minecartsoverhaul.registry.other.FixedFurnaceMinecartEntity;
import com.akitain.minecartsoverhaul.train.TrainBanner;
import com.akitain.minecartsoverhaul.train.TrainRules;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.MinecartChest;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DetectorRailBlock;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

import static com.akitain.minecartsoverhaul.gametest.Tracks.LINE;
import static com.akitain.minecartsoverhaul.gametest.Tracks.LINE_LENGTH;
import static com.akitain.minecartsoverhaul.gametest.Tracks.LINE_Z;
import static com.akitain.minecartsoverhaul.gametest.Tracks.buffer;
import static com.akitain.minecartsoverhaul.gametest.Tracks.cap;
import static com.akitain.minecartsoverhaul.gametest.Tracks.line;
import static com.akitain.minecartsoverhaul.gametest.Tracks.onLine;
import static com.akitain.minecartsoverhaul.gametest.Tracks.rail;
import static com.akitain.minecartsoverhaul.gametest.Tracks.rake;
import static com.akitain.minecartsoverhaul.gametest.Tracks.runningTrain;

public final class NetworkTests {
    private static final int DETECTOR = 20;

    @GameTest(structure = LINE)
    public void bannerIsFlownSwappedCutAndNeverBurnt(GameTestHelper h) {
        line(h, Blocks.RAIL);
        FixedFurnaceMinecartEntity loco = (FixedFurnaceMinecartEntity) (Object) onLine(h, EntityType.FURNACE_MINECART, 10.5);
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        use(loco, player, new ItemStack(Items.RED_BANNER, 2));
        h.assertTrue(TrainBanner.flownBy(loco).is(Items.RED_BANNER), "red banner flown");
        h.assertValueEqual(player.getMainHandItem().getCount(), 1, "one banner used");
        h.assertFalse(lit(loco), "banner is not fuel");
        use(loco, player, new ItemStack(Items.BLUE_BANNER));
        h.assertTrue(TrainBanner.flownBy(loco).is(Items.BLUE_BANNER), "blue banner replaces it");
        h.assertItemEntityPresent(Items.RED_BANNER);
        use(loco, player, new ItemStack(Items.SHEARS));
        h.assertTrue(TrainBanner.flownBy(loco).isEmpty(), "shears cut the banner");
        h.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "shears worn");
        h.assertItemEntityPresent(Items.BLUE_BANNER);
        h.succeed();
    }

    @GameTest(structure = LINE)
    public void brokenLocomotiveDropsItsBanner(GameTestHelper h) {
        line(h, Blocks.RAIL);
        FixedFurnaceMinecartEntity loco = (FixedFurnaceMinecartEntity) (Object) onLine(h, EntityType.FURNACE_MINECART, 10.5);
        TrainBanner.fly(loco, new ItemStack(Items.RED_BANNER));
        loco.destroy(h.getLevel(), Items.FURNACE_MINECART);
        h.assertItemEntityPresent(Items.RED_BANNER);
        h.assertItemEntityPresent(Items.FURNACE_MINECART);
        h.succeed();
    }

    @GameTest(structure = LINE)
    public void bannerBesideADetectorFiltersTrains(GameTestHelper h) {
        ItemStack red = new ItemStack(Items.RED_BANNER);
        ItemStack redWithCross = patterned(h, red);
        h.assertTrue(detects(h, null, ItemStack.EMPTY), "no filter: any cart");
        h.assertTrue(detects(h, null, red), "no filter: train with a banner");
        h.assertTrue(detects(h, red, red), "same banner");
        h.assertFalse(detects(h, red, new ItemStack(Items.BLUE_BANNER)), "other colour");
        h.assertFalse(detects(h, red, ItemStack.EMPTY), "train without banner");
        h.assertFalse(detects(h, red, redWithCross), "same colour, other pattern");
        h.assertTrue(detects(h, redWithCross, redWithCross), "same pattern");
        h.succeed();
    }

    @GameTest(structure = LINE)
    public void anyOfTheBannersBesideADetectorMatches(GameTestHelper h) {
        line(h, Blocks.RAIL);
        BlockPos detector = detector(h);
        filter(h, detector.north(), new ItemStack(Items.RED_BANNER));
        filter(h, detector.south(), new ItemStack(Items.BLUE_BANNER));
        FixedFurnaceMinecartEntity loco = (FixedFurnaceMinecartEntity) (Object) onLine(h, EntityType.FURNACE_MINECART, 10.5);
        boolean[] seen = new boolean[3];
        Item[] banners = {Items.RED_BANNER, Items.BLUE_BANNER, Items.WHITE_BANNER};
        for (int i = 0; i < banners.length; i++) {
            TrainBanner.fly(loco, new ItemStack(banners[i]));
            seen[i] = TrainBanner.passesDetector(h.getLevel(), h.absolutePos(detector), loco);
        }
        h.assertTrue(seen[0] && seen[1] && !seen[2], "red and blue pass, white does not");
        h.succeed();
    }

    @GameTest(structure = LINE, maxTicks = 200)
    public void filteredDetectorStaysOnForTheWholeTrain(GameTestHelper h) {
        line(h, Blocks.RAIL);
        filter(h, detector(h).north(), new ItemStack(Items.RED_BANNER));
        FixedFurnaceMinecartEntity loco = runningTrain(h, 12.5, 0, 4);
        h.runAfterDelay(1, () -> use(loco, h.makeMockPlayer(GameType.SURVIVAL), new ItemStack(Items.RED_BANNER)));
        h.runAfterDelay(2, () -> h.assertValueEqual(loco.getTrain().size(), 5, "setup: train"));
        List<Integer> offInside = new ArrayList<>();
        h.onEachTick(() -> {
            boolean inside = loco.getTrain().stream().anyMatch(cart -> Math.abs(relative(h, cart).x - DETECTOR - 0.5) < 0.6);
            if (inside && !detecting(h)) offInside.add((int) h.getTick());
        });
        h.succeedWhen(() -> {
            h.assertTrue(loco.getTrain().size() == 5 && relative(h, loco.getTrain().getLast()).x > DETECTOR + 3, "train has passed");
            h.assertTrue(offInside.size() <= 1, "signal dropped under the train at " + offInside);
        });
    }

    @GameTest(structure = LINE, maxTicks = 100)
    public void fullSpeedLocomotiveIsAlwaysDetected(GameTestHelper h) {
        line(h, MinecartsOverhaul.WAXED_COPPER_RAIL);
        int missed = 0;
        for (int i = 0; i < 20; i++) {
            detector(h);
            FixedFurnaceMinecartEntity loco = runningTrain(h, 14 + i * 0.1, 2.0, 0);
            for (int t = 0; t < 6; t++) loco.tick();
            h.assertTrue(relative(h, loco).x > DETECTOR + 2, "setup: went past");
            if (!detecting(h)) missed++;
            loco.discard();
        }
        h.assertValueEqual(missed, 0, "missed passes out of 20");
        h.succeed();
    }

    @GameTest(structure = LINE, maxTicks = 100)
    public void junctionSwitchesOnceTheTrainHasPassed(GameTestHelper h) {
        line(h, Blocks.RAIL);
        BlockPos junction = junction(h, 24);
        FixedFurnaceMinecartEntity loco = runningTrain(h, 18.5, 0.4, 2);
        boolean[] switched = {false};
        h.onEachTick(() -> {
            if (switched[0] || relative(h, loco).z < LINE_Z + 1) return;
            h.assertValueEqual(loco.getTrain().size(), 3, "setup: train");
            h.pullLever(junction.east());
            switched[0] = true;
        });
        h.runAfterDelay(50, () -> {
            h.assertTrue(switched[0], "setup: switched under the train");
            h.assertValueEqual(loco.getTrain().size(), 3, "carts still together");
            h.assertTrue(loco.getTrain().stream().allMatch(cart -> relative(h, cart).z > LINE_Z + 1), "all on the same branch");
            h.assertBlockProperty(junction, BlockStateProperties.RAIL_SHAPE, RailShape.NORTH_WEST);
            h.succeed();
        });
    }

    @GameTest(structure = LINE, maxTicks = 100)
    public void junctionStillSwitchesUnderALoneCart(GameTestHelper h) {
        line(h, Blocks.RAIL);
        BlockPos junction = junction(h, 24);
        onLine(h, EntityType.MINECART, 24.5);
        h.pullLever(junction.east());
        h.assertBlockProperty(junction, BlockStateProperties.RAIL_SHAPE, RailShape.NORTH_WEST);
        h.succeed();
    }

    @GameTest(structure = LINE, maxTicks = 200)
    public void fastTrainStopsOnTheStationCentreAndLeavesAgain(GameTestHelper h) {
        line(h, MinecartsOverhaul.WAXED_COPPER_RAIL);
        BlockPos station = new BlockPos(38, 2, LINE_Z);
        h.setBlock(station, rail(Blocks.POWERED_RAIL));
        FixedFurnaceMinecartEntity loco = runningTrain(h, 12.5, 0, 4);
        h.runAfterDelay(3, () -> loco.setDeltaMovement(2.0, 0, 0));
        h.runAfterDelay(60, () -> {
            double offset = relative(h, loco).x - 38.5;
            h.assertTrue(Math.abs(offset) < 0.05, "stops on the centre, off by " + offset);
            h.assertValueEqual(loco.getTrain().size(), 5, "train still whole");
            h.assertFalse(lit(loco), "engine rests");
            h.setBlock(station.below(), Blocks.REDSTONE_BLOCK);
        });
        h.runAfterDelay(90, () -> {
            h.assertTrue(lit(loco), "engine lit again");
            h.assertTrue(relative(h, loco).x > 39.5, "left the station, at " + relative(h, loco).x);
            h.assertValueEqual(loco.getTrain().size(), 5, "train still whole after leaving");
            h.succeed();
        });
    }

    @GameTest(structure = LINE, maxTicks = 60)
    public void heavyTrainsAccelerateSlowerButRunAsFast(GameTestHelper h) {
        line(h, MinecartsOverhaul.WAXED_COPPER_RAIL);
        FixedFurnaceMinecartEntity loco = runningTrain(h, 16.5, 0, 8);
        h.runAfterDelay(3, () -> h.assertValueEqual(cap(h, loco), 40.0, "top speed with eight carts"));
        double[] start = new double[1];
        h.runAfterDelay(5, () -> start[0] = loco.getDeltaMovement().horizontalDistance());
        h.runAfterDelay(25, () -> {
            double empty = loco.getDeltaMovement().horizontalDistance() - start[0];
            h.assertTrue(Math.abs(empty - 20 / 40.0 / 5) < 0.01, "gain with eight empty carts " + empty);
            fill((MinecartChest) loco.getTrain().get(1));
            h.succeed();
        });
    }

    @GameTest(structure = LINE, maxTicks = 100)
    public void loadedChestsWeighMore(GameTestHelper h) {
        line(h, MinecartsOverhaul.WAXED_COPPER_RAIL);
        FixedFurnaceMinecartEntity loco = runningTrain(h, 8.5, 0, 4);
        h.runAfterDelay(2, () -> loco.getTrain().stream().skip(1).forEach(cart -> fill((MinecartChest) cart)));
        double[] start = new double[1];
        h.runAfterDelay(25, () -> start[0] = loco.getDeltaMovement().horizontalDistance());
        h.runAfterDelay(45, () -> {
            double gain = loco.getDeltaMovement().horizontalDistance() - start[0];
            h.assertTrue(Math.abs(gain - 20 / 40.0 / 4) < 0.01, "gain with four full chests " + gain);
            h.succeed();
        });
    }

    @GameTest(structure = LINE)
    public void trafficPolishesCopperButNeverWaxedCopper(GameTestHelper h) {
        line(h, MinecartsOverhaul.WEATHERED_COPPER_RAIL);
        for (int x = 24; x < LINE_LENGTH - 1; x++) h.setBlock(x, 2, LINE_Z, rail(MinecartsOverhaul.WAXED_OXIDIZED_COPPER_RAIL));
        for (int pass = 0; pass < 60; pass++) {
            AbstractMinecart cart = onLine(h, EntityType.MINECART, 2.5);
            for (int t = 0; t < 50 && relative(h, cart).x < LINE_LENGTH - 2; t++) {
                cart.setDeltaMovement(1.0, 0, 0);
                cart.getBehavior().moveAlongTrack(h.getLevel());
            }
            cart.discard();
        }
        int polished = 0;
        for (int x = 4; x < 22; x++) {
            if (!h.getBlockState(new BlockPos(x, 2, LINE_Z)).is(MinecartsOverhaul.WEATHERED_COPPER_RAIL)) polished++;
        }
        h.assertTrue(polished >= 16, "rails polished by sixty carts: " + polished + "/18");
        for (int x = 24; x < LINE_LENGTH - 1; x++) h.assertBlockPresent(MinecartsOverhaul.WAXED_OXIDIZED_COPPER_RAIL, new BlockPos(x, 2, LINE_Z));
        h.succeed();
    }

    @GameTest(structure = LINE, maxTicks = 60)
    public void trainLengthFollowsTheGameRule(GameTestHelper h) {
        line(h, Blocks.RAIL);
        FixedFurnaceMinecartEntity loco = runningTrain(h, 36.5, 0, 0);
        rake(h, loco, 20);
        h.runAfterDelay(5, () -> {
            h.assertValueEqual(loco.getTrain().size() - 1, defaultValue(TrainRules.MAX_TRAIN_CARTS), "carts behind the locomotive");
            h.succeed();
        });
    }

    @GameTest(structure = LINE)
    public void junctionHoldsAtAnySpeed(GameTestHelper h) {
        line(h, Blocks.RAIL);
        BlockPos junction = junction(h, 24);
        for (double speed : new double[]{0.1, 0.4, 2.0}) {
            for (int past = 0; past <= 5; past++) {
                if (h.getBlockState(junction).getValue(BlockStateProperties.RAIL_SHAPE) != RailShape.SOUTH_WEST) h.pullLever(junction.east());
                String result = passJunction(h, junction, speed, past);
                h.assertTrue(result == null, "speed " + speed + ", switched " + past + " blocks after the locomotive: " + result);
            }
        }
        h.succeed();
    }

    private static String passJunction(GameTestHelper h, BlockPos junction, double speed, int past) {
        FixedFurnaceMinecartEntity loco = runningTrain(h, 21.5, 0, 6);
        loco.tick();
        List<AbstractMinecart> carts = List.copyOf(loco.getTrain());
        boolean switched = false;
        for (int t = 0; t < 400 && relative(h, loco).z < 13.5; t++) {
            loco.setDeltaMovement(loco.getDeltaMovement().horizontal().normalize().scale(speed));
            loco.tick();
            carts.stream().skip(1).forEach(AbstractMinecart::tick);
            if (switched || relative(h, loco).x < 24 || relative(h, loco).z < LINE_Z + 0.5 + past) continue;
            h.pullLever(junction.east());
            switched = true;
        }
        int size = loco.getTrain().size();
        boolean strayed = carts.stream().anyMatch(cart -> relative(h, cart).z < LINE_Z);
        boolean turned = relative(h, loco).z < 13.5;
        carts.forEach(AbstractMinecart::discard);
        if (carts.size() != 7) return "setup, " + carts.size() + " in the train";
        if (!switched) return "setup, never switched";
        return size == 7 && !strayed && !turned ? null : size + " left in the train, strayed " + strayed + ", turned back " + turned;
    }

    private static int defaultValue(GameRule<Integer> rule) {
        return rule.defaultValue();
    }

    private static boolean detects(GameTestHelper h, ItemStack filter, ItemStack flown) {
        line(h, Blocks.RAIL);
        BlockPos detector = detector(h);
        h.setBlock(detector.north(), Blocks.AIR);
        if (filter != null) filter(h, detector.north(), filter);
        FixedFurnaceMinecartEntity loco = runningTrain(h, DETECTOR - 1.5, 0.4, 0);
        TrainBanner.fly(loco, flown);
        for (int t = 0; t < 6; t++) loco.tick();
        loco.discard();
        return detecting(h);
    }

    private static BlockPos detector(GameTestHelper h) {
        BlockPos pos = new BlockPos(DETECTOR, 2, LINE_Z);
        h.setBlock(pos, rail(Blocks.DETECTOR_RAIL));
        return pos;
    }

    private static boolean detecting(GameTestHelper h) {
        return h.getBlockState(new BlockPos(DETECTOR, 2, LINE_Z)).getValue(DetectorRailBlock.POWERED);
    }

    private static void filter(GameTestHelper h, BlockPos pos, ItemStack banner) {
        h.setBlock(pos.below(), Blocks.STONE);
        h.setBlock(pos, Block.byItem(banner.getItem()));
        h.getLevel().getBlockEntity(h.absolutePos(pos)).applyComponentsFromItemStack(banner);
    }

    private static ItemStack patterned(GameTestHelper h, ItemStack banner) {
        ItemStack stack = banner.copy();
        var cross = h.getLevel().registryAccess().lookupOrThrow(Registries.BANNER_PATTERN).getOrThrow(BannerPatterns.CROSS);
        stack.set(DataComponents.BANNER_PATTERNS, new BannerPatternLayers.Builder().add(cross, DyeColor.WHITE).build());
        return stack;
    }

    private static BlockPos junction(GameTestHelper h, int x) {
        for (int past = x + 1; past < LINE_LENGTH; past++) h.setBlock(past, 2, LINE_Z, Blocks.AIR);
        for (int z = 0; z < 16; z++) {
            if (z == LINE_Z) continue;
            h.setBlock(x, 1, z, Blocks.STONE);
            h.setBlock(x, 2, z, Blocks.RAIL.defaultBlockState());
        }
        buffer(h, x, 0);
        buffer(h, x, 15);
        BlockPos junction = new BlockPos(x, 2, LINE_Z);
        h.setBlock(junction.east(), Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR));
        h.setBlock(junction, Blocks.AIR);
        h.setBlock(junction, Blocks.RAIL.defaultBlockState());
        h.assertBlockProperty(junction, BlockStateProperties.RAIL_SHAPE, RailShape.SOUTH_WEST);
        return junction;
    }

    private static void use(FixedFurnaceMinecartEntity loco, Player player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        loco.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
    }

    private static void fill(MinecartChest chest) {
        for (int slot = 0; slot < chest.getContainerSize(); slot++) chest.setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
    }

    private static boolean lit(FixedFurnaceMinecartEntity loco) {
        return loco.getDisplayBlockState().getValue(BlockStateProperties.LIT);
    }

    private static Vec3 relative(GameTestHelper h, AbstractMinecart cart) {
        return h.relativeVec(cart.position());
    }
}
