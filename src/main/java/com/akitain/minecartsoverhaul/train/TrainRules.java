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

    private TrainRules() {}

    public static void register() {}
}
