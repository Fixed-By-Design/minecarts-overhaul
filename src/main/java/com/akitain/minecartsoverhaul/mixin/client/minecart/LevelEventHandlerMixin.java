package com.akitain.minecartsoverhaul.mixin.client.minecart;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.LevelEventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.ParticleUtils;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Scraping and waxing sparkle on the six faces of a full block, which buries a flat rail: keep a few at its surface. */
@Mixin(LevelEventHandler.class)
public class LevelEventHandlerMixin {
    @Unique
    private static final int PARTICLES_PER_RAIL = 3;

    @WrapOperation(method = "levelEvent", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/ParticleUtils;spawnParticlesOnBlockFaces(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/util/valueproviders/IntProvider;)V"))
    private void sparkleLessOnRails(Level level, BlockPos pos, ParticleOptions particle, IntProvider perFace, Operation<Void> original) {
        if (BaseRailBlock.isRail(level, pos)) ParticleUtils.spawnParticleInBlock(level, pos, PARTICLES_PER_RAIL, particle);
        else original.call(level, pos, particle, perFace);
    }
}
