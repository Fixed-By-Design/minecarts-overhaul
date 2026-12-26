package com.akitain.minecartsoverhaul.mixin.minecart;

import com.akitain.minecartsoverhaul.registry.other.FixedFurnaceMinecartEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** A junction holds its direction until the train on it has passed, otherwise it would cut the train in two. */
@Mixin(RailBlock.class)
public abstract class RailBlockMixin extends BaseRailBlock {
    @Unique
    private static final int RETRY_TICKS = 4;

    private RailBlockMixin(Properties properties) {
        super(true, properties);
    }

    @WrapOperation(method = "updateState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/RailBlock;updateDir(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState holdUnderTrains(RailBlock rail, Level level, BlockPos pos, BlockState state, boolean first, Operation<BlockState> original) {
        if (!isUnderTrain(level, pos)) return original.call(rail, level, pos, state, first);
        level.scheduleTick(pos, rail, RETRY_TICKS);
        return state;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        this.updateState(state, level, pos, Blocks.REDSTONE_WIRE);
    }

    @Unique
    private static boolean isUnderTrain(Level level, BlockPos pos) {
        return !level.getEntitiesOfClass(AbstractMinecart.class, new AABB(pos), FixedFurnaceMinecartEntity::isInTrain).isEmpty();
    }
}
