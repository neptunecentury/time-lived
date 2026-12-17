package com.neptunecentury.timelived;

import java.util.ArrayList;
import java.util.UUID;

/**
 * Keeps track of player stats to be serialized in a JSON file
 */
public class PlayerStats {
    /**
     * The key of the vanilla time since death stat in a death's statistics map
     */
    public static final String TIME_SINCE_DEATH_STAT = "minecraft:time_since_death";

    /**
     * Player's name
     */
    public String name;

    /**
     * Life stats for each of the player's lives
     */
    public ArrayList<PlayerLife> lives;

    // This is from the legacy v1 version. But I still want to track it so that players who want to display server world
    // time as the days lived (meaning that it counts from the time they die or spawn to the time they die again) it can
    // still do that. For example, player A spawns at day 0 and logs off. This will still track that they lived for
    // 100 days if they return 100 Minecraft days later. A configuration option determines whether this stat or the
    // new time since death stat is used for broadcasting messages. This used to be stored in the NBT tag, but is now
    // stored here.
    /**
     * The time the player died (after respawn)
     */
    public long timePlayerLastDied;
    /**
     * The time the player actually died
     */
    public long timePlayerJustDied;
    /**
     * The longest time the player lived
     */
    public long longestTimeLived;

    PlayerStats() {
        lives = new ArrayList<>();
    }

    /**
     * Gets the most recent life that doesn't have a death yet.
     * @return current life or null if no lives or the player hasn't respawned yet
     */
    public PlayerLife getCurrentLife() {
        if (lives == null) {
            return null;
        }
        // Start at the end of the lives and search backwards for any life that doesn't have a death yet.
        for (var x = lives.size() - 1; x >= 0; x--) {
            var life = lives.get(x);
            if (life != null && life.death == null) {
                return life;
            }
        }
        return null;
    }

    /**
     * Gets the previous life of the player
     * @return The life stats of the previous life
     */
    public PlayerLife getPreviousLife() {
        if (lives == null) {
            return null;
        }
        // Start at the end of the lives and search backwards for any life that has a death.
        for (var x = lives.size() - 1; x >= 0; x--) {
            var life = lives.get(x);
            if (life != null && life.death != null) {
                return life;
            }
        }
        return null;
    }

    /**
     * Gets the time since death that was saved for the given life.
     * @param life The life stat
     * @return The play time (in ticks) the life lasted, or 0 if the life has no recorded death or stat
     */
    public static long getRecordedTimeSinceDeath(PlayerLife life) {
        if (life == null || life.death == null || life.death.statistics == null) {
            return 0;
        }
        var value = life.death.statistics.get(TIME_SINCE_DEATH_STAT);
        return value != null ? value.longValue() : 0;
    }

    /**
     * Gets the longest play time (in ticks) recorded across the player's ended lives.
     * @param exclude A life to leave out of the search (for example, the life that just ended), or null
     * @return The longest recorded play time, or 0 if there is none
     */
    public long getLongestRecordedTimeSinceDeath(PlayerLife exclude) {
        var longest = 0L;
        if (lives == null) {
            return longest;
        }
        for (var life : lives) {
            if (life == null || life == exclude) {
                continue;
            }
            longest = Math.max(longest, getRecordedTimeSinceDeath(life));
        }
        return longest;
    }

    /**
     * Gets the player's record for the configured mode.
     * @param useWorldTime Use world time mode (true) or play time mode (false)
     * @param excludedLife In play time mode, a life to leave out of the search, or null
     * @return The record in ticks
     */
    public long getRecord(boolean useWorldTime, PlayerLife excludedLife) {
        return useWorldTime ? longestTimeLived : getLongestRecordedTimeSinceDeath(excludedLife);
    }
}
