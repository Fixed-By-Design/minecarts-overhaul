package com.akitain.minecartsoverhaul.client;

import com.akitain.minecartsoverhaul.train.Coupling;
import com.akitain.minecartsoverhaul.train.CouplingTools;
import com.akitain.minecartsoverhaul.train.Couplings;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.MinecartRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.NewMinecartBehavior;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Draws the chain block's own texture between coupled carts, and up to the hand of a player holding the other end. */
public final class ChainRenderer {
    private record Chain(Vec3 from, Vec3 to, Identifier texture) {}

    private static final RenderStateDataKey<List<Chain>> CHAINS = RenderStateDataKey.create(() -> "minecarts-overhaul:chains");
    private static final Vec3 HITCH = new Vec3(0.0, Couplings.HITCH_HEIGHT, 0.0);
    private static final double CART_HALF_LENGTH = 0.5;
    private static final double HALF_WIDTH = 1.5 / 16.0;
    private static final float LINK_WIDTH = 3.0F / 16.0F;

    private ChainRenderer() {}

    public static void extract(AbstractMinecart cart, MinecartRenderState state, float partialTicks) {
        List<Chain> chains = new ArrayList<>();
        Vec3 origin = visualPosition(cart, partialTicks);
        for (Coupling coupling : Couplings.of(cart)) {
            if (coupling.isRope() || cart.getUUID().compareTo(coupling.cart()) >= 0) continue;
            if (!(cart.level().getEntity(coupling.cart()) instanceof AbstractMinecart other)) continue;
            Vec3 offset = visualPosition(other, partialTicks).subtract(origin);
            Vec3 end = offset.normalize().scale(CART_HALF_LENGTH);
            chains.add(new Chain(end.add(HITCH), offset.subtract(end).add(HITCH), texture(coupling.chain())));
        }
        for (Player player : cart.level().players()) {
            if (!CouplingTools.holds(player, cart)) continue;
            Item chain = player.getMainHandItem().is(ItemTags.CHAINS) ? player.getMainHandItem().getItem() : player.getOffhandItem().getItem();
            chains.add(new Chain(HITCH, player.getRopeHoldPosition(partialTicks).subtract(origin), texture(chain)));
        }
        state.setData(CHAINS, chains);
    }

    public static void submit(MinecartRenderState state, PoseStack pose, SubmitNodeCollector collector) {
        for (Chain chain : state.getDataOrDefault(CHAINS, List.of())) {
            collector.submitCustomGeometry(pose, RenderTypes.entityCutout(chain.texture), (last, buffer) -> draw(chain, last, buffer, state.lightCoords));
        }
    }

    private static Vec3 visualPosition(AbstractMinecart cart, float partialTicks) {
        if (cart.getBehavior() instanceof NewMinecartBehavior behavior && behavior.cartHasPosRotLerp()) return behavior.getCartLerpPosition(partialTicks);
        return cart.getPosition(partialTicks);
    }

    private static Identifier texture(Item chain) {
        return BuiltInRegistries.ITEM.getKey(chain).withPath(path -> "textures/block/" + path.replace("waxed_", "") + ".png");
    }

    private static void draw(Chain chain, PoseStack.Pose pose, VertexConsumer buffer, int light) {
        Vec3 along = chain.to.subtract(chain.from);
        double length = along.length();
        if (length < 1.0E-4) return;
        Vec3 direction = along.scale(1.0 / length);
        Vec3 side = direction.cross(Math.abs(direction.y) < 0.99 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0)).normalize();
        Vec3 up = side.cross(direction);
        for (double start = 0.0; start < length; start++) {
            double end = Math.min(length, start + 1.0);
            Vec3 from = chain.from.add(direction.scale(start));
            Vec3 to = chain.from.add(direction.scale(end));
            strip(pose, buffer, from, to, side.add(up).normalize().scale(HALF_WIDTH), 0.0F, (float) (end - start), light);
            strip(pose, buffer, from, to, side.subtract(up).normalize().scale(HALF_WIDTH), LINK_WIDTH, (float) (end - start), light);
        }
    }

    private static void strip(PoseStack.Pose pose, VertexConsumer buffer, Vec3 from, Vec3 to, Vec3 half, float u, float v, int light) {
        vertex(pose, buffer, from.subtract(half), u, 0.0F, light);
        vertex(pose, buffer, from.add(half), u + LINK_WIDTH, 0.0F, light);
        vertex(pose, buffer, to.add(half), u + LINK_WIDTH, v, light);
        vertex(pose, buffer, to.subtract(half), u, v, light);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 at, float u, float v, int light) {
        buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z)
                .setColor(-1)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }
}
