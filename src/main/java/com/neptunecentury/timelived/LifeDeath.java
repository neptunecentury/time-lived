package com.neptunecentury.timelived;

import java.util.HashMap;

/**
 * Tracks the death time and stats for a life's death
 */
public class LifeDeath extends LifeStatBase {
    /**
     * Describes what caused the player's death
     */
    public String cause;

    /**
     * A hash map of the custom stats for the player
     */
    public HashMap<String, Number> statistics;

    public LifeDeath() {
        statistics = new HashMap<>();
    }

}
