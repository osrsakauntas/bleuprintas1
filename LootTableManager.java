package com.kodari.lostknowledge.loot;

import com.kodari.lostknowledge.BlueprintService;
import com.kodari.lostknowledge.LostKnowledgePlugin;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

public final class LootTableManager implements Listener {
    private final LostKnowledgePlugin plugin;
    private final BlueprintService blueprintService;
    private FileConfiguration lootConfig;

    public LootTableManager(LostKnowledgePlugin plugin, BlueprintService blueprintService) {
        this.plugin = plugin;
        this.blueprintService = blueprintService;
    }

    public void reload() {
        File file = new File(plugin.getDataFolder(), "loot-tables.yml");
        lootConfig = YamlConfiguration.loadConfiguration(file);
        if (!lootConfig.contains("custom-structures")) {
            try (InputStreamReader reader = new InputStreamReader(plugin.getResource("loot-tables.yml"), StandardCharsets.UTF_8)) {
                ConfigurationSection defaults = YamlConfiguration.loadConfiguration(reader)
                        .getConfigurationSection("custom-structures");
                if (defaults != null) {
                    for (String path : defaults.getKeys(true)) {
                        if (!defaults.isConfigurationSection(path)) {
                            lootConfig.set("custom-structures." + path, defaults.get(path));
                        }
                    }
                    lootConfig.save(file);
                }
            } catch (IOException exception) {
                plugin.getLogger().severe("Could not add custom structure loot settings: " + exception.getMessage());
            }
        }
    }

    public ConfigurationSection getStructure(String id) {
        return lootConfig.getConfigurationSection("structures." + id.toLowerCase(Locale.ROOT));
    }

    public List<String> getStructureIds() {
        ConfigurationSection structures = lootConfig.getConfigurationSection("structures");
        return structures == null ? List.of() : new ArrayList<>(structures.getKeys(false));
    }

    @EventHandler(ignoreCancelled = true)
    public void onLootGenerate(LootGenerateEvent event) {
        if (event.isPlugin() || event.getInventoryHolder() == null) {
            return;
        }
        NamespacedKey table = event.getLootTable().getKey();
        ConfigurationSection structures = lootConfig.getConfigurationSection("structures");
        if (structures != null) {
            for (String id : structures.getKeys(false)) {
                ConfigurationSection structure = structures.getConfigurationSection(id);
                if (structure == null) {
                    continue;
                }
                List<String> tables = structure.getStringList("loot-tables");
                if (!tables.contains(table.toString())
                        && !(table.getNamespace().equals("minecraft") && tables.contains(table.getKey()))) {
                    continue;
                }
                addReward(event, structure);
                return;
            }
        }
        ConfigurationSection custom = lootConfig.getConfigurationSection("custom-structures");
        if (!table.getNamespace().equals("minecraft") && custom != null && custom.getBoolean("enabled", true)) {
            addReward(event, custom);
        }
    }

    private void addReward(LootGenerateEvent event, ConfigurationSection settings) {
        double chance = Math.max(0, Math.min(100, settings.getDouble("blueprint-chance", 0)));
        if (ThreadLocalRandom.current().nextDouble(100) < chance) {
            ItemStack reward = chooseReward(settings.getConfigurationSection("rewards"));
            if (reward != null) {
                event.getLoot().add(reward);
            }
        }
    }

    private ItemStack chooseReward(ConfigurationSection rewards) {
        if (rewards == null) {
            return null;
        }
        int totalWeight = 0;
        List<ConfigurationSection> weighted = new ArrayList<>();
        for (String id : rewards.getKeys(false)) {
            ConfigurationSection reward = rewards.getConfigurationSection(id);
            if (reward != null && reward.getInt("weight", 0) > 0) {
                totalWeight += reward.getInt("weight");
                weighted.add(reward);
            }
        }
        if (totalWeight == 0) {
            return null;
        }
        int roll = ThreadLocalRandom.current().nextInt(totalWeight);
        for (ConfigurationSection reward : weighted) {
            roll -= reward.getInt("weight");
            if (roll < 0) {
                return blueprintService.createRewardItem(reward.getString("type"), reward.getString("id"));
            }
        }
        return null;
    }
}