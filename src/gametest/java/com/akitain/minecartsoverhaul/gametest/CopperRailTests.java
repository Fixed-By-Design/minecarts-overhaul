package com.akitain.minecartsoverhaul.gametest;

import com.akitain.minecartsoverhaul.MinecartsOverhaul;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RailShape;

import java.util.List;

import static com.akitain.minecartsoverhaul.gametest.Tracks.track;

public final class CopperRailTests {
    @GameTest
    public void oxidationWaxAndScrapeKeepShape(GameTestHelper h) {
        BlockState s = MinecartsOverhaul.COPPER_RAIL.defaultBlockState().setValue(BlockStateProperties.RAIL_SHAPE_STRAIGHT, RailShape.ASCENDING_EAST);
        for (int i = 0; i < 3; i++) {
            BlockState waxed = HoneycombItem.getWaxed(s).orElseThrow();
            h.assertValueEqual(waxed.getValue(BlockStateProperties.RAIL_SHAPE_STRAIGHT), RailShape.ASCENDING_EAST, "waxed shape");
            BlockState next = WeatheringCopper.getNext(s.getBlock()).orElseThrow().withPropertiesOf(s);
            h.assertValueEqual(WeatheringCopper.getPrevious(next).orElseThrow(), s, "scraped back");
            s = next;
        }
        h.assertTrue(WeatheringCopper.getNext(s.getBlock()).isEmpty(), "oxidized is final");
        h.succeed();
    }

    @GameTest
    public void axeAndHoneycombWorkInWorld(GameTestHelper h) {
        track(h, MinecartsOverhaul.EXPOSED_COPPER_RAIL);
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        BlockPos rail = new BlockPos(4, 2, 4);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.HONEYCOMB, 2));
        h.useBlock(rail, p);
        h.assertBlockPresent(MinecartsOverhaul.WAXED_EXPOSED_COPPER_RAIL, rail);
        h.assertValueEqual(p.getMainHandItem().getCount(), 1, "honeycomb used");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        h.useBlock(rail, p);
        h.assertBlockPresent(MinecartsOverhaul.EXPOSED_COPPER_RAIL, rail);
        h.useBlock(rail, p);
        h.assertBlockPresent(MinecartsOverhaul.COPPER_RAIL, rail);
        h.succeed();
    }

    @GameTest
    public void everyRailDropsItself(GameTestHelper h) {
        Block[] rails = {MinecartsOverhaul.COPPER_RAIL, MinecartsOverhaul.EXPOSED_COPPER_RAIL, MinecartsOverhaul.WEATHERED_COPPER_RAIL, MinecartsOverhaul.OXIDIZED_COPPER_RAIL,
                MinecartsOverhaul.WAXED_COPPER_RAIL, MinecartsOverhaul.WAXED_EXPOSED_COPPER_RAIL, MinecartsOverhaul.WAXED_WEATHERED_COPPER_RAIL, MinecartsOverhaul.WAXED_OXIDIZED_COPPER_RAIL};
        for (Block rail : rails) {
            List<ItemStack> drops = Block.getDrops(rail.defaultBlockState(), h.getLevel(), h.absolutePos(new BlockPos(1, 2, 1)), null);
            h.assertTrue(drops.size() == 1 && drops.getFirst().is(rail.asItem()), rail + " drops itself");
        }
        h.succeed();
    }
}
