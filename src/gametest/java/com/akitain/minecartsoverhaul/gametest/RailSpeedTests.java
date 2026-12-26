package com.akitain.minecartsoverhaul.gametest;

import com.akitain.minecartsoverhaul.MinecartsOverhaul;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.gamerules.GameRules;

import static com.akitain.minecartsoverhaul.gametest.Tracks.cap;
import static com.akitain.minecartsoverhaul.gametest.Tracks.cart;
import static com.akitain.minecartsoverhaul.gametest.Tracks.track;

public final class RailSpeedTests {
    @GameTest
    public void copperTiersMatchDocs(GameTestHelper h) {
        Block[] rails = {MinecartsOverhaul.COPPER_RAIL, MinecartsOverhaul.EXPOSED_COPPER_RAIL, MinecartsOverhaul.WEATHERED_COPPER_RAIL, MinecartsOverhaul.WAXED_OXIDIZED_COPPER_RAIL};
        double[] caps = {40, 20, 10, 5};
        AbstractMinecart cart = cart(h, EntityType.MINECART, 4.5);
        for (int i = 0; i < rails.length; i++) {
            track(h, rails[i]);
            h.assertValueEqual(cap(h, cart), caps[i], "cap on tier " + i);
        }
        h.succeed();
    }

    @GameTest
    public void gameRuleStillAppliesOnVanillaRails(GameTestHelper h) {
        track(h, Blocks.RAIL);
        AbstractMinecart cart = cart(h, EntityType.MINECART, 4.5);
        GameRules rules = h.getLevel().getGameRules();
        int old = rules.get(GameRules.MAX_MINECART_SPEED);
        rules.set(GameRules.MAX_MINECART_SPEED, 30, h.getLevel().getServer());
        double cap = cap(h, cart);
        rules.set(GameRules.MAX_MINECART_SPEED, old, h.getLevel().getServer());
        h.assertValueEqual(cap, 30.0, "cap on a vanilla rail with max_minecart_speed=30");
        h.succeed();
    }

    @GameTest
    public void momentumFloorSurvivesOneSlowRail(GameTestHelper h) {
        track(h, MinecartsOverhaul.WAXED_OXIDIZED_COPPER_RAIL);
        AbstractMinecart cart = cart(h, EntityType.MINECART, 4.5);
        cart.setDeltaMovement(2, 0, 0);
        double cap = cap(h, cart);
        h.assertTrue(Math.abs(cap - 36) < 0.01, "90% floor, got " + cap);
        h.succeed();
    }

    @GameTest
    public void boostRailsTakeTheSpeedOfTheCopperAroundThem(GameTestHelper h) {
        track(h, MinecartsOverhaul.WAXED_COPPER_RAIL);
        AbstractMinecart cart = cart(h, EntityType.MINECART, 4.5);
        for (Block rail : new Block[]{Blocks.POWERED_RAIL, Blocks.ACTIVATOR_RAIL}) {
            for (int x = 3; x <= 5; x++) h.setBlock(x, 2, 4, straight(rail, true));
            h.assertValueEqual(cap(h, cart), 40.0, "cap in a run of three " + rail);
        }
        track(h, MinecartsOverhaul.WAXED_WEATHERED_COPPER_RAIL);
        h.setBlock(4, 2, 4, straight(Blocks.POWERED_RAIL, true));
        h.assertValueEqual(cap(h, cart), 10.0, "cap between weathered rails");
        track(h, Blocks.RAIL);
        h.setBlock(4, 2, 4, straight(Blocks.POWERED_RAIL, true));
        h.assertValueEqual(cap(h, cart), 8.0, "cap between vanilla rails");
        h.succeed();
    }

    @GameTest
    public void copperOnASlopeStillCounts(GameTestHelper h) {
        h.setBlock(4, 1, 4, Blocks.STONE);
        h.setBlock(5, 2, 4, Blocks.STONE);
        h.setBlock(4, 2, 4, Blocks.POWERED_RAIL.defaultBlockState().setValue(BlockStateProperties.RAIL_SHAPE_STRAIGHT, RailShape.ASCENDING_EAST).setValue(PoweredRailBlock.POWERED, true));
        h.setBlock(5, 3, 4, straight(MinecartsOverhaul.WAXED_COPPER_RAIL, false));
        h.assertValueEqual(cap(h, cart(h, EntityType.MINECART, 4.2)), 40.0, "cap on a powered slope leading to copper");
        h.succeed();
    }

    @GameTest
    public void unpoweredRailStillBrakes(GameTestHelper h) {
        track(h, MinecartsOverhaul.WAXED_COPPER_RAIL);
        h.setBlock(4, 2, 4, straight(Blocks.POWERED_RAIL, false));
        AbstractMinecart cart = cart(h, EntityType.MINECART, 4.5);
        cart.setDeltaMovement(1.8, 0, 0);
        cart.getBehavior().moveAlongTrack(h.getLevel());
        double speed = cart.getDeltaMovement().horizontalDistance() * 20;
        cart.discard();
        h.assertTrue(speed < 24, "an unpowered rail slows a 36 blocks/s cart, got " + speed);
        h.succeed();
    }

    private static BlockState straight(Block rail, boolean powered) {
        BlockState state = rail.defaultBlockState().setValue(BlockStateProperties.RAIL_SHAPE_STRAIGHT, RailShape.EAST_WEST);
        return state.hasProperty(PoweredRailBlock.POWERED) ? state.setValue(PoweredRailBlock.POWERED, powered) : state;
    }
}
