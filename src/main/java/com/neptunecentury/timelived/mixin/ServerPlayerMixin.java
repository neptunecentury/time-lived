package com.neptunecentury.timelived.mixin;

import com.neptunecentury.timelived.LifeDeath;
import com.neptunecentury.timelived.PlayerStats;
import com.neptunecentury.timelived.StatFileManager;
import com.neptunecentury.timelived.TimeLived;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.stats.Stats;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.ChatFormatting;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.time.Instant;

@Mixin(ServerPlayer.class)
public class ServerPlayerMixin {

    @Inject(at = @At("HEAD"), method = "die")
    private void mixinOnDeath(DamageSource source, CallbackInfo ci) {
        var server = TimeLived._server;
        if (server == null) {
            return;
        }

        var world = server.overworld();
        var worldTime = world.getOverworldClockTime();

        // Get the player object
        var thisPlayer = (ServerPlayer) (Object) this;

        // Get the time the player died
        var timePlayerJustDied = worldTime;

        // Get the player's stats
        var pls = TimeLived.playerLifeStats.getOrDefault(thisPlayer.getUUID(), null);
        if (pls == null) {
            return;
        }

        // Set name in case it has changed
        pls.name = thisPlayer.getDisplayName().getString();

        // Get the current life of the player
        var currentLife = pls.getCurrentLife();
        if (currentLife == null) {
            return;
        }

        // Get loaded config
        var cfg = TimeLived.get_cfg();

        // Create a new death for this life since the player just died
        currentLife.death = new LifeDeath();
        currentLife.death.cause = source.toString();
        currentLife.death.timestampWorld = worldTime;
        currentLife.death.timestampWall = Instant.now().toEpochMilli();

        // For each custom stat that is in the configuration, grab a snapshot of them and store them
        // so they can be serialized later.
        for(var statName : cfg.customStats){

            // Parse the stat into an identifier
            var parsedStat = Identifier.tryParse(statName);
            if (parsedStat == null){
                // Log a warning that the stat couldn't be parsed
                TimeLived.logger.warn("Stat name {} is invalid", statName);
                continue;
            }

            // Look up the stat first to make sure it exists
            var customStat = BuiltInRegistries.CUSTOM_STAT.getOptional(parsedStat).orElse(null);
            if (customStat == null) {
                // Log a warning to the console that the stat doesn't exist
                TimeLived.logger.warn("Stat {} does not exist", parsedStat);
                continue;
            }

            var stat = thisPlayer.getStats().getValue(Stats.CUSTOM, customStat);
            // Add the stat to the hashmap
            currentLife.death.statistics.put(statName, stat);
        }

        // Update last time player died in the hashmap - this is how the old nbt data was stored in case players
        // may want to use the old style stats.
        pls.timePlayerJustDied = timePlayerJustDied;
        // Calculate how long the player lived. In play time mode, use the time since death stat that was just
        // saved because when the player respawns, the time since death stat will be reset to 0.
        var timeLived = cfg.useWorldTime ? pls.timePlayerJustDied - pls.timePlayerLastDied : PlayerStats.getRecordedTimeSinceDeath(currentLife);
        // Get how many days the player lived, and their record before this life
        var daysLived = TimeLived.getTimeLivedInDays(timeLived);
        var previousDaysLived = TimeLived.getTimeLivedInDays(pls.getRecord(cfg.useWorldTime, currentLife));

        // Save the stats. Do we want to do this here? Does it hurt anything?
        StatFileManager.save(server, TimeLived.playerLifeStats);

        // Broadcast messages to other players on the server
        if (cfg.enableMessagesToOthers && !cfg.timeLivedMessagesToOthers.isEmpty()) {
            // Get message to send
            var msg = TimeLived.getTimeLivedMessage(cfg.timeLivedMessagesToOthers, daysLived, previousDaysLived, thisPlayer);
            if (msg != null) {
                // Get the players on the server
                var playerManager = server.getPlayerList();
                var players = playerManager.getPlayers();
                // Loop through each player and send a message, alerting everyone of the dead player's death.
                for (var player : players) {
                    if (player != thisPlayer) {
                        // Send player a message
                        player.sendSystemMessage(msg.withStyle(ChatFormatting.GREEN));
                    }
                }

            }
        }

    }

}

