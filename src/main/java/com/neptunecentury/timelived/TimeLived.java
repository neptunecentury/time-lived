package com.neptunecentury.timelived;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.stats.Stats;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.text.DecimalFormat;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class TimeLived implements ModInitializer {
    public static final String MOD_ID = "time-lived";

    // Stores the player stats as a hash map
    public static PlayerStatsCollection playerLifeStats = new PlayerStatsCollection();

    public static MinecraftServer _server;
    //    public static final String TIME_LIVED_PLAYER_DEATH_DATA = "TimeLivedPlayerDeathData";
//    public static final String TIME_PLAYER_LAST_DIED = "TimePlayerLastDied";
//    public static final String TIME_PLAYER_JUST_DIED = "TimePlayerJustDied";
//    public static final String LONGEST_TIME_LIVED = "LongestTimeLived";
    // Logger
    public static final Logger logger = LoggerFactory.getLogger(MOD_ID);

    private static final Config _cfg = new ConfigManager<Config>(MOD_ID, logger).load(Config.class);
    private static final String DAYS_LIVED_VARIABLE = "{daysLived}";
    private static final String PREVIOUS_DAYS_LIVED_VARIABLE = "{previousDaysLived}";
    private static final String PLAYER_NAME_VARIABLE = "{playerName}";

    @Override
    public void onInitialize() {

        // Register the commands
        Commander.registerCommands("timelived", _cfg);

        // Register an event when the server starts
        ServerLifecycleEvents.SERVER_STARTING.register((server) -> {
            // Set the server instance at startup
            _server = server;

            // Clear any existing stats
            playerLifeStats.clear();

            // Load the stats
            playerLifeStats = StatFileManager.load(server, PlayerStatsCollection.class);
            if (playerLifeStats == null) {
                playerLifeStats = new PlayerStatsCollection();
            }

        });

        // Register an event when the server is stopping
        ServerLifecycleEvents.SERVER_STOPPING.register((server) -> {
            // Server is stopping, flush the stats to the JSON file
            StatFileManager.save(server, playerLifeStats);
        });

        // Register an event after the server saves the world so that we also save the stats file
        ServerLifecycleEvents.AFTER_SAVE.register((server, flush, force) -> {
            StatFileManager.save(server, playerLifeStats);
        });

        // Register event when player joins server
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            var player = handler.player;

            // If no data, create new instance
            var pls = TimeLived.playerLifeStats.getOrDefault(player.getUUID(), null);
            if (pls == null) {
                // Create new player stat instance
                pls = new PlayerStats();

                // Set some initial properties
                pls.name = player.getDisplayName().getString();

                // Get the world time
                var worldTime = server.overworld().getOverworldClockTime();

                // Set the time the player last died since this is their first time connecting with this mod enabled
                pls.timePlayerLastDied = worldTime;

                // Create a new life to track
                var playerLife = new PlayerLife();

                // Instantiate new life
                playerLife.spawn = new LifeSpawn();
                playerLife.spawn.timestampWorld = worldTime;
                playerLife.spawn.timestampWall = Instant.now().toEpochMilli();

                // Add the new life to the stats
                pls.lives.add(playerLife);

                // Add the life stats to the hash map
                TimeLived.playerLifeStats.put(player.getUUID(), pls);
            }
        });

        // Register event when player disconnects
        ServerPlayConnectionEvents.DISCONNECT.register(((handler, server) -> {
            // When the player leaves, mark the data for clearing. This will get cleared
            // if the player loads another world and the nbt data is read into the hash table,
            // OR if the player joins a new world and the nbt data is not cleared and the
            // needsHashDataCleared flag is set.
            // TOOD: Do we need this?
        }));

        // Register when player respawns
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            // If the player is alive, then do nothing. This can happen if the player respawns, but
            // not as a result of death, live traveling to the overworld from the end.
            if (alive) {
                return;
            }

            // Once the player respawns, calculate how long the player lived for by taking the last
            // time of death, how long they were dead for, and the current world time.
            // First, get the player death data from the hashmap if it exists
            var pls = playerLifeStats.get(oldPlayer.getUUID());
            if (pls == null) {
                return;
            }

            // Get the current world
            var world = _server.overworld();
            var worldTime = world.getOverworldClockTime();

            // After the player respawns, we need to create a new life
            var newLife = new PlayerLife();
            newLife.spawn = new LifeSpawn();
            newLife.spawn.timestampWall = Instant.now().toEpochMilli();
            newLife.spawn.timestampWorld = worldTime;

            // Add the new life to the player's life stats
            pls.lives.add(newLife);

            // Calculate how long the player lived.
            var timeLived = 0L;
            if (_cfg.useWorldTime) {
                timeLived = pls.timePlayerJustDied - pls.timePlayerLastDied;
            } else {
                // Get the previous life and grab the time since death stat (0 if it wasn't saved)
                timeLived = PlayerStats.getRecordedTimeSinceDeath(pls.getPreviousLife());
            }

            // Get the player's record from before the life that just ended, for the configured mode
            var previousRecord = pls.getRecord(_cfg.useWorldTime, pls.getPreviousLife());

            // Get how many days the player lived
            var daysLived = getTimeLivedInDays(timeLived);
            var previousDaysLived = getTimeLivedInDays(previousRecord);

            // Since the world is still ticking while the player is dead, update the last time of death
            // after the player has respawned.
            pls.timePlayerLastDied = worldTime;

            // Get message to send to the player
            var msg = getTimeLivedMessage(_cfg.timeLivedMessages, daysLived, previousDaysLived, newPlayer);
            if (msg != null) {
                // If days are negative... then the player must have traveled back in time!
                if (_cfg.timeTravelMessage != null && daysLived < 0) {
                    msg.append(" ");
                    var timeTravelMsg = _cfg.timeTravelMessage;
                    timeTravelMsg = replaceVariable(timeTravelMsg, daysLived, previousDaysLived, newPlayer);
                    msg.append(Component.literal(timeTravelMsg));
                }

                // Output the chat message to the player
                newPlayer.sendSystemMessage(msg.withStyle(ChatFormatting.GREEN));
            }

            // Check if the player reached a new personal record and send a message if they did.
            if (didPlayerBeatPersonalRecord(timeLived, previousRecord, pls)) {
                sendNewRecordMessage(newPlayer, daysLived, previousDaysLived, false);
            }

            // Check if the player beat a world record and send a message if they did.
            if (didPlayerBeatWorldRecord(timeLived, previousRecord, newPlayer)) {
                sendNewRecordMessage(newPlayer, daysLived, previousDaysLived, true);
            }

        });

    }

    /**
     * Checks if the player beat their record days lived
     *
     * @param timeLived  The ticks the player has lived for
     * @param lastRecord The player's record before this life, in world time or play time depending on the configured mode
     * @param pls        The player life data
     * @return True if the player exceeded their last record
     */
    public boolean didPlayerBeatPersonalRecord(long timeLived, long lastRecord, PlayerStats pls) {
        if (timeLived <= lastRecord) {
            return false;
        }

        // If the mode is world time, then use the longestTimeLived.
        if (_cfg.useWorldTime) {
            pls.longestTimeLived = timeLived;
        }

        // Return true if the player's last record was greater than 0.
        return lastRecord > 0;
    }

    /**
     * Checks if the player beat the world record
     *
     * @param timeLived            The ticks the player has lived for
     * @param previousPersonalBest The player's own record before this life, depending on world or play time mode
     * @param player               The player
     * @return True if the player that just died lived longer than their previous life
     */
    public boolean didPlayerBeatWorldRecord(long timeLived, long previousPersonalBest, ServerPlayer player) {
        // Get the stats from all other players. Since the player that just died already had their stats
        // recorded, we can't use that, so we use the player's previous personal best instead.
        var worldRecordFromOthers = TimeLived.playerLifeStats.getWorldRecord(_server, _cfg.useWorldTime, player.getUUID());
        // If the world record is greater than the player's personal best, use that, otherwise the player's personal best is the
        // new world record.
        var recordToBeat = Math.max(worldRecordFromOthers != null ? worldRecordFromOthers.timeLived() : 0, previousPersonalBest);

        // If the record to beat is greater than 0, and the time lived of the player is greater than the record to beat,
        // then the player has beat the world record.
        return recordToBeat > 0 && timeLived > recordToBeat;
    }

    /**
     * Sends a message to the player that they have beat their record. Also sends a message to other
     * players if configured.
     *
     * @param newPlayer         The player who died after respawn
     * @param daysLived         The number of days lived
     * @param previousDaysLived The previous record days lived
     */
    private void sendNewRecordMessage(ServerPlayer newPlayer, double daysLived, double previousDaysLived, boolean beatWorldRecord) {

        // Output the chat message to the player if the player only beat their personal record.
        if (_cfg.newRecordMessage != null && !beatWorldRecord) {
            var msg = replaceVariable(_cfg.newRecordMessage, daysLived, previousDaysLived, newPlayer);
            newPlayer.sendSystemMessage(Component.literal(msg).withStyle(ChatFormatting.AQUA));
        }

        // If the player beat the world record, use the world record message. Otherwise, use the personal record message.
        var msgToOthers = beatWorldRecord ? _cfg.newWorldRecordMessage : _cfg.newRecordMessage;

        // Check if we should send message to others
        if (_cfg.enableMessagesToOthers && msgToOthers != null) {
            // Get the players on the server
            if (_server != null) {
                var playerManager = _server.getPlayerList();
                var players = playerManager.getPlayers();
                // Loop through each player and send a message, alerting everyone else of the dead player's death.
                for (var player : players) {
                    if (player != newPlayer) {
                        // Send player a message
                        var msg = replaceVariable(msgToOthers, daysLived, previousDaysLived, newPlayer);
                        player.sendSystemMessage(Component.literal(msg).withStyle(ChatFormatting.AQUA));
                    }
                }
            }
        }
    }

    /**
     * Calculates the number of days the player lived from the ticks.
     *
     * @param timeLived The ticks the player lived
     * @return The number of days the player lived
     */
    public static double getTimeLivedInDays(long timeLived) {
        return (double) timeLived / 24000;
    }

    /**
     * Formats the time lived to days.
     *
     * @param daysLived The number of days the player lived
     * @return The formatted number of days the player lived
     */
    public static String formatDaysLived(double daysLived) {
        var df = new DecimalFormat("#.##");
        return df.format(daysLived);
    }

    /**
     * Gets a message for the user
     *
     * @param messages          An array list of messages to choose from
     * @param daysLived         The number of days the player lived
     * @param previousDaysLived The previous number of days the player lived
     * @param player            The player entity
     * @return Custom message
     */
    public static MutableComponent getTimeLivedMessage(@NotNull ArrayList<TimeLivedMessage> messages, double daysLived, double previousDaysLived, ServerPlayer player) {
        String msg = null;

        // Check the days lived and get the appropriate message
        for (var tlm : messages) {
            // Check if message starting with the largest first.
            if (daysLived >= tlm.minDaysLived) {
                // Iterate the messages and grab all the ones with the same min days
                var messageBank = buildMessageBank(messages, tlm.minDaysLived);
                // Grab a random message from the array in the hash map for that range
                var randomMessage = pickRandom(messageBank);
                // The random message will be the one to use
                msg = randomMessage.getRandomMessage();
                break;
            }
        }

        // Choose first message if we didn't find a valid one.
        if (msg == null && !messages.isEmpty()) {
            // Since messages are sorted from highest to lowest days, pick the last element as default
            var tlm = messages.getLast();
            // Iterate the messages and grab all the ones with the same min days
            var messageBank = buildMessageBank(messages, tlm.minDaysLived);
            // And get a random message from the set.
            var randomMessage = pickRandom(messageBank);
            msg = randomMessage.getRandomMessage();
        }

        if (msg != null) {
            // Replace variables with data
            msg = replaceVariable(msg, daysLived, previousDaysLived, player);

            return Component.literal(msg);
        } else {
            return null;
        }
    }

    /**
     * Builds a list of messages with the same min days lived value
     *
     * @param messages     List of all messages
     * @param minDaysLived Min days lived
     * @return List of all messages with same min days lived
     */
    private static ArrayList<TimeLivedMessage> buildMessageBank(ArrayList<TimeLivedMessage> messages, double minDaysLived) {
        // Create an array list to store messages of the same min days
        var messageBank = new ArrayList<TimeLivedMessage>();

        // Iterate the messages and grab all the ones with the same min days
        for (var m : messages) {
            if (m.minDaysLived == minDaysLived) {
                messageBank.add(m);
            }
        }

        return messageBank;
    }

    /**
     * Picks a random message from a list
     *
     * @param messages An array of messages
     * @return A random message from the array
     */
    private static TimeLivedMessage pickRandom(ArrayList<TimeLivedMessage> messages) {
        return messages.get(
                ThreadLocalRandom.current().nextInt(messages.size())
        );
    }

    /**
     * Replaces the variable with formatted data
     *
     * @param msg               The message to search
     * @param daysLived         The number of days the player lived
     * @param previousDaysLived The number of previous days the player lived
     * @param player            The player
     * @return The formatted string
     */
    public static String replaceVariable(@NotNull String msg, double daysLived, double previousDaysLived, ServerPlayer player) {
        return replaceVariable(msg, daysLived, previousDaysLived, player.getDisplayName().getString());
    }

    /**
     * Replaces the variable with formatted data
     *
     * @param msg               The message to search
     * @param daysLived         The number of days the player lived
     * @param previousDaysLived The number of previous days the player lived
     * @param playerName        The player's name
     * @return The formatted string
     */
    public static String replaceVariable(@NotNull String msg, double daysLived, double previousDaysLived, String playerName) {
        var newMsg = msg;
        // Get formatted days lived and previous days lived (record)
        var formattedDays = formatDaysLived(daysLived);
        var formattedPreviousDays = formatDaysLived(previousDaysLived);
        // Replace variables with data
        newMsg = newMsg.replace(DAYS_LIVED_VARIABLE, formattedDays);
        newMsg = newMsg.replace(PREVIOUS_DAYS_LIVED_VARIABLE, formattedPreviousDays);

        newMsg = newMsg.replace(PLAYER_NAME_VARIABLE, playerName);

        return newMsg;
    }

    /**
     * Gets the current config
     *
     * @return A config object
     */
    public static Config get_cfg() {
        return _cfg;
    }

    /**
     * Gets the death data for a player
     *
     * @param player The player to get the death data for
     * @return The player death data
     */
    public static PlayerStats getPlayerLifeStats(ServerPlayer player) {
        return playerLifeStats.getOrDefault(player.getUUID(), null);
    }

    /**
     * Gets the time the player is/was alive for
     *
     * @param player The player
     * @param pls    Player life data
     * @return The time the player is/was alive for
     */
    public static long getTimeAlive(ServerPlayer player, PlayerStats pls, boolean useWorldTime) {
        if (pls == null) {
            return 0;
        }

        if (player.isAlive()) {
            // Get the current world if using world time
            if (useWorldTime) {
                var world = _server.overworld();
                return world.getOverworldClockTime() - pls.timePlayerLastDied;
            } else {
                // Just get the time since last death stat from the player
                return getPlayerTimeSinceDeathStat(player);
            }

        } else {
            if (useWorldTime) {
                // Player is still dead, so the calculation is when they last died - the time they just died.
                return pls.timePlayerJustDied - pls.timePlayerLastDied;
            } else {
                // If they player hasn't respawned yet, then they are still dead. Just return time since last death.
                // Get the previous life and grab the time since death stat
                return PlayerStats.getRecordedTimeSinceDeath(pls.getPreviousLife());
            }

        }
    }

    /**
     * Gets the player's time since death stat
     *
     * @param player The player
     * @return The time since last death
     */
    private static int getPlayerTimeSinceDeathStat(ServerPlayer player) {
        return player.getStats().getValue(Stats.CUSTOM, Stats.TIME_SINCE_DEATH);
    }

//    /**
//     * Gets the max time the player has been alive for.
//     *
//     * @param player The player
//     * @return The max time the player has lived
//     */
//    public static long getMaxTimeLived(ServerPlayer player) {
//        // Get the player death data for a player and check their longest time lived.
//        // If they are still alive, and they lived longer than their previous record,
//        // return their current time lived.
//        var playerDeathData = getPlayerLifeStats(player);
//        if (playerDeathData == null) {
//            return 0;
//        }
//
//        // Use world time if the player is alive, or the time they just died if they are still dead
//        var timeAlive = getTimeAlive(player, playerDeathData, );
//        return Math.max(playerDeathData.longestTimeLived, timeAlive);
//    }
}
