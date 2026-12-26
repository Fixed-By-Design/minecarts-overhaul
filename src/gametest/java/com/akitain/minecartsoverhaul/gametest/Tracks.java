package com.akitain.minecartsoverhaul.gametest;

import com.akitain.minecartsoverhaul.registry.other.FixedFurnaceMinecartEntity;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.Vec3;

public final class Tracks {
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
}
