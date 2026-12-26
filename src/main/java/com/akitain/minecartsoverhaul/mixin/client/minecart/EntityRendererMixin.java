package com.akitain.minecartsoverhaul.mixin.client.minecart;

import com.akitain.minecartsoverhaul.train.Coupling;
import com.akitain.minecartsoverhaul.train.Couplings;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin<T extends Entity, S extends EntityRenderState> {

    @Shadow
    protected abstract int getBlockLightLevel(T entity, BlockPos blockPos);

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void minecarts_overhaul$addRopes(T entity, S state, float partialTicks, CallbackInfo ci) {
        if (!(entity instanceof AbstractMinecart minecart)) return;
        for (Coupling coupling : Couplings.of(minecart)) {
            if (!coupling.isRope() || minecart.getUUID().compareTo(coupling.cart()) >= 0) continue;
            if (!(minecart.level().getEntity(coupling.cart()) instanceof AbstractMinecart other)) continue;
            if (state.leashStates == null) state.leashStates = new ArrayList<>(2);
            state.leashStates.add(minecarts_overhaul$ropeTo(entity, other, partialTicks));
        }
    }

    @Unique
    private EntityRenderState.LeashState minecarts_overhaul$ropeTo(T entity, AbstractMinecart other, float partialTicks) {
        Vec3 offset = new Vec3(0.0, Couplings.HITCH_HEIGHT, 0.0);
        BlockPos startLightPos = BlockPos.containing(entity.getEyePosition(partialTicks));
        BlockPos endLightPos = BlockPos.containing(other.getEyePosition(partialTicks));

        EntityRenderState.LeashState rope = new EntityRenderState.LeashState();
        rope.offset = offset;
        rope.start = entity.getPosition(partialTicks).add(offset);
        rope.end = other.getPosition(partialTicks).add(offset);
        rope.startBlockLight = this.getBlockLightLevel(entity, startLightPos);
        rope.endBlockLight = rope.startBlockLight;
        rope.startSkyLight = entity.level().getBrightness(LightLayer.SKY, startLightPos);
        rope.endSkyLight = entity.level().getBrightness(LightLayer.SKY, endLightPos);
        return rope;
    }
}
