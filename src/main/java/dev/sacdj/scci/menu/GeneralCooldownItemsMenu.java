package dev.sacdj.scci.menu;

import dev.sacdj.scci.config.ScciConfig;
import dev.sacdj.scci.util.ChatInputManager;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** Which items go on a vanilla cooldown the instant they're used - thrown,
 * drunk/eaten, or right-click-activated - completely independent of
 * combat/tag state, same idea as a classic ability-cooldown plugin. Each
 * rule is a material plus a cooldown length in ticks (required here,
 * unlike the in-combat list - there's no combat duration to fall back to).
 * Each entry shown as its own clickable icon (click removes it); a fixed
 * "+ Add" button prompts chat for "&lt;material&gt; &lt;ticks&gt;". */
public final class GeneralCooldownItemsMenu implements MenuScreen {

    private final ScciConfig config;
    private final ChatInputManager chatInput;
    private final List<ScciConfig.GeneralCooldownRule> rules;

    public GeneralCooldownItemsMenu(ScciConfig config, ChatInputManager chatInput) {
        this.config = config;
        this.chatInput = chatInput;
        this.rules = new ArrayList<>(config.generalCooldownRules());
    }

    @Override
    public Inventory build(Player player) {
        ScciMenuHolder holder = new ScciMenuHolder(this);
        Inventory inv = Bukkit.createInventory(holder, 54, "General Cooldowns");
        for (int i = 0; i < 54; i++) {
            inv.setItem(i, MenuItems.filler());
        }
        inv.setItem(0, MenuItems.nav(Material.ARROW, "<- Back"));
        inv.setItem(4, addButton());

        int slot = 9;
        for (ScciConfig.GeneralCooldownRule rule : rules) {
            if (slot >= 54) {
                break;
            }
            inv.setItem(slot, ruleItem(rule));
            slot++;
        }
        return inv;
    }

    @Override
    public void onClick(Player player, int slot, MenuManager manager) {
        if (slot == 0) {
            manager.open(player, new MainMenu(config, chatInput));
            return;
        }
        if (slot == 4) {
            player.closeInventory();
            player.sendMessage(ChatColor.YELLOW
                    + "Type: <material> <ticks> - e.g. \"ENDER_PEARL 300\" (this cooldown fires on use, any time, not just in combat):");
            chatInput.awaitInput(player, input -> {
                String[] parts = input.trim().split("\\s+");
                Material material = parts.length > 0 ? Material.matchMaterial(parts[0]) : null;
                if (material == null) {
                    player.sendMessage(ChatColor.RED + "Unknown material: " + (parts.length > 0 ? parts[0] : ""));
                } else {
                    long ticks = 0;
                    if (parts.length > 1) {
                        try {
                            ticks = Long.parseLong(parts[1]);
                        } catch (NumberFormatException e) {
                            player.sendMessage(ChatColor.RED + "Not a number for ticks - using the default instead.");
                        }
                    }
                    config.addGeneralCooldownItem(material, ticks);
                    player.sendMessage(ChatColor.GREEN + "Added.");
                    if (config.isInCombatCooldownItem(material)) {
                        player.sendMessage(ChatColor.YELLOW + "Note: " + material.name()
                                + " is also configured as an in-combat cooldown - both apply, whichever is longer wins.");
                    }
                }
                manager.open(player, new GeneralCooldownItemsMenu(config, chatInput));
            });
            return;
        }
        int index = slot - 9;
        if (index >= 0 && index < rules.size()) {
            config.removeGeneralCooldownItem(index);
            player.sendMessage(ChatColor.GREEN + "Removed.");
            manager.open(player, new GeneralCooldownItemsMenu(config, chatInput));
        }
    }

    private ItemStack addButton() {
        ItemStack item = new ItemStack(Material.EMERALD);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.GREEN + "+ Add rule");
        meta.setLore(List.of(
                ChatColor.DARK_GRAY + "Click, then type in chat:",
                ChatColor.DARK_GRAY + "<material> <ticks>"));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack ruleItem(ScciConfig.GeneralCooldownRule rule) {
        Material icon = rule.material().isItem() ? rule.material() : Material.CLOCK;
        ItemStack item = new ItemStack(icon);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.AQUA + rule.material().name() + ChatColor.LIGHT_PURPLE + " (" + rule.cooldownTicks() + " ticks)");
        meta.setLore(List.of(ChatColor.DARK_GRAY + "Click to remove."));
        item.setItemMeta(meta);
        return item;
    }
}
