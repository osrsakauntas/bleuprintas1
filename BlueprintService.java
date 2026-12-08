package com.kodari.lostknowledge;

import com.cryptomorin.xseries.XEnchantment;
import com.cryptomorin.xseries.XItemFlag;
import com.cryptomorin.xseries.XMaterial;
import com.cryptomorin.xseries.XSound;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class BlueprintService {
    private final LostKnowledgePlugin plugin;
    private final RacePluginIntegration raceIntegration;
    private final NamespacedKey itemTypeKey;
    private final NamespacedKey itemIdKey;
    private final Map<String, BlueprintDefinition> blueprints = new HashMap<>();
    private final Map<UUID, Set<String>> unlocked = new HashMap<>();
    private final Map<String, Set<String>> raceUnlocked = new HashMap<>();
    private FileConfiguration definitionConfig;
    private FileConfiguration progressConfig;
    private File progressFile;

    public BlueprintService(LostKnowledgePlugin plugin) {
        this.plugin = plugin;
        raceIntegration = new RacePluginIntegration(plugin);
        itemTypeKey = new NamespacedKey(plugin, "item_type");
        itemIdKey = new NamespacedKey(plugin, "item_id");
    }

    public void reload() {
        definitionConfig = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "blueprints.yml"));
        blueprints.clear();
        ConfigurationSection section = definitionConfig.getConfigurationSection("blueprints");
        if (section != null) {
            for (String id : section.getKeys(false)) {
                ConfigurationSection data = section.getConfigurationSection(id);
                if (data != null) {
                    String normalized = id.toLowerCase(Locale.ROOT);
                    blueprints.put(normalized, new BlueprintDefinition(normalized, data.getString("name", id),
                            data.getString("color", "&d&l"), data.getString("rarity", "COMMON"),
                            data.getString("category", "RESEARCH"), data.getString("description", ""),
                            data.getString("discovery-hint", "Ieškok struktūrų skryniose."),
                            data.getString("item-material", "FLOWER_BANNER_PATTERN"), data.getString("recipe-result", "")));
                }
            }
        }
        loadProgress();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            updateBlueprintItems(player.getInventory());
            updateBlueprintItems(player.getEnderChest());
        }
    }

    public BlueprintDefinition getBlueprint(String id) {
        return id == null ? null : blueprints.get(id.toLowerCase(Locale.ROOT));
    }

    public Collection<BlueprintDefinition> getBlueprints() {
        return Collections.unmodifiableCollection(blueprints.values());
    }

    public List<String> getBlueprintIds() {
        List<String> ids = new ArrayList<>(blueprints.keySet());
        Collections.sort(ids);
        return ids;
    }

    public String getRaceId(Player player) {
        return raceIntegration.getRaceId(player);
    }

    public Set<String> getUnlocked(Player player) {
        String raceId = getRaceId(player);
        Set<String> ids = raceId == null ? unlocked.getOrDefault(player.getUniqueId(), Collections.emptySet())
                : raceUnlocked.getOrDefault(raceId, Collections.emptySet());
        return Collections.unmodifiableSet(new HashSet<>(ids));
    }

    public boolean hasUnlocked(Player player, String id) {
        return getUnlocked(player).contains(id.toLowerCase(Locale.ROOT));
    }

    public boolean unlock(Player player, String id) {
        if (getBlueprint(id) == null) {
            return false;
        }
        String raceId = getRaceId(player);
        if (raceId == null) {
            Set<String> ids = unlocked.computeIfAbsent(player.getUniqueId(), ignored -> new HashSet<>());
            if (!ids.add(id.toLowerCase(Locale.ROOT))) {
                return false;
            }
        } else if (!raceUnlocked.computeIfAbsent(raceId, ignored -> new HashSet<>()).add(id.toLowerCase(Locale.ROOT))) {
            return false;
        }
        saveProgress();
        return true;
    }

    public boolean hasUnlockedRecipe(Player player, String materialName) {
        boolean configured = false;
        for (BlueprintDefinition blueprint : blueprints.values()) {
            if (blueprint.recipeResult.equalsIgnoreCase(materialName)) {
                configured = true;
                if (hasUnlocked(player, blueprint.id)) {
                    return true;
                }
            }
        }
        return !configured;
    }

    public ItemStack createBlueprintItem(String id) {
        BlueprintDefinition blueprint = getBlueprint(id);
        if (blueprint == null) {
            return null;
        }
        return taggedItem("FLOWER_BANNER_PATTERN", blueprint.name,
                styledLore(displayCategory(blueprint.category),
                        "&7" + blueprint.description,
                        "&7Senovinis prarastų žinių rankraštis.", "",
                        "&dInformacija", "&7Retumas: &f" + blueprint.rarity,
                        "&7Panaudojimo vieta: &fSavo rasės teritorija", "",
                        "&dAtlygis", "&7Gamybos receptas: &f" + blueprint.name,
                        "&7Atrakinama: &fVisai tavo rasei", "",
                        "&d➤ &fDešiniuoju pelės mygtuku atrakink"), "blueprint", blueprint.id,
                "FLOWER_BANNER_PATTERN");
    }

    public ItemStack createRewardItem(String type, String id) {
        if (type == null || id == null) {
            return null;
        }
        return switch (type.toLowerCase(Locale.ROOT)) {
            case "blueprint" -> createBlueprintItem(id);
            case "cache" -> createCacheItem(id);
            case "fragment" -> createFragmentItem(id);
            default -> null;
        };
    }

    public ItemStack createCacheItem(String tier) {
        ConfigurationSection cache = definitionConfig.getConfigurationSection("caches." + tier.toLowerCase(Locale.ROOT));
        return cache == null ? null : taggedItem(cache.getString("material", "CHEST"),
                cache.getString("name", tier + " brėžinių skrynia"),
                styledLore("ŽINIŲ SKRYNIA", "&7Skrynioje saugomos prarastos žinios.",
                        "&7Atverk ir papildyk savo rasės kolekciją.", "",
                        "&dAtlygis", "&7Brėžinys: &fAtsitiktinis neatrastas receptas",
                        "&7Jei viską jau turi: &fTyrimų fragmentas", "",
                        "&d➤ &fDešiniuoju pelės mygtuku atverk"), "cache", tier);
    }

    public ItemStack createFragmentItem(String group) {
        ConfigurationSection fragment = definitionConfig.getConfigurationSection("fragments." + group.toLowerCase(Locale.ROOT));
        return fragment == null ? null : taggedItem(fragment.getString("material", "PAPER"),
                fragment.getString("name", "Tyrimų fragmentas"),
                styledLore("TYRIMŲ FRAGMENTAS", "&7Išlikusi prarasto rankraščio dalis.",
                        "&7Sujunk fragmentus prie tyrimų stalo.", "",
                        "&dTyrimas", "&7Reikia fragmentų: &f" + Math.max(1, fragment.getInt("required", 3)),
                        "&7Vieta: &fTyrimų stalas", "",
                        "&dAtlygis", "&7Naujas brėžinys: &fTavo pasirinktas", "",
                        "&d➤ &fTyrimus atverk per /blueprint research"), "fragment", group);
    }

    public ItemStack createCollectionItem(BlueprintDefinition blueprint, boolean learned) {
        ItemStack item = taggedItem("FLOWER_BANNER_PATTERN", learned ? blueprint.name : "Nežinomas receptas",
                learned ? styledLore(displayCategory(blueprint.category), "&7" + blueprint.description, "",
                        "&dPažanga", "&7Būsena: &fAtrakinta", "&7Retumas: &f" + blueprint.rarity,
                        "&7Prieiga: &fVisai tavo rasei", "",
                        "&dAtlygis", "&7Gamybos receptas: &f" + blueprint.name, "",
                        "&d➤ &fGamink naudodamas įprastą receptą")
                        : styledLore(displayCategory(blueprint.category), "&7Šio recepto žinios dar neatrastos.",
                        "&7Surask rankraštį ir papildyk kolekciją.", "",
                        "&dPažanga", "&7Būsena: &fNeatrasta", "&7Retumas: &f" + blueprint.rarity, "",
                        "&d➤ &fSpustelėk ir sužinok, kur ieškoti"), "collection", blueprint.id,
                "FLOWER_BANNER_PATTERN");
        if (learned && item != null) {
            ItemMeta meta = item.getItemMeta();
            XEnchantment.matchXEnchantment("UNBREAKING").ifPresent(enchantment ->
                    meta.addEnchant(enchantment.getEnchant(), 1, true));
            XItemFlag.of("HIDE_ENCHANTS").ifPresent(flag -> flag.set(meta));
            item.setItemMeta(meta);
        }
        return item;
    }

    public ItemStack createResearchSelectionItem(BlueprintDefinition blueprint) {
        return taggedItem("FLOWER_BANNER_PATTERN", blueprint.name,
                styledLore(displayCategory(blueprint.category), "&7" + blueprint.description, "",
                        "&dInformacija", "&7Retumas: &f" + blueprint.rarity,
                        "&7Kaina: &fTyrimų grupėje nurodyti fragmentai", "",
                        "&dAtlygis", "&7Rankraštis: &f" + blueprint.name,
                        "&7Panaudok jį savo rasės teritorijoje.", "",
                        "&d➤ &fSpustelėk ir iškeisk fragmentus"),
                "research-blueprint", blueprint.id, "FLOWER_BANNER_PATTERN");
    }

    public boolean updateBlueprintItem(ItemStack item) {
        String type = value(item, itemTypeKey);
        String id = value(item, itemIdKey);
        ItemStack styled = createRewardItem(type, id);
        if (styled == null) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        ItemMeta styledMeta = styled.getItemMeta();
        boolean changeMaterial = "blueprint".equals(type) && item.getType() != styled.getType();
        if (!changeMaterial && Objects.equals(meta.getDisplayName(), styledMeta.getDisplayName())
                && Objects.equals(meta.getLore(), styledMeta.getLore())) {
            return false;
        }
        if (changeMaterial) {
            item.setType(styled.getType());
        }
        meta.setDisplayName(styledMeta.getDisplayName());
        meta.setLore(styledMeta.getLore());
        item.setItemMeta(meta);
        return true;
    }

    public void updateBlueprintItems(Inventory inventory) {
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (updateBlueprintItem(item)) {
                inventory.setItem(slot, item);
            }
        }
    }

    public ItemStack createMenuItem(String material, String title, List<String> lore) {
        return taggedItem(material, title, styledLore("BRĖŽINIŲ SISTEMA", lore.toArray(new String[0])), "menu", "menu");
    }

    public String displayCategory(String category) {
        if (category == null) {
            return "Kiti receptai";
        }
        return switch (category.toUpperCase(Locale.ROOT)) {
            case "TOOLS", "ĮRANKIAI" -> "Įrankiai";
            case "ARMOR_WEAPONS", "ARMOR", "ARMOUR", "WEAPONS", "GINKLAI", "ŠARVAI" -> "Šarvai ir ginklai";
            case "UTILITY", "UTILITIES", "NAUDINGIEJI DAIKTAI" -> "Naudingieji daiktai";
            case "ADVANCED", "PAŽANGŪS", "RESEARCH" -> "Pažangūs receptai";
            default -> category;
        };
    }

    public void sendBlueprintHint(Player player, String id) {
        BlueprintDefinition blueprint = getBlueprint(id);
        if (blueprint != null) {
            player.sendMessage(plugin.message("blueprint-hint", "name", blueprint.name, "hint", blueprint.discoveryHint));
        }
    }

    public String getFragmentName(String group) {
        return definitionConfig.getString("fragments." + group + ".name", group);
    }

    public ItemStack createFragmentResearchItem(String group, Player player) {
        ConfigurationSection fragment = definitionConfig.getConfigurationSection("fragments." + group);
        String material = fragment == null ? "PAPER" : fragment.getString("material", "PAPER");
        int required = fragment == null ? 1 : Math.max(1, fragment.getInt("required", 3));
        int count = countFragments(player, group);
        return taggedItem(material, "Tyrimas: " + getFragmentName(group),
                styledLore("FRAGMENTŲ TYRIMAI", "&7Sujunk surinktus žinių fragmentus.",
                        "&7Pasirink norimą atrasti brėžinį.", "",
                        "&dPažanga", "&7Fragmentai: &f" + count + "&8 / &f" + required,
                        "&7Būsena: &f" + (count >= required ? "Fragmentų pakanka" : "Trūksta fragmentų"), "",
                        "&dAtlygis", "&7Naujas brėžinys: &fTavo pasirinktas", "",
                        "&d➤ &fSpustelėk ir peržiūrėk brėžinius"), "research", group);
    }

    public boolean handleItemUse(Player player, ItemStack item) {
        String type = value(item, itemTypeKey);
        String id = value(item, itemIdKey);
        if (type == null || id == null) {
            return false;
        }
        if (type.equals("blueprint")) {
            BlueprintDefinition blueprint = getBlueprint(id);
            if (blueprint == null) {
                return false;
            }
            if (!raceIntegration.isInRaceTerritory(player, player.getLocation())) {
                player.sendMessage(plugin.message("blueprint-outside-race-territory"));
                return true;
            }
            consumeMainHand(player);
            if (unlock(player, id)) {
                player.sendMessage(plugin.message("blueprint-unlocked", "name", blueprint.name));
                XSound.matchXSound("ENTITY_PLAYER_LEVELUP").ifPresent(sound -> sound.play(player));
            } else {
                String group = definitionConfig.getString("blueprints." + id + ".duplicate-fragment",
                        id.startsWith("diamond_") ? "ancient" : "trade_token");
                plugin.giveItem(player, createFragmentItem(group));
                player.sendMessage(plugin.message("duplicate-blueprint", "name", blueprint.name,
                        "fragment", getFragmentName(group)));
            }
            return true;
        }
        if (type.equals("cache")) {
            ConfigurationSection cache = definitionConfig.getConfigurationSection("caches." + id);
            if (cache == null) {
                return false;
            }
            consumeMainHand(player);
            List<String> eligible = cache.getStringList("blueprints").stream()
                    .filter(blueprint -> getBlueprint(blueprint) != null && !hasUnlocked(player, blueprint)
                            && !hasBlueprintItem(player, blueprint)).distinct().toList();
            if (eligible.isEmpty()) {
                String fragment = cache.getString("fallback-fragment", "trade_token");
                plugin.giveItem(player, createFragmentItem(fragment));
                player.sendMessage(plugin.message("cache-empty", "fragment", getFragmentName(fragment)));
            } else {
                String blueprint = eligible.get(ThreadLocalRandom.current().nextInt(eligible.size()));
                plugin.giveItem(player, createBlueprintItem(blueprint));
                player.sendMessage(plugin.message("cache-opened", "name", getBlueprint(blueprint).name));
            }
            return true;
        }
        return false;
    }

    public List<String> getResearchableFragmentGroups() {
        ConfigurationSection fragments = definitionConfig.getConfigurationSection("fragments");
        if (fragments == null) {
            return List.of();
        }
        List<String> groups = new ArrayList<>();
        for (String group : fragments.getKeys(false)) {
            ConfigurationSection fragment = fragments.getConfigurationSection(group);
            if (fragment != null && !fragment.getStringList("blueprints").isEmpty()) {
                groups.add(group);
            }
        }
        Collections.sort(groups);
        return groups;
    }

    public List<String> getResearchableBlueprintIds(Player player, String group) {
        ConfigurationSection fragment = definitionConfig.getConfigurationSection("fragments." + group);
        if (fragment == null) {
            return List.of();
        }
        List<String> ids = new ArrayList<>();
        for (String id : fragment.getStringList("blueprints")) {
            String normalized = id.toLowerCase(Locale.ROOT);
            if (getBlueprint(normalized) != null && !hasUnlocked(player, normalized)
                    && !hasBlueprintItem(player, normalized) && !ids.contains(normalized)) {
                ids.add(normalized);
            }
        }
        return ids;
    }

    public boolean researchFragments(Player player, String group) {
        List<String> eligible = getResearchableBlueprintIds(player, group);
        if (eligible.isEmpty()) {
            player.sendMessage(plugin.message("research-no-results"));
            return false;
        }
        return researchFragments(player, group, eligible.get(ThreadLocalRandom.current().nextInt(eligible.size())));
    }

    public boolean researchFragments(Player player, String group, String blueprintId) {
        ConfigurationSection fragment = definitionConfig.getConfigurationSection("fragments." + group);
        if (fragment == null || !getResearchableBlueprintIds(player, group).contains(blueprintId)) {
            player.sendMessage(plugin.message("research-no-results"));
            return false;
        }
        int required = Math.max(1, fragment.getInt("required", 3));
        int count = countFragments(player, group);
        if (count < required) {
            player.sendMessage(plugin.message("research-not-enough", "required", String.valueOf(required),
                    "fragment", getFragmentName(group), "count", String.valueOf(count)));
            return false;
        }
        removeFragments(player, group, required);
        plugin.giveItem(player, createBlueprintItem(blueprintId));
        player.sendMessage(plugin.message("research-success", "name", getBlueprint(blueprintId).name));
        return true;
    }

    private boolean hasBlueprintItem(Player player, String id) {
        for (ItemStack item : player.getInventory().getContents()) {
            if ("blueprint".equals(value(item, itemTypeKey)) && id.equals(value(item, itemIdKey))) {
                return true;
            }
        }
        return false;
    }

    private int countFragments(Player player, String group) {
        int count = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if ("fragment".equals(value(item, itemTypeKey)) && group.equals(value(item, itemIdKey))) {
                count += item.getAmount();
            }
        }
        return count;
    }

    private void removeFragments(Player player, String group, int amount) {
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int slot = 0; slot < contents.length && amount > 0; slot++) {
            ItemStack item = contents[slot];
            if (!"fragment".equals(value(item, itemTypeKey)) || !group.equals(value(item, itemIdKey))) {
                continue;
            }
            int removed = Math.min(amount, item.getAmount());
            amount -= removed;
            if (removed == item.getAmount()) {
                contents[slot] = null;
            } else {
                item.setAmount(item.getAmount() - removed);
            }
        }
        player.getInventory().setStorageContents(contents);
    }

    private void consumeMainHand(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getAmount() <= 1) {
            player.getInventory().setItemInMainHand(null);
        } else {
            hand.setAmount(hand.getAmount() - 1);
        }
    }

    private ItemStack taggedItem(String material, String name, List<String> lore, String type, String id) {
        return taggedItem(material, name, lore, type, id, "PAPER");
    }

    private ItemStack taggedItem(String material, String name, List<String> lore, String type, String id, String fallback) {
        ItemStack item = XMaterial.matchXMaterial(material).map(XMaterial::parseItem)
                .orElseGet(() -> XMaterial.matchXMaterial(fallback).map(XMaterial::parseItem).orElse(null));
        if (item == null) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return null;
        }
        meta.setDisplayName(color("&d&l" + ChatColor.stripColor(color(name)).toUpperCase(Locale.forLanguageTag("lt"))));
        meta.setLore(lore);
        meta.getPersistentDataContainer().set(itemTypeKey, PersistentDataType.STRING, type);
        meta.getPersistentDataContainer().set(itemIdKey, PersistentDataType.STRING, id);
        item.setItemMeta(meta);
        return item;
    }

    private String value(ItemStack item, NamespacedKey key) {
        return item == null || !item.hasItemMeta() ? null
                : item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    private List<String> styledLore(String category, String... lines) {
        List<String> lore = new ArrayList<>();
        lore.add(color("&8&m____________________________"));
        lore.add(color("&8" + category.toUpperCase(Locale.forLanguageTag("lt"))));
        lore.add("");
        for (String line : lines) {
            lore.add(color(line));
        }
        lore.add(color("&8&m____________________________"));
        return lore;
    }

    private String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    private void loadProgress() {
        progressFile = new File(plugin.getDataFolder(), "players.yml");
        progressConfig = YamlConfiguration.loadConfiguration(progressFile);
        unlocked.clear();
        raceUnlocked.clear();
        ConfigurationSection players = progressConfig.getConfigurationSection("players");
        if (players != null) {
            for (String id : players.getKeys(false)) {
                try {
                    unlocked.put(UUID.fromString(id), new HashSet<>(players.getStringList(id + ".unlocked")));
                } catch (IllegalArgumentException exception) {
                    plugin.getLogger().warning("Invalid player UUID in players.yml: " + id);
                }
            }
        }
        ConfigurationSection races = progressConfig.getConfigurationSection("races");
        if (races != null) {
            for (String id : races.getKeys(false)) {
                raceUnlocked.put(id.toLowerCase(Locale.ROOT), new HashSet<>(races.getStringList(id + ".unlocked")));
            }
        }
    }

    public void saveProgress() {
        for (Map.Entry<UUID, Set<String>> entry : unlocked.entrySet()) {
            progressConfig.set("players." + entry.getKey() + ".unlocked", new ArrayList<>(entry.getValue()));
        }
        for (Map.Entry<String, Set<String>> entry : raceUnlocked.entrySet()) {
            progressConfig.set("races." + entry.getKey() + ".unlocked", new ArrayList<>(entry.getValue()));
        }
        try {
            progressConfig.save(progressFile);
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not save blueprint progress: " + exception.getMessage());
        }
    }
}