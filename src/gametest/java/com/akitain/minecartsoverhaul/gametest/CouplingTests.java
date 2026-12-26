package com.akitain.minecartsoverhaul.gametest;

import com.akitain.minecartsoverhaul.MinecartsOverhaul;
import com.akitain.minecartsoverhaul.registry.other.FixedFurnaceMinecartEntity;
import com.akitain.minecartsoverhaul.train.Couplings;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static com.akitain.minecartsoverhaul.gametest.Tracks.LINE;
import static com.akitain.minecartsoverhaul.gametest.Tracks.LINE_Z;
import static com.akitain.minecartsoverhaul.gametest.Tracks.chain;
import static com.akitain.minecartsoverhaul.gametest.Tracks.line;
import static com.akitain.minecartsoverhaul.gametest.Tracks.onLine;
import static com.akitain.minecartsoverhaul.gametest.Tracks.rail;
import static com.akitain.minecartsoverhaul.gametest.Tracks.rake;
import static com.akitain.minecartsoverhaul.gametest.Tracks.runningTrain;

public final class CouplingTests {
    @GameTest(structure = LINE)
    public void aChainCouplesTwoCartsInTwoClicks(GameTestHelper h) {
        line(h, Blocks.RAIL);
        AbstractMinecart a = onLine(h, EntityType.CHEST_MINECART, 10.5);
        AbstractMinecart b = onLine(h, EntityType.MINECART, 12.5);
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COPPER_CHAIN.unaffected(), 2));
        h.assertTrue(click(h, player, a, 0) == InteractionResult.SUCCESS, "the chain wins over the chest");
        h.assertFalse(Couplings.areCoupled(a, b), "one click only holds the first cart");
        click(h, player, b, 0);
        h.assertTrue(Couplings.areCoupled(a, b) && Couplings.areCoupled(b, a), "coupled both ways");
        h.assertValueEqual(player.getMainHandItem().getCount(), 1, "one chain used");
        h.assertFalse(player.isPassenger(), "the click does not board the cart");
        click(h, player, a, 0);
        click(h, player, b, 0);
        h.assertValueEqual(player.getMainHandItem().getCount(), 1, "nothing used on carts already coupled");
        h.succeed();
    }

    @GameTest(structure = LINE)
    public void withoutChainOrAxeCartsBehaveAsUsual(GameTestHelper h) {
        line(h, Blocks.RAIL);
        AbstractMinecart cart = onLine(h, EntityType.MINECART, 10.5);
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        h.assertTrue(click(h, player, cart, 0) == InteractionResult.PASS, "empty hand");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        h.assertTrue(click(h, player, cart, 0) == InteractionResult.PASS, "axe on a free cart");
        h.succeed();
    }

    @GameTest(structure = LINE, maxTicks = 100)
    public void anAxeCutsTheSideItHitsForGood(GameTestHelper h) {
        line(h, MinecartsOverhaul.WAXED_OXIDIZED_COPPER_RAIL);
        FixedFurnaceMinecartEntity loco = runningTrain(h, 14.5, 0, 4);
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        AbstractMinecart[] cut = new AbstractMinecart[2];
        h.runAfterDelay(10, () -> {
            h.assertValueEqual(loco.getTrain().size(), 5, "setup: train");
            cut[0] = loco.getTrain().get(2);
            cut[1] = loco.getTrain().get(3);
            click(h, player, cut[0], -0.4);
            h.assertFalse(Couplings.areCoupled(cut[0], cut[1]), "the rear coupling is cut");
            h.assertTrue(Couplings.areCoupled(cut[0], loco.getTrain().get(1)), "the front one holds");
            h.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "axe worn");
            h.assertValueEqual(dropped(h, Items.IRON_CHAIN), 1, "the chain drops");
        });
        h.runAfterDelay(80, () -> {
            h.assertValueEqual(loco.getTrain().size(), 3, "the locomotive does not take them back");
            h.assertValueEqual(Couplings.rake(cut[1]).size(), 2, "the cut carts stay together");
            h.assertTrue(cut[0].distanceTo(cut[1]) > 3, "and are left behind, gap " + cut[0].distanceTo(cut[1]));
            h.succeed();
        });
    }

    @GameTest(structure = LINE)
    public void anAxeAimedAtTheChainCutsItAndSparesTheRail(GameTestHelper h) {
        line(h, MinecartsOverhaul.EXPOSED_COPPER_RAIL);
        List<AbstractMinecart> rake = rake(h, onLine(h, EntityType.CHEST_MINECART, 20.5), 1);
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        player.setPos(h.absoluteVec(new Vec3(19.75, 2, LINE_Z + 2.5)));
        Vec3 rail = h.absoluteVec(new Vec3(19.75, 2.1, LINE_Z + 0.1));

        player.lookAt(EntityAnchorArgument.Anchor.EYES, h.absoluteVec(new Vec3(19.75, 2.1, LINE_Z + 1.4)));
        h.assertTrue(useOn(h, player, rail) == InteractionResult.PASS, "looking away from the chain");
        player.lookAt(EntityAnchorArgument.Anchor.EYES, rake.getFirst().position().lerp(rake.getLast().position(), 0.5).add(0, Couplings.HITCH_HEIGHT, 0));
        h.assertTrue(useOn(h, player, rail) == InteractionResult.SUCCESS, "looking at the chain");
        h.assertFalse(Couplings.areCoupled(rake.getFirst(), rake.getLast()), "cut");
        h.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "axe worn once");
        h.assertTrue(useOn(h, player, rail) == InteractionResult.PASS, "the rail can be scraped once the chain is gone");
        h.succeed();
    }

    private static InteractionResult useOn(GameTestHelper h, Player player, Vec3 at) {
        BlockHitResult hit = new BlockHitResult(at, Direction.UP, BlockPos.containing(at), false);
        return UseBlockCallback.EVENT.invoker().interact(player, h.getLevel(), InteractionHand.MAIN_HAND, hit);
    }

    @GameTest(structure = LINE)
    public void rakesStaySimple(GameTestHelper h) {
        line(h, Blocks.RAIL);
        List<AbstractMinecart> rake = rake(h, onLine(h, EntityType.CHEST_MINECART, 40.5), 3);
        h.assertFalse(chain(h, rake.getFirst(), rake.getLast()), "no loops");
        h.assertFalse(chain(h, rake.get(1), onLine(h, EntityType.MINECART, 30.5)), "two couplings per cart");
        h.assertFalse(chain(h, rake.getFirst(), rake.getFirst()), "not to itself");
        AbstractMinecart loco = onLine(h, EntityType.FURNACE_MINECART, 42.0);
        h.assertTrue(chain(h, loco, rake.getFirst()), "a locomotive joins");
        h.assertFalse(chain(h, rake.getLast(), onLine(h, EntityType.FURNACE_MINECART, 34.5)), "one locomotive per rake");
        rake(h, rake.getLast(), 20);
        h.assertValueEqual(Couplings.rake(loco).size(), 17, "sixteen carts at most");
        h.succeed();
    }

    @GameTest(structure = LINE, maxTicks = 200)
    public void aPushedRakeMovesAsOne(GameTestHelper h) {
        line(h, Blocks.RAIL);
        List<AbstractMinecart> rake = rake(h, onLine(h, EntityType.CHEST_MINECART, 20.5), 3);
        h.onEachTick(() -> {
            if (h.getTick() < 40) rake.getLast().push(0.05, 0, 0);
        });
        h.runAfterDelay(60, () -> {
            assertWhole(h, rake, "pushed from the back");
            h.assertTrue(x(h, rake.getFirst()) > 22, "the front cart moved to " + x(h, rake.getFirst()));
        });
        h.runAfterDelay(190, () -> {
            assertWhole(h, rake, "after hitting the buffer");
            h.succeed();
        });
    }

    @GameTest(structure = LINE, maxTicks = 200)
    public void aPulledRakeHoldsAtFullSpeed(GameTestHelper h) {
        line(h, MinecartsOverhaul.WAXED_COPPER_RAIL);
        List<AbstractMinecart> rake = rake(h, onLine(h, EntityType.CHEST_MINECART, 10.5), 4);
        double[] worst = {1.5, 1.5, 0};
        h.onEachTick(() -> {
            if (x(h, rake.getFirst()) > 42) return;
            rake.getFirst().push(0.1, 0, 0);
            worst[2] = Math.max(worst[2], rake.getFirst().getDeltaMovement().horizontalDistance());
            for (int i = 1; i < rake.size(); i++) {
                double gap = rake.get(i - 1).distanceTo(rake.get(i));
                worst[0] = Math.min(worst[0], gap);
                worst[1] = Math.max(worst[1], gap);
            }
        });
        h.runAfterDelay(120, () -> {
            h.assertTrue(worst[2] > 0.5, "setup: fast enough, " + worst[2]);
            h.assertTrue(worst[0] > 1.3 && worst[1] < 2.2, "gaps stay between " + worst[0] + " and " + worst[1]);
            h.assertValueEqual(Couplings.rake(rake.getFirst()).size(), 5, "nothing snapped");
            h.succeed();
        });
    }

    @GameTest(structure = LINE, maxTicks = 200)
    public void aLocomotivePushesCartsCoupledInFront(GameTestHelper h) {
        line(h, MinecartsOverhaul.WAXED_COPPER_RAIL);
        List<AbstractMinecart> front = rake(h, onLine(h, EntityType.CHEST_MINECART, 17.5), 1);
        FixedFurnaceMinecartEntity loco = runningTrain(h, 14.5, 0, 2);
        h.assertTrue(chain(h, front.getLast(), loco), "setup: coupled in front");
        h.runAfterDelay(50, () -> {
            h.assertValueEqual(loco.getTrain().size(), 3, "front carts are not dragged behind");
            h.assertTrue(x(h, front.getFirst()) > x(h, front.getLast()) && x(h, front.getLast()) > x(h, loco), "the order holds");
            h.assertTrue(x(h, loco) > 18, "the train moves, locomotive at " + x(h, loco));
            h.assertTrue(Math.abs(front.getLast().distanceTo(loco) - Couplings.SPACING) < 0.2, "gap in front " + front.getLast().distanceTo(loco));
            h.succeed();
        });
    }

    @GameTest(structure = LINE, maxTicks = 60)
    public void onlyALitActivatorRailCouplesOnItsOwn(GameTestHelper h) {
        line(h, Blocks.RAIL);
        FixedFurnaceMinecartEntity loco = (FixedFurnaceMinecartEntity) (Object) onLine(h, EntityType.FURNACE_MINECART, 20.5);
        for (int i = 1; i <= 3; i++) onLine(h, EntityType.CHEST_MINECART, 20.5 - 1.5 * i);
        BlockPos under = new BlockPos(20, 2, LINE_Z);
        h.runAfterDelay(10, () -> {
            h.assertValueEqual(loco.getTrain().size(), 1, "plain rail");
            h.setBlock(under, rail(Blocks.ACTIVATOR_RAIL));
        });
        h.runAfterDelay(20, () -> {
            h.assertValueEqual(loco.getTrain().size(), 1, "activator rail without power");
            h.setBlock(under.below(), Blocks.REDSTONE_BLOCK);
        });
        h.runAfterDelay(40, () -> {
            h.assertTrue(h.getBlockState(under).getValue(PoweredRailBlock.POWERED), "setup: lit");
            h.assertValueEqual(loco.getTrain().size(), 4, "lit activator rail");
            Couplings.of(loco).forEach(coupling -> Couplings.uncouple(h.getLevel(), loco, coupling));
            h.assertValueEqual(dropped(h, Items.IRON_CHAIN), 0, "a free coupling gives nothing back");
            h.succeed();
        });
    }

    @GameTest(structure = LINE)
    public void breakingACartFreesBothSidesAndDropsTheChains(GameTestHelper h) {
        line(h, Blocks.RAIL);
        List<AbstractMinecart> rake = rake(h, onLine(h, EntityType.CHEST_MINECART, 20.5), 4);
        rake.get(2).destroy(h.getLevel(), Items.CHEST_MINECART);
        h.assertValueEqual(dropped(h, Items.IRON_CHAIN), 2, "both chains drop");
        h.assertValueEqual(Couplings.rake(rake.get(0)).size(), 2, "front half");
        h.assertValueEqual(Couplings.rake(rake.get(4)).size(), 2, "back half");
        h.succeed();
    }

    @GameTest(structure = LINE, maxTicks = 40)
    public void aStretchedChainSnaps(GameTestHelper h) {
        line(h, Blocks.RAIL);
        List<AbstractMinecart> rake = rake(h, onLine(h, EntityType.CHEST_MINECART, 20.5), 1);
        rake.getFirst().setPos(h.absoluteVec(new Vec3(30.5, 2.0625, LINE_Z + 0.5)));
        h.runAfterDelay(3, () -> {
            h.assertFalse(Couplings.areCoupled(rake.getFirst(), rake.getLast()), "snapped");
            h.assertValueEqual(dropped(h, Items.IRON_CHAIN), 1, "the chain drops once");
            h.succeed();
        });
    }

    @GameTest(structure = LINE)
    public void couplingsAreSaved(GameTestHelper h) {
        line(h, Blocks.RAIL);
        List<AbstractMinecart> rake = rake(h, onLine(h, EntityType.CHEST_MINECART, 20.5), 1);
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, h.getLevel().registryAccess());
        rake.getFirst().saveWithoutId(output);
        CompoundTag saved = output.buildResult();
        AbstractMinecart copy = EntityType.CHEST_MINECART.create(h.getLevel(), EntitySpawnReason.LOAD);
        copy.load(TagValueInput.create(ProblemReporter.DISCARDING, h.getLevel().registryAccess(), saved));
        h.assertValueEqual(Couplings.of(copy), Couplings.of(rake.getFirst()), "couplings after loading");
        h.succeed();
    }

    private static void assertWhole(GameTestHelper h, List<AbstractMinecart> rake, String when) {
        for (int i = 1; i < rake.size(); i++) {
            double gap = rake.get(i - 1).distanceTo(rake.get(i));
            h.assertTrue(Math.abs(gap - Couplings.SPACING) < 0.05, when + ", gap " + i + " is " + gap);
        }
    }

    private static InteractionResult click(GameTestHelper h, Player player, AbstractMinecart cart, double dx) {
        EntityHitResult hit = new EntityHitResult(cart, cart.position().add(dx, 0.3, 0.4));
        return UseEntityCallback.EVENT.invoker().interact(player, h.getLevel(), InteractionHand.MAIN_HAND, cart, hit);
    }

    private static int dropped(GameTestHelper h, Item item) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, h.getBounds(), entity -> entity.getItem().is(item))
                .stream().mapToInt(entity -> entity.getItem().getCount()).sum();
    }

    private static double x(GameTestHelper h, AbstractMinecart cart) {
        return h.relativeVec(cart.position()).x;
    }
}
