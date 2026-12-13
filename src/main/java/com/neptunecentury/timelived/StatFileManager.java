package com.neptunecentury.timelived;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.spongepowered.include.com.google.gson.Gson;
import org.spongepowered.include.com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.UUID;

/**
 * Saves and loads the player stats file
 */
public class StatFileManager {
    /**
     * Loads the stat file
     *
     * @param clazz The class object for the class type to load
     */
    public static <T> T load(MinecraftServer server, Class<T> clazz) {
        // Create a new Gson instance
        var gson = new Gson();
        // Parse the config file into a JSON Object
        try {
            // Locate the file in the game folder and return it as a File object
            var playerStatsFile = getStatsPath(server);
            // Load the file
            var reader = Files.newBufferedReader(playerStatsFile);
            // Deserialize
            var statsFile = gson.fromJson(reader, clazz);
            // Close the reader
            reader.close();

            return statsFile;

        }  catch (Exception ex) {
            //_logger.error("[{}] Error loading config: {}", _name, ex.getMessage());
            //throw new RuntimeException(ex);
            return null;
        }

    }

    /**
     * Saves the player stats to a file
     */
    public static void save(MinecraftServer server, HashMap<UUID, PlayerStats> playerLifeStats) {

        try {
            // Locate the file in the config folder and return it as a File object
            var playerStatsFile = getStatsPath(server);

            var gson = new GsonBuilder()
                    .setPrettyPrinting()
                    .create();

            var writer = Files.newBufferedWriter(playerStatsFile);

            // Build a collection to serialize the data
//            var collection = new PlayerStatsCollection();
//            collection.addAll(playerLifeStats.values());
            gson.toJson(playerLifeStats.values(), writer);

            writer.flush();
            writer.close();

        } catch (IOException e) {
            //_logger.error("[{}] Could not save config: {}", _name, e.getMessage());

        }
    }

    /**
     * Resolves the path of the world root
     * @param server The server instance
     * @return the path + the file name
     */
    private static Path getStatsPath(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("time-lived.json");
    }

}
