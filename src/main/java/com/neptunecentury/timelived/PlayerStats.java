package com.neptunecentury.timelived;

import java.util.UUID;

/**
 * Keeps track of player stats to be serialized in a JSON file
 */
public class PlayerStats {
    // Player UUID
    public UUID uuid;
    // Track the lives the player has lived
    public PlayerLife[] lives;
}
