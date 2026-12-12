package com.neptunecentury.timelived;

public abstract class LifeStatBase {
    /**
     * The timestamp in real-world time
     */
    public long timestampWall;
    /**
     * The timestamp in server world time
     */
    public long timestampWorld;
}
