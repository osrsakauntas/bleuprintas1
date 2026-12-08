package com.kodari.lostknowledge.gui;

import com.kodari.lostknowledge.BlueprintDefinition;
import com.kodari.lostknowledge.BlueprintService;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

public final class BlueprintMenu {
    private final BlueprintService service;

    public BlueprintMenu(BlueprintService service) {
        this.service = service;
    }

    public void open(Player player, boolean researchTable) {
        BlueprintMenuHolder holder = new BlueprintMenuHolder();
        holder.setResearchTable(researchTable);
        String title = researchTable ? "&5✦ &fTyrimų stalas" : "&5✦ &fRasės brėžiniai";
        Inventory inventory = Bukkit.createInventory(holder, 54, ChatColor.translateAlternateColorCodes('&', title));
        holder.setInventory(inventory);

        String raceId = service.getRaceId(player);
        Set<String> learnedBlueprints = service.getUnlocked(player);
        List<BlueprintDefinition> blueprints = new ArrayList<>(service.getBlueprints());
        blueprints.sort(Comparator.comparingInt((BlueprintDefinition blueprint) ->
                        blueprint.id.startsWith("iron_") ? 0 : blueprint.id.startsWith("diamond_") ? 1 : 2)
                .thenComparing(blueprint -> blueprint.id));
        int slot = 0;
        int learned = 0;
        for (BlueprintDefinition blueprint : blueprints) {
            boolean unlocked = learnedBlueprints.contains(blueprint.id);
            if (unlocked) {
                learned++;
            }
            if (slot < 45) {
                holder.addBlueprintButton(slot, blueprint.id);
                inventory.setItem(slot++, service.createCollectionItem(blueprint, unlocked));
            }
        }

        int progress = blueprints.isEmpty() ? 0 : learned * 100 / blueprints.size();
        inventory.setItem(49, service.createMenuItem("FLOWER_BANNER_PATTERN", raceId == null ? "Tavo pažanga" : "Rasės pažanga",
                List.of(raceId == null ? "&7Prisijunk prie rasės ir dalinkis žiniomis."
                                : "&7Bendri visų tavo rasės narių atradimai.", "",
                        "&dPažanga", "&7Rasė: &f" + (raceId == null ? "Nepriklausai rasei" : raceId),
                        "&7Atrasti brėžiniai: &f" + learned + "&8 / &f" + blueprints.size(),
                        "&7Kolekcija: &f" + progress + "%", "",
                        "&dAtlygis", "&7Atrakinti receptai: &fPrieinami gamybai", "",
                        "&d➤ &fPeržiūrėk kolekcijos brėžinius")));

        int researchSlot = 45;
        for (String group : service.getResearchableFragmentGroups()) {
            if (researchSlot == 49) {
                researchSlot++;
            }
            if (researchSlot > 53) {
                break;
            }
            holder.addResearchButton(researchSlot, group);
            inventory.setItem(researchSlot++, service.createFragmentResearchItem(group, player));
        }
        player.openInventory(inventory);
    }

    public void handleClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof BlueprintMenuHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (event.getRawSlot() < 0 || event.getRawSlot() >= event.getView().getTopInventory().getSize()) {
            return;
        }
        String researchBlueprintId = holder.getResearchBlueprintButton(event.getRawSlot());
        if (researchBlueprintId != null) {
            service.researchFragments(player, holder.getResearchSelectionGroup(), researchBlueprintId);
            openResearchSelection(player, holder.isResearchTable(), holder.getResearchSelectionGroup());
            return;
        }
        if (holder.getResearchSelectionGroup() != null && event.getRawSlot() == 49) {
            open(player, holder.isResearchTable());
            return;
        }
        String blueprintId = holder.getBlueprintButton(event.getRawSlot());
        if (blueprintId != null && !service.hasUnlocked(player, blueprintId)) {
            service.sendBlueprintHint(player, blueprintId);
            return;
        }
        String group = holder.getResearchGroup(event.getRawSlot());
        if (group != null) {
            openResearchSelection(player, holder.isResearchTable(), group);
        }
    }

    private void openResearchSelection(Player player, boolean researchTable, String group) {
        BlueprintMenuHolder holder = new BlueprintMenuHolder();
        holder.setResearchTable(researchTable);
        holder.setResearchSelectionGroup(group);
        Inventory inventory = Bukkit.createInventory(holder, 54,
                ChatColor.translateAlternateColorCodes('&', "&5✦ &fBrėžinių tyrimai"));
        holder.setInventory(inventory);

        int slot = 0;
        for (String id : service.getResearchableBlueprintIds(player, group)) {
            BlueprintDefinition blueprint = service.getBlueprint(id);
            if (blueprint != null && slot < 45) {
                holder.addResearchBlueprintButton(slot, id);
                inventory.setItem(slot++, service.createResearchSelectionItem(blueprint));
            }
        }
        if (slot == 0) {
            inventory.setItem(22, service.createMenuItem("GRAY_DYE", "Naujų brėžinių nebėra",
                    List.of("&7Šios grupės brėžinius jau atradai", "&7arba jų rankraščius turi inventoriuje.", "",
                            "&dInformacija", "&7Grupė: &f" + service.getFragmentName(group),
                            "&7Galimi tyrimai: &fNėra", "",
                            "&d➤ &fGrįžk ir peržiūrėk kitus tyrimus")));
        }
        inventory.setItem(49, service.createMenuItem("ARROW", "Grįžti",
                List.of("&7Grįžk į bendrą brėžinių kolekciją.", "",
                        "&d➤ &fSpustelėk ir grįžk")));
        inventory.setItem(50, service.createFragmentResearchItem(group, player));
        player.openInventory(inventory);
    }
}