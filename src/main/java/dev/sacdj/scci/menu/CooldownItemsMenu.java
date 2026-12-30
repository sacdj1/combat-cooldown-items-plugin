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

/** Which items go on a vanilla cooldown the instant they're used WHILE the
 * player is tagged - a genuine cooldown between uses, not a lockout for
 * the rest of combat. 0/omitted ticks falls back to {@link
 * ScciConfig#combatDuration()} instead, for an admin who genuinely wants
 * a fight-length lock. A real, unlimited list, same idea as the sibling
 * item-disabling plugin's CustomItemsMenu. Each entry shown as its own
 * clickable icon (click removes it); a fixed "+ Add" button prompts chat
 * for "&lt;material&gt; [ticks]". */
public final class CooldownItemsMenu implements MenuScreen {

    private final ScciConfig config;
    private final ChatInputManager chatInput;
    private final List<ScciConfig.CooldownRule> rules;

    public CooldownItemsMenu(ScciConfig config, ChatInputManager chatInput) {
        this.config = config;
        this.chatInput = chatInput;
        this.rules = new ArrayList<>(config.cooldownItemRules());
    }

    @Override
    public Inventory build(Player player) {
        ScciMenuHolder holder = new ScciMenuHolder(this);
        Inventory inv = Bukkit.createInventory(holder, 54, "In-Combat Cooldowns");
        for (int i = 0; i < 54; i++) {
            inv.setItem(i, MenuItems.filler());
        }
        inv.setItem(0, MenuItems.nav(Material.ARROW, "<- Back"));
        inv.setItem(4, addButton());

        int slot = 9;
        for (ScciConfig.CooldownRule rule : rules) {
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
                    + "Type: <material> [ticks] - e.g. \"ENDER_PEARL\" or \"ENDER_PEARL 200\" (omit ticks to use the combat duration):");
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
                            player.sendMessage(ChatColor.RED + "Not a number for ticks - using the combat duration instead.");
                        }
                    }
                    config.addCooldownItem(material, ticks);
                    player.sendMessage(ChatColor.GREEN + "Added.");
                    if (config.isGeneralCooldownItem(material)) {
                        player.sendMessage(ChatColor.YELLOW + "Note: " + material.name()
                                + " is also configured as a general cooldown - both apply, whichever is longer wins.");
                    }
                }
                manager.open(player, new CooldownItemsMenu(config, chatInput));
            });
            return;
        }
        int index = slot - 9;
        if (index >= 0 && index < rules.size()) {
            config.removeCooldownItem(index);
            player.sendMessage(ChatColor.GREEN + "Removed.");
            manager.open(player, new CooldownItemsMenu(config, chatInput));
        }
    }

    private ItemStack addButton() {
        ItemStack item = new ItemStack(Material.EMERALD);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.GREEN + "+ Add rule");
        meta.setLore(List.of(
                ChatColor.DARK_GRAY + "Click, then type in chat:",
                ChatColor.DARK_GRAY + "<material> [ticks]"));
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack ruleItem(ScciConfig.CooldownRule rule) {
        Material icon = rule.material().isItem() ? rule.material() : Material.CLOCK;
        ItemStack item = new ItemStack(icon);
        ItemMeta meta = item.getItemMeta();
        String ticksPart = rule.cooldownTicks() > 0
                ? rule.cooldownTicks() + " ticks"
                : "combat duration";
        meta.setDisplayName(ChatColor.AQUA + rule.material().name() + ChatColor.LIGHT_PURPLE + " (" + ticksPart + ")");
        meta.setLore(List.of(ChatColor.DARK_GRAY + "Click to remove."));
        item.setItemMeta(meta);
        return item;
    }
}
