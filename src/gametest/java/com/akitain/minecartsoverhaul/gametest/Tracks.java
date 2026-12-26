package com.akitain.minecartsoverhaul.gametest;

import com.akitain.minecartsoverhaul.registry.other.FixedFurnaceMinecartEntity;
import com.akitain.minecartsoverhaul.train.Couplings;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public final class Tracks {
    static final String LINE = "minecarts-overhaul-gametest:line";
    static final int LINE_LENGTH = 48;
    static final int LINE_Z = 8;

    private Tracks() {
    }

    static void track(GameTestHelper h, Block rail) {
        for (int x = 0; x < 8; x++) {
            h.setBlock(x, 1, 4, Blocks.STONE);
            BlockState s = rail.defaultBlockState();
            if (s.hasProperty(BlockStateProperties.RAIL_SHAPE_STRAIGHT)) s = s.setValue(BlockStateProperties.RAIL_SHAPE_STRAIGHT, RailShape.EAST_WEST);
            else s = s.setValue(BlockStateProperties.RAIL_SHAPE, RailShape.EAST_WEST);
            h.setBlock(x, 2, 4, s);
        }
    }

    static <T extends AbstractMinecart> T cart(GameTestHelper h, EntityType<T> type, double x) {
        T cart = type.create(h.getLevel(), EntitySpawnReason.COMMAND);
        Vec3 p = h.absoluteVec(new Vec3(x, 2.0625, 4.5));
        cart.setPos(p);
        h.getLevel().addFreshEntity(cart);
        return cart;
    }

    static double cap(GameTestHelper h, AbstractMinecart cart) {
        return cart.getBehavior().getMaxSpeed(h.getLevel()) * 20;
    }

    static FixedFurnaceMinecartEntity loco(GameTestHelper h, double x) {
        return (FixedFurnaceMinecartEntity) (Object) cart(h, EntityType.FURNACE_MINECART, x);
    }

    static void line(GameTestHelper h, Block block) {
        for (int x = 0; x < LINE_LENGTH; x++) {
            h.setBlock(x, 1, LINE_Z, Blocks.STONE);
            h.setBlock(x, 2, LINE_Z, rail(block));
        }
        buffer(h, 0, LINE_Z);
        buffer(h, LINE_LENGTH - 1, LINE_Z);
    }

    /** Keeps trains from running into the next test. */
    static void buffer(GameTestHelper h, int x, int z) {
        h.setBlock(x, 2, z, Blocks.STONE);
        h.setBlock(x, 3, z, Blocks.STONE);
    }

    static BlockState rail(Block block) {
        BlockState state = block.defaultBlockState();
        if (state.hasProperty(BlockStateProperties.RAIL_SHAPE_STRAIGHT)) return state.setValue(BlockStateProperties.RAIL_SHAPE_STRAIGHT, RailShape.EAST_WEST);
        return state.setValue(BlockStateProperties.RAIL_SHAPE, RailShape.EAST_WEST);
    }

    static <T extends AbstractMinecart> T onLine(GameTestHelper h, EntityType<T> type, double x) {
        T cart = type.create(h.getLevel(), EntitySpawnReason.COMMAND);
        cart.setPos(h.absoluteVec(new Vec3(x, 2.0625, LINE_Z + 0.5)));
        h.getLevel().addFreshEntity(cart);
        return cart;
    }

    /** A lit locomotive heading east, with chest carts lined up behind it. */
    static FixedFurnaceMinecartEntity runningTrain(GameTestHelper h, double x, double speed, int carts) {
        FixedFurnaceMinecartEntity loco = (FixedFurnaceMinecartEntity) (Object) onLine(h, EntityType.FURNACE_MINECART, x);
        rake(h, loco, carts);
        Player driver = h.makeMockPlayer(GameType.SURVIVAL);
        driver.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COAL));
        loco.interact(driver, InteractionHand.MAIN_HAND, Vec3.ZERO);
        loco.setDeltaMovement(speed, 0, 0);
        return loco;
    }

    /** Chest carts chained one after the other to the west of this one. */
    static List<AbstractMinecart> rake(GameTestHelper h, AbstractMinecart head, int carts) {
        List<AbstractMinecart> rake = new ArrayList<>(List.of(head));
        double x = h.relativeVec(head.position()).x;
        for (int i = 1; i <= carts; i++) {
            AbstractMinecart cart = onLine(h, EntityType.CHEST_MINECART, x - 1.5 * i);
            chain(h, rake.getLast(), cart);
            rake.add(cart);
        }
        return rake;
    }

    static boolean chain(GameTestHelper h, AbstractMinecart a, AbstractMinecart b) {
        return Couplings.couple(h.getLevel(), a, b, Items.IRON_CHAIN);
    }
}
