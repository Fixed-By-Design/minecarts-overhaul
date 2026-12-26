package com.akitain.minecartsoverhaul.train;

import com.akitain.minecartsoverhaul.MinecartsOverhaul;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BannerPatternLayers;

import java.util.ArrayList;
import java.util.List;

/**
 * The banner a locomotive flies. Its trailers answer to it too, so a detector rail stays on from the first
 * cart of a train to the last and a junction never switches in the middle of one.
 */
public final class TrainBanner {
    public static final AttachmentType<ItemStack> FLOWN = AttachmentRegistry.<ItemStack>builder()
            .persistent(ItemStack.CODEC)
            .syncWith(ItemStack.STREAM_CODEC, AttachmentSyncPredicate.all())
            .buildAndRegister(MinecartsOverhaul.id("banner"));

    private static final AttachmentType<ItemStack> FOLLOWED = AttachmentRegistry.create(MinecartsOverhaul.id("followed_banner"));

    private TrainBanner() {}

    public static void register() {}

    public static boolean isBanner(ItemStack stack) {
        return stack.getItem() instanceof BannerItem;
    }

    public static ItemStack flownBy(AbstractMinecart locomotive) {
        return locomotive.getAttachedOrElse(FLOWN, ItemStack.EMPTY);
    }

    public static void fly(AbstractMinecart locomotive, ItemStack banner) {
        locomotive.setAttached(FLOWN, banner.isEmpty() ? null : banner);
    }

    /** Pass an empty stack once the cart leaves its train. */
    public static void follow(AbstractMinecart trailer, ItemStack banner) {
        trailer.setAttached(FOLLOWED, banner.isEmpty() ? null : banner);
    }

    /** With no banner beside it, a detector rail reacts to every cart, as in vanilla. */
    public static boolean passesDetector(Level level, BlockPos detector, AbstractMinecart cart) {
        List<BannerBlockEntity> filters = bannersBeside(level, detector);
        if (filters.isEmpty()) return true;
        ItemStack banner = cart.getAttachedOrElse(FLOWN, cart.getAttachedOrElse(FOLLOWED, ItemStack.EMPTY));
        return isBanner(banner) && filters.stream().anyMatch(filter -> matches(filter, banner));
    }

    private static List<BannerBlockEntity> bannersBeside(Level level, BlockPos detector) {
        List<BannerBlockEntity> banners = new ArrayList<>();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (level.getBlockEntity(detector.relative(side)) instanceof BannerBlockEntity banner) banners.add(banner);
        }
        return banners;
    }

    private static boolean matches(BannerBlockEntity filter, ItemStack banner) {
        BannerPatternLayers patterns = banner.getOrDefault(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY);
        return filter.getBaseColor() == ((BannerItem) banner.getItem()).getColor() && filter.getPatterns().equals(patterns);
    }
}
