package com.akitain.minecartsoverhaul.gametest;

import com.akitain.minecartsoverhaul.MinecartsOverhaul;
import com.akitain.minecartsoverhaul.registry.other.DispencerMinecartEntity;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import static com.akitain.minecartsoverhaul.gametest.Tracks.cart;
import static com.akitain.minecartsoverhaul.gametest.Tracks.track;

public final class DispenserMinecartTests {
    @GameTest(maxTicks = 60)
    public void dispenserMinecartFiresAndKeepsRest(GameTestHelper h) {
        track(h, Blocks.ACTIVATOR_RAIL);
        DispencerMinecartEntity d = (DispencerMinecartEntity) cart(h, MinecartsOverhaul.DISPENCER_MINECART_ENTITY_TYPE, 4.5);
        d.setItem(0, new ItemStack(Items.ARROW, 10));
        BlockPos rail = h.absolutePos(new BlockPos(4, 2, 4));
        d.activateMinecart(h.getLevel(), rail.getX(), rail.getY(), rail.getZ(), true);
        d.activateMinecart(h.getLevel(), rail.getX(), rail.getY(), rail.getZ(), true);
        h.assertValueEqual(d.getItem(0).getCount(), 9, "one arrow, cooldown blocks the second");
        int arrows = h.getLevel().getEntitiesOfClass(AbstractArrow.class, d.getBoundingBox().inflate(4)).size();
        h.assertValueEqual(arrows, 1, "arrows in the world");
        h.succeed();
    }

    @GameTest
    public void dispenserMinecartEmptyIsSafe(GameTestHelper h) {
        track(h, Blocks.ACTIVATOR_RAIL);
        DispencerMinecartEntity d = (DispencerMinecartEntity) cart(h, MinecartsOverhaul.DISPENCER_MINECART_ENTITY_TYPE, 4.5);
        BlockPos rail = h.absolutePos(new BlockPos(4, 2, 4));
        d.activateMinecart(h.getLevel(), rail.getX(), rail.getY(), rail.getZ(), true);
        h.assertTrue(d.isAlive(), "alive");
        h.succeed();
    }
}
