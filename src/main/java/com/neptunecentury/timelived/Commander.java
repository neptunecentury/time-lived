package com.neptunecentury.timelived;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;

public class Commander {

    /**
     * Registers the commands used by the mod
     *
     * @param commandName The root command name
     */
    public static void registerCommands(String commandName, Config cfg) {

        // Register the command tree
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(Commands.literal(commandName)
                        // Register query command
                        .then(Commands.literal("query")
                                        .then(Commands.literal("player")
                                                // Add argument for a player entity
                                                .then(Commands.argument("player", EntityArgument.players())
                                                        .executes(context -> {
                                                                    var players = EntityArgument.getPlayers(context, "player");

                                                                    players.forEach((player) -> {
                                                                        // Get the stats for the player
                                                                        var pls = TimeLived.getPlayerLifeStats(player);
                                                                        if (pls != null) {
                                                                            // Get the time the player is alive for.
                                                                            var timeAlive = TimeLived.getTimeAlive(player, pls, cfg.useWorldTime);
                                                                            // Get the formatted time lived
                                                                            var daysLived = TimeLived.getTimeLivedInDays(timeAlive);
                                                                            // Get the player's record for the configured mode. If the player is
                                                                            // dead and hasn't respawned yet, leave out the life that just ended so
                                                                            // the record is the one from before it.
                                                                            var excludedLife = player.isAlive() ? null : pls.getPreviousLife();
                                                                            var previousRecord = pls.getRecord(cfg.useWorldTime, excludedLife);
                                                                            var finalPreviousDaysLived = TimeLived.getTimeLivedInDays(previousRecord);
                                                                            context.getSource().sendSuccess(() -> {
                                                                                var msg = cfg.queryPlayerMessage;
                                                                                msg = TimeLived.replaceVariable(msg, daysLived, finalPreviousDaysLived, player);
                                                                                return Component.literal(msg).withStyle(ChatFormatting.GREEN);
                                                                            }, false);
                                                                        } else {
                                                                            // Could not find the stats for the player
                                                                            context.getSource().sendSuccess(() -> {
                                                                                var msg = cfg.statsNotFoundMessage;
                                                                                msg = TimeLived.replaceVariable(msg, 0, 0, player);
                                                                                return Component.literal(msg).withStyle(ChatFormatting.RED);
                                                                            }, false);
                                                                        }
                                                                    });
                                                                    return 1;
                                                                }
                                                        )
                                                ))
//                        .then(Commands.literal("all").executes(context -> {
//                            // TODO: get for all players and list them out
//                        }))
                                        // Add command to get world record
                                        .then(Commands.literal("worldRecord").executes(context -> {
                                            // We need to get all the players currently on the server.
                                            // Find the player with the longest time-lived record, including current living time.
                                            // A player may be still alive and already broke an existing record, so, get the time
                                            // a player has lived and their previous record and return whichever is greater

                                            // Find the player with the longest time lived
                                            var worldRecord = TimeLived.playerLifeStats.getWorldRecord(TimeLived._server, cfg.useWorldTime);
                                            // No world record available
                                            if (worldRecord == null) {
                                                context.getSource().sendSuccess(() ->
                                                        Component.literal(cfg.noWorldRecordMessage).withStyle(ChatFormatting.YELLOW), false);
                                                return 1;
                                            }

                                            // Get the stats of the player with the world record
                                            var pls = worldRecord.stats();

                                            // If there is a record holder, send player the message with record stats
                                            if (pls != null) {
                                                // Display the world record to the user
                                                long finalMaxTimeLived = worldRecord.timeLived();

                                                context.getSource().sendSuccess(() -> {
                                                    // Get the formatted time lived
                                                    var daysLived = TimeLived.getTimeLivedInDays(finalMaxTimeLived);
                                                    var previousDaysLived = TimeLived.getTimeLivedInDays(pls.longestTimeLived);

                                                    var msg = cfg.queryWorldRecordMessage;
                                                    msg = TimeLived.replaceVariable(msg, daysLived, previousDaysLived, pls.name);
                                                    return Component.literal(msg).withStyle(ChatFormatting.GREEN);
                                                }, false);
                                            }

                                            return 1;
                                        }))
                        )
        ));
    }


}
