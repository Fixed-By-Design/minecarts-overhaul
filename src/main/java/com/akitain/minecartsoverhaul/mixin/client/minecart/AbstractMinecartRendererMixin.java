package com.akitain.minecartsoverhaul.mixin.client.minecart;

import com.akitain.minecartsoverhaul.client.ChainRenderer;
import com.akitain.minecartsoverhaul.train.TrainBanner;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.blockentity.BannerRenderer;
import net.minecraft.client.renderer.entity.AbstractMinecartRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.MinecartRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractMinecartRenderer.class)
public abstract class AbstractMinecartRendererMixin {
    @Unique
    private static final RenderStateDataKey<ItemStack> BANNER = RenderStateDataKey.create(() -> "minecarts-overhaul:banner");
    @Unique
    private static final float BANNER_SCALE = 0.6F;

    @Unique
    private BannerRenderer bannerRenderer;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void createBannerRenderer(EntityRendererProvider.Context context, ModelLayerLocation model, CallbackInfo ci) {
        bannerRenderer = new BannerRenderer(context.getModelSet(), context.getSprites());
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/vehicle/minecart/AbstractMinecart;Lnet/minecraft/client/renderer/entity/state/MinecartRenderState;F)V", at = @At("TAIL"))
    private void extractBannerAndChains(AbstractMinecart cart, MinecartRenderState state, float partialTicks, CallbackInfo ci) {
        state.setData(BANNER, TrainBanner.flownBy(cart));
        ChainRenderer.extract(cart, state, partialTicks);
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/MinecartRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V", at = @At("HEAD"))
    private void submitChains(MinecartRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
        ChainRenderer.submit(state, pose, collector);
    }

    // The pose is the one of the furnace: a block-sized space whose front looks where the locomotive goes.
    @Inject(method = "submitMinecartContents", at = @At("TAIL"))
    private void submitBanner(MinecartRenderState state, BlockModelRenderState blockModel, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        ItemStack stack = state.getDataOrDefault(BANNER, ItemStack.EMPTY);
        if (!(stack.getItem() instanceof BannerItem banner)) return;

        pose.pushPose();
        pose.translate(0.5F, 1.0F, 0.5F);
        pose.scale(BANNER_SCALE, -BANNER_SCALE, -BANNER_SCALE);
        bannerRenderer.submitSpecial(BannerBlock.AttachmentType.GROUND, pose, collector, light, OverlayTexture.NO_OVERLAY,
                banner.getColor(), stack.getOrDefault(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY), state.outlineColor);
        pose.popPose();
    }
}
