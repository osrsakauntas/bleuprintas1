package com.kodari.lostknowledge;

import com.cryptomorin.xseries.XMaterial;
import com.kodari.lostknowledge.command.BlueprintCommand;
import com.kodari.lostknowledge.gui.BlueprintMenu;
import com.kodari.lostknowledge.listener.BlueprintListener;
import com.kodari.lostknowledge.loot.LootTableManager;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

public final class LostKnowledgePlugin extends JavaPlugin {
    private FileConfiguration messages;
    private BlueprintService blueprintService;
    private LootTableManager lootTableManager;
    private BlueprintMenu blueprintMenu;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveResourceIfMissing("blueprints.yml");
        saveResourceIfMissing("loot-tables.yml");
        saveResourceIfMissing("messages.yml");
        updateBlueprintDefinitionsIfNeeded();
        loadMessages();
        blueprintService = new BlueprintService(this);
        blueprintService.reload();
        lootTableManager = new LootTableManager(this, blueprintService);
        lootTableManager.reload();
        blueprintMenu = new BlueprintMenu(blueprintService);
        Bukkit.getPluginManager().registerEvents(new BlueprintListener(this, blueprintService, blueprintMenu), this);
        Bukkit.getPluginManager().registerEvents(lootTableManager, this);
        BlueprintCommand executor = new BlueprintCommand(this, blueprintService, blueprintMenu, lootTableManager);
        if (getCommand("blueprint") != null) {
            getCommand("blueprint").setExecutor(executor);
            getCommand("blueprint").setTabCompleter(executor);
        }
    }

    @Override
    public void onDisable() {
        if (blueprintService != null) {
            blueprintService.saveProgress();
        }
    }

    public void reloadPluginData() {
        reloadConfig();
        updateBlueprintDefinitionsIfNeeded();
        loadMessages();
        blueprintService.reload();
        lootTableManager.reload();
    }

    public Material getResearchTableMaterial() {
        return XMaterial.matchXMaterial(getConfig().getString("research-table.material", "SMITHING_TABLE"))
                .map(XMaterial::parseMaterial).orElse(null);
    }

    public int getResearchCommandDistance() {
        return Math.max(1, getConfig().getInt("research-table.command-distance", 5));
    }

    public String message(String key, String... replacements) {
        String text = messages.getString(key, key).replace("%prefix%", messages.getString("prefix", ""));
        for (int index = 0; index + 1 < replacements.length; index += 2) {
            text = text.replace("%" + replacements[index] + "%", replacements[index + 1]);
        }
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    public void giveItem(Player player, ItemStack item) {
        if (item != null) {
            player.getInventory().addItem(item).values().forEach(overflow ->
                    player.getWorld().dropItemNaturally(player.getLocation(), overflow));
        }
    }

    private void saveResourceIfMissing(String name) {
        if (!new File(getDataFolder(), name).exists()) {
            saveResource(name, false);
        }
    }

    private void updateBlueprintDefinitionsIfNeeded() {
        File blueprintFile = new File(getDataFolder(), "blueprints.yml");
        FileConfiguration config = YamlConfiguration.loadConfiguration(blueprintFile);
        if (config.getInt("blueprint-format", 0) >= 6) {
            return;
        }
        File lootFile = new File(getDataFolder(), "loot-tables.yml");
        FileConfiguration loot = YamlConfiguration.loadConfiguration(lootFile);
        try (InputStreamReader blueprints = new InputStreamReader(getResource("blueprints.yml"), StandardCharsets.UTF_8);
             InputStreamReader lootDefaultsReader = new InputStreamReader(getResource("loot-tables.yml"), StandardCharsets.UTF_8)) {
            FileConfiguration defaults = YamlConfiguration.loadConfiguration(blueprints);
            FileConfiguration lootDefaults = YamlConfiguration.loadConfiguration(lootDefaultsReader);
            for (String id : List.of("blast_furnace", "saddle")) {
                String path = "blueprints." + id;
                if (!config.contains(path)) {
                    ConfigurationSection definition = defaults.getConfigurationSection(path);
                    config.createSection(path, definition.getValues(false));
                }
            }
            for (String path : List.of("caches.common.blueprints", "fragments.trade_token.blueprints")) {
                List<String> ids = config.getStringList(path);
                for (String id : List.of("blast_furnace", "saddle")) {
                    if (!ids.contains(id)) {
                        ids.add(id);
                    }
                }
                config.set(path, ids);
            }
            for (String path : List.of("structures.village_blacksmith.rewards.blast_furnace",
                    "structures.simple_dungeon.rewards.saddle", "structures.desert_temple.rewards.saddle",
                    "structures.nether_bridge.rewards.saddle")) {
                if (!loot.contains(path)) {
                    loot.createSection(path, lootDefaults.getConfigurationSection(path).getValues(false));
                }
            }
            loot.save(lootFile);
            ConfigurationSection definitions = config.getConfigurationSection("blueprints");
            if (definitions != null) {
                for (String id : definitions.getKeys(false)) {
                    config.set("blueprints." + id + ".item-material", "FLOWER_BANNER_PATTERN");
                    config.set("blueprints." + id + ".color", "&d&l");
                }
            }
            config.set("blueprint-format", 6);
            config.save(blueprintFile);
        } catch (IOException exception) {
            getLogger().severe("Could not add new blueprint definitions: " + exception.getMessage());
        }
    }

    private void loadMessages() {
        File file = new File(getDataFolder(), "messages.yml");
        messages = YamlConfiguration.loadConfiguration(file);
        try (InputStreamReader reader = new InputStreamReader(getResource("messages.yml"), StandardCharsets.UTF_8)) {
            FileConfiguration defaults = YamlConfiguration.loadConfiguration(reader);
            boolean updateDesign = messages.getInt("design-format", 0) < defaults.getInt("design-format", 1);
            messages.setDefaults(defaults);
            if (updateDesign) {
                File backup = new File(getDataFolder(), "messages-before-design.yml");
                if (file.exists() && !backup.exists()) {
                    Files.copy(file.toPath(), backup.toPath());
                }
                for (String key : defaults.getKeys(false)) {
                    messages.set(key, defaults.get(key));
                }
                messages.save(file);
            }
        } catch (IOException exception) {
            getLogger().severe("Could not load default messages: " + exception.getMessage());
        }
    }
}