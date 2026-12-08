package com.kodari.lostknowledge;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.Locale;

public final class RacePluginIntegration {
    private final LostKnowledgePlugin plugin;

    public RacePluginIntegration(LostKnowledgePlugin plugin) {
        this.plugin = plugin;
    }

    public String getRaceId(Player player) {
        Plugin racePlugin = getRacePlugin();
        if (racePlugin == null) {
            return null;
        }
        try {
            Object race = getRace(racePlugin, player);
            Object id = race == null ? null : race.getClass().getMethod("getId").invoke(race);
            return id instanceof String ? ((String) id).toLowerCase(Locale.ROOT) : null;
        } catch (ReflectiveOperationException | LinkageError exception) {
            plugin.getLogger().warning("Could not read player race: " + exception.getMessage());
            return null;
        }
    }

    public boolean isInRaceTerritory(Player player, Location location) {
        Plugin racePlugin = getRacePlugin();
        if (racePlugin == null || location == null || location.getWorld() == null) {
            return false;
        }
        try {
            Object race = getRace(racePlugin, player);
            if (race == null || !location.getWorld().getName().equals(race.getClass().getMethod("getWorld").invoke(race))) {
                return false;
            }
            Object borderManager = racePlugin.getClass().getMethod("getBorderManager").invoke(racePlugin);
            return borderManager != null && Boolean.TRUE.equals(borderManager.getClass()
                    .getMethod("isInside", race.getClass(), Location.class).invoke(borderManager, race, location));
        } catch (ReflectiveOperationException | LinkageError exception) {
            plugin.getLogger().warning("Could not check race territory: " + exception.getMessage());
            return false;
        }
    }

    private Plugin getRacePlugin() {
        Plugin racePlugin = Bukkit.getPluginManager().getPlugin("RaceBorderProgression");
        return racePlugin != null && racePlugin.isEnabled() ? racePlugin : null;
    }

    private Object getRace(Plugin racePlugin, Player player) throws ReflectiveOperationException {
        Object manager = racePlugin.getClass().getMethod("getRaceManager").invoke(racePlugin);
        return manager == null ? null : manager.getClass().getMethod("getRace", Player.class).invoke(manager, player);
    }
}