package com.akitain.minecartsoverhaul.train;

import com.akitain.minecartsoverhaul.MinecartsOverhaul;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Lets running trains load the chunks around them, like thrown ender pearls do, so lines work without passengers. */
public final class TrainTickets {
    private static final int TIMEOUT_TICKS = 40;
    private static final int RADIUS = 3;
    private static final TicketType TRAIN = Registry.register(BuiltInRegistries.TICKET_TYPE, MinecartsOverhaul.id("train"),
            new TicketType(TIMEOUT_TICKS, TicketType.FLAG_PERSIST | TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE));
    private static final Map<UUID, Integer> LAST_TICKET = new HashMap<>();

    private TrainTickets() {}

    public static void register() {}

    public static void keepLoaded(ServerLevel level, Entity locomotive) {
        int now = level.getServer().getTickCount();
        LAST_TICKET.values().removeIf(tick -> tick > now || now - tick > TIMEOUT_TICKS);
        boolean known = LAST_TICKET.containsKey(locomotive.getUUID());
        if (!known && LAST_TICKET.size() >= level.getGameRules().get(TrainRules.MAX_SELF_LOADING_TRAINS)) return;

        LAST_TICKET.put(locomotive.getUUID(), now);
        level.getChunkSource().addTicketWithRadius(TRAIN, ChunkPos.containing(locomotive.blockPosition()), RADIUS);
    }
}
