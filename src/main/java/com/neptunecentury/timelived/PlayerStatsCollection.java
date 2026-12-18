package com.neptunecentury.timelived;

import net.minecraft.server.MinecraftServer;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.storage.LevelResource;

import java.util.HashMap;
import java.util.UUID;

/**
 * The hash map of player stats
 */
public class PlayerStatsCollection extends HashMap<UUID, PlayerStats> {
    /**
     * How long the world record holder lived, in ticks
     */
    public record WorldRecord(UUID uuid, PlayerStats stats, long timeLived) {
    }


    /**
     * Gets the world record of who lived (or is currently living) the longest
     * @param server The Minecraft server
     * @param worldTimeMode Indicates that the world record should be counted against world time and not play time
     * @return The world record object that holds stats for the longest time lived, or null if
     * nothing is set yet.
     */
    public WorldRecord getWorldRecord(MinecraftServer server, boolean worldTimeMode) {
        return getWorldRecord(server, worldTimeMode, null);
    }

    /**
     * Gets the world record from the stats
     * @param server The Minecraft server
     * @param worldTimeMode Use world time mode
     * @param excludeUuid Excludes a specific player from the search
     * @return The world record of who lived the longest, other than the excluded player
     */
    public WorldRecord getWorldRecord(MinecraftServer server, boolean worldTimeMode, UUID excludeUuid) {
        WorldRecord best = null;

        for (var entry : entrySet()) {
            var uuid = entry.getKey();
            // If this player is the excluded one, skip it
            if (uuid.equals(excludeUuid)) {
                continue;
            }
            var stats = entry.getValue();

            var timeLived = worldTimeMode ? getLongestLegacy(server, stats) : getLongestTimeSinceDeath(server, uuid, stats);

            if (timeLived > 0 && (best == null || timeLived > best.timeLived())) {
                best = new WorldRecord(uuid, stats, timeLived);
            }
        }

        return best;
    }

    /**
     * Gets the player's longest time lived for a player using the legacy stats
     * @param server The Minecraft server
     * @param stats The player's stats object
     * @return the longest the player lived for in ticks
     */
    private static long getLongestLegacy(MinecraftServer server, PlayerStats stats) {
        // If the player hasn't respawned yet, then they don't have a current life. Grab the time the player just
        // died instead.
        var endTime = stats.getCurrentLife() != null ? server.overworld().getOverworldClockTime() : stats.timePlayerJustDied;

        // Get the biggest value, whether that is their longest time lived, or if that isn't set yet, use the end
        // time and subtract when they last died.
        return Math.max(stats.longestTimeLived, endTime - stats.timePlayerLastDied);
    }

    /**
     * Gets the longest life a player has lived, either from their current life or a past life
     * @param server The Minecraft server
     * @param uuid The uuid of the player
     * @param stats The stats hash map
     * @return the longest life the player has lived or the current life if it is longer than any recorded life
     */
    private static long getLongestTimeSinceDeath(MinecraftServer server, UUID uuid, PlayerStats stats) {
        // Get the current life of the player
        long longestLife = getCurrentTimeSinceDeath(server, uuid);

        // Then check the death from each past life
        for (var life : stats.lives) {
            // Not dead yet
            if (life.death == null) {
                continue;
            }

            // This life entry has a death, so get the time since death stat from the death stats
            var value = life.death.statistics.get("minecraft:time_since_death");
            if (value != null) {
                // Get the longest life (still alive or from a recorded death)
                longestLife = Math.max(longestLife, value.longValue());
            }
        }

        return longestLife;
    }

    /**
     * Gets the current time since death for a player. If the player is on the server, we can just grab the stats
     * from their player object. But if they are not, then we need to look up their stats in the stats file under
     * their id.
     * @param server The Minecraft server
     * @param uuid The player's uuid
     * @return The player's current time since death
     */
    private static long getCurrentTimeSinceDeath(MinecraftServer server, UUID uuid) {
        var player = server.getPlayerList().getPlayer(uuid);
        if (player != null) {
            return player.getStats().getValue(Stats.CUSTOM, Stats.TIME_SINCE_DEATH);
        }

        // Offline: read the stats file Minecraft saved (0 if there isn't one)
        var file = server.getWorldPath(LevelResource.PLAYER_STATS_DIR).resolve(uuid + ".json");
        return new ServerStatsCounter(server, file).getValue(Stats.CUSTOM, Stats.TIME_SINCE_DEATH);
    }
}
