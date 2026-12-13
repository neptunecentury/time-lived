package com.neptunecentury.timelived.mixin;

import com.neptunecentury.timelived.LifeDeath;
import com.neptunecentury.timelived.TimeLived;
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

        // Get the current life of the player
        var currentLife = pls.getCurrentLife();
        if (currentLife == null) {
            return;
        }

        // Create a new death for this life since the player just died
        currentLife.death = new LifeDeath();
        currentLife.death.cause = source.toString();
        currentLife.death.timestampWorld = worldTime;
        currentLife.death.timestampWall = Instant.now().toEpochMilli();

        // TODO: Track stats
        //newPlayer.getStats().getValue(Stats.CUSTOM, Stats.TIME_SINCE_DEATH);

        // Update last time player died in the hashmap - this is how the old nbt data was stored in case players
        // may want to use the old style stats.
        pls.timePlayerJustDied = timePlayerJustDied;
        // Calculate how long the player lived.
        var timeLived = pls.timePlayerJustDied - pls.timePlayerLastDied;
        // Get how many days the player lived
        var daysLived = TimeLived.getDaysLived(timeLived);
        var previousDaysLived = TimeLived.getDaysLived(pls.longestTimeLived);

        // Get loaded config
        var cfg = TimeLived.get_cfg();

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

//    @Inject(at = @At("HEAD"), method = "readAdditionalSaveData")
//    private void mixinReadCustomDataFromNbt(ValueInput input, CallbackInfo ci) {
//
//        ServerPlayer thisObject = (ServerPlayer) (Object) this;
//        // Get the time the player last died from the nbt tag
//        //var playerDeathNbtData = nbt.getCompound(TimeLived.TIME_LIVED_PLAYER_DEATH_DATA);
//        var playerDeathNbtData = input.child(TimeLived.TIME_LIVED_PLAYER_DEATH_DATA);
//        var playerDeathData = new PlayerDeathData();
//
//        if (playerDeathNbtData.isPresent()){
//            var nbtData = playerDeathNbtData.get();
//            // Read data
//            playerDeathData.timePlayerLastDied = nbtData.getLongOr(TimeLived.TIME_PLAYER_LAST_DIED, 0);
//            playerDeathData.timePlayerJustDied = nbtData.getLongOr(TimeLived.TIME_PLAYER_JUST_DIED, 0);
//            playerDeathData.longestTimeLived = nbtData.getLongOr(TimeLived.LONGEST_TIME_LIVED, 0);
//        }
//
//        // Update last time player died in the hashmap
//        TimeLived.playerDeathDataHash.put(thisObject.getUUID(), playerDeathData);
//    }
//
//    @Inject(at = @At("HEAD"), method = "addAdditionalSaveData")
//    private void mixinWriteCustomDataToNbt(ValueOutput output, CallbackInfo ci) {
//        ServerPlayer thisObject = (ServerPlayer) (Object) this;
//        // Get the time the player last died from the hashmap
//        var playerDeathData = TimeLived.playerDeathDataHash.getOrDefault(thisObject.getUUID(), null);
//        if (playerDeathData == null) {
//            return;
//        }
//
//        // Create compound to store our custom data
//        var playerDeathNbtData = new CompoundTag();
//        playerDeathNbtData.putLong(TimeLived.TIME_PLAYER_LAST_DIED, playerDeathData.timePlayerLastDied);
//        playerDeathNbtData.putLong(TimeLived.TIME_PLAYER_JUST_DIED, playerDeathData.timePlayerJustDied);
//        playerDeathNbtData.putLong(TimeLived.LONGEST_TIME_LIVED, playerDeathData.longestTimeLived);
//        // Put the player death data nbt compound into the custom data nbt compound.
//        output.store(TimeLived.TIME_LIVED_PLAYER_DEATH_DATA, CompoundTag.CODEC, playerDeathNbtData);
//
//    }

}

