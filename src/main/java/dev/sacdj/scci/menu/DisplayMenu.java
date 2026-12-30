package dev.sacdj.scci.menu;

import dev.sacdj.scci.config.ScciConfig;
import dev.sacdj.scci.util.ChatInputManager;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

public final class DisplayMenu implements MenuScreen {

    private final ScciConfig config;
    private final ChatInputManager chatInput;

    public DisplayMenu(ScciConfig config, ChatInputManager chatInput) {
        this.config = config;
        this.chatInput = chatInput;
    }

    @Override
    public Inventory build(Player player) {
        ScciMenuHolder holder = new ScciMenuHolder(this);
        Inventory inv = Bukkit.createInventory(holder, 27, "Display");
        for (int i = 0; i < 27; i++) {
            inv.setItem(i, MenuItems.filler());
        }
        inv.setItem(0, MenuItems.nav(Material.ARROW, "<- Back"));
        inv.setItem(9, MenuItems.toggle("Actionbar countdown", config.showActionBar()));
        inv.setItem(10, MenuItems.toggle("Show disabled text", config.showDisabledText(),
                "Appends \"- items on cooldown\" to the actionbar countdown."));
        inv.setItem(11, MenuItems.toggle("Title on tag", config.showTitleOnTag()));
        inv.setItem(12, MenuItems.editable(Material.NAME_TAG, "Icon color",
                config.raw().getString("display.icon-color", "LIGHT_PURPLE"),
                "Fixed color for the ⟳ icon, independent of the countdown's own fade."));
        inv.setItem(13, MenuItems.toggle("Floating timer display", config.showTimerTextDisplay(),
                "Real in-world countdown that follows above a tagged player's head."));
        inv.setItem(14, MenuItems.toggle("Timer icon follows phase", config.timerDisplayIconFollowsPhase(),
                "Off: the icon keeps its own fixed color above, only the", "seconds fade/flash. On: the icon follows that color too."));
        inv.setItem(15, MenuItems.editable(Material.CLOCK, "Timer teleport duration (ticks)",
                String.valueOf(config.timerDisplayTeleportDurationTicks()),
                "Ticks the floating timer smoothly glides over on each", "reposition instead of snapping instantly. 0 disables."));
        inv.setItem(16, MenuItems.editable(Material.CLOCK, "Title fade-in (ms)",
                String.valueOf(config.titleFadeInMs())));
        inv.setItem(17, MenuItems.editable(Material.CLOCK, "Title stay (ms)",
                String.valueOf(config.titleStayMs())));
        inv.setItem(18, MenuItems.editable(Material.CLOCK, "Title fade-out (ms)",
                String.valueOf(config.titleFadeOutMs())));
        inv.setItem(19, MenuItems.toggle("Tag flash uses symbol", config.tagFlashUseSymbol(),
                "Off: the fresh-tag actionbar flash prefixes \"(Tagged!) \".",
                "On: uses the symbol below instead - much more compact",
                "in a combined actionbar with other SCDI-family products."));
        inv.setItem(20, MenuItems.editable(Material.NAME_TAG, "Tag flash symbol",
                config.tagFlashSymbol()));
        inv.setItem(21, MenuItems.toggle("Timer under nametag", config.showTimerAboveHead(),
                "A second countdown display via the below_name scoreboard",
                "slot - independent of the floating text display above.",
                "This slot is server-wide/shared - only enable in ONE",
                "SCDI-family product at a time."));
        inv.setItem(22, MenuItems.editable(Material.CLOCK, "Tag flash speed (ticks)",
                String.valueOf(config.tagFlashIntervalTicks()),
                "Ticks between each flash frame - lower is faster.", "1 = every tick, the fastest possible flash."));
        return inv;
    }

    @Override
    public void onClick(Player player, int slot, MenuManager manager) {
        switch (slot) {
            case 0 -> manager.open(player, new MainMenu(config, chatInput));
            case 9 -> toggleAndRefresh(player, manager, "display.actionbar", config.showActionBar());
            case 10 -> toggleAndRefresh(player, manager, "display.show-disabled-text", config.showDisabledText());
            case 11 -> toggleAndRefresh(player, manager, "display.title-on-tag", config.showTitleOnTag());
            case 12 -> {
                player.closeInventory();
                player.sendMessage(ChatColor.YELLOW + "Type a color name (e.g. AQUA, GOLD, RED, LIGHT_PURPLE):");
                chatInput.awaitInput(player, input -> {
                    try {
                        ChatColor.valueOf(input.trim().toUpperCase(java.util.Locale.ROOT));
                        config.set("display.icon-color", input.trim().toUpperCase(java.util.Locale.ROOT));
                        player.sendMessage(ChatColor.GREEN + "Updated.");
                    } catch (IllegalArgumentException e) {
                        player.sendMessage(ChatColor.RED + "Unknown color name - unchanged.");
                    }
                    manager.open(player, new DisplayMenu(config, chatInput));
                });
            }
            case 13 -> toggleAndRefresh(player, manager, "display.show-timer-text-display", config.showTimerTextDisplay());
            case 14 -> toggleAndRefresh(player, manager, "display.timer-icon-follows-phase", config.timerDisplayIconFollowsPhase());
            case 15 -> editLong(player, manager, "display.timer-teleport-duration-ticks", "timer teleport duration (ticks)");
            case 16 -> editLong(player, manager, "display.title-fade-in-ms", "title fade-in (ms)");
            case 17 -> editLong(player, manager, "display.title-stay-ms", "title stay (ms)");
            case 18 -> editLong(player, manager, "display.title-fade-out-ms", "title fade-out (ms)");
            case 19 -> toggleAndRefresh(player, manager, "display.tag-flash-use-symbol", config.tagFlashUseSymbol());
            case 20 -> {
                player.closeInventory();
                player.sendMessage(ChatColor.YELLOW + "Type the new tag flash symbol:");
                chatInput.awaitInput(player, input -> {
                    config.set("display.tag-flash-symbol", input.trim());
                    player.sendMessage(ChatColor.GREEN + "Updated.");
                    manager.open(player, new DisplayMenu(config, chatInput));
                });
            }
            case 21 -> toggleAndRefresh(player, manager, "display.show-timer-above-head", config.showTimerAboveHead());
            case 22 -> editLong(player, manager, "combat.tag-flash-interval-ticks", "tag flash speed (ticks)");
            default -> {
            }
        }
    }

    private void toggleAndRefresh(Player player, MenuManager manager, String path, boolean current) {
        config.set(path, !current);
        manager.open(player, new DisplayMenu(config, chatInput));
    }

    private void editLong(Player player, MenuManager manager, String path, String label) {
        player.closeInventory();
        player.sendMessage(ChatColor.YELLOW + "Type the new " + label + ":");
        chatInput.awaitInput(player, input -> {
            try {
                config.set(path, Long.parseLong(input.trim()));
                player.sendMessage(ChatColor.GREEN + "Updated.");
            } catch (NumberFormatException e) {
                player.sendMessage(ChatColor.RED + "Not a number - unchanged.");
            }
            manager.open(player, new DisplayMenu(config, chatInput));
        });
    }
}
