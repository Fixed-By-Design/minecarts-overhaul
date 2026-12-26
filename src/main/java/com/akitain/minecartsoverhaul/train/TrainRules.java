package com.akitain.minecartsoverhaul.train;

import com.akitain.minecartsoverhaul.MinecartsOverhaul;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;

public final class TrainRules {
    /** Carts a locomotive can pull. */
    public static final GameRule<Integer> MAX_TRAIN_CARTS = GameRuleBuilder.forInteger(16)
            .range(0, 64)
            .category(GameRuleCategory.MISC)
            .buildAndRegister(MinecartsOverhaul.id("max_train_carts"));

    /** Running trains that may keep their own chunks loaded at the same time. Zero turns this off. */
    public static final GameRule<Integer> MAX_SELF_LOADING_TRAINS = GameRuleBuilder.forInteger(8)
            .range(0, 256)
            .category(GameRuleCategory.MISC)
            .buildAndRegister(MinecartsOverhaul.id("max_self_loading_trains"));

    private TrainRules() {}

    public static void register() {}
}
