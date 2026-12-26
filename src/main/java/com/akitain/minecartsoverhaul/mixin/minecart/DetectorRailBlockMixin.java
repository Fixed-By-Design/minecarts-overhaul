package com.akitain.minecartsoverhaul.mixin.minecart;

import com.akitain.minecartsoverhaul.train.TrainBanner;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DetectorRailBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(DetectorRailBlock.class)
public class DetectorRailBlockMixin {
    @ModifyReturnValue(method = "getInteractingMinecartOfType", at = @At("RETURN"))
    private <T extends AbstractMinecart> List<T> onlyTrainsWithTheBannerBeside(List<T> carts, Level level, BlockPos pos) {
        return carts.stream().filter(cart -> TrainBanner.passesDetector(level, pos, cart)).toList();
    }
}
