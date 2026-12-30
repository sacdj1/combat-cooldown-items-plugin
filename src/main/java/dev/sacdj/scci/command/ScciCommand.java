package dev.sacdj.scci.command;

import dev.sacdj.scci.combat.CombatManager;
import dev.sacdj.scci.config.ScciConfig;
import dev.sacdj.scci.dummy.DummyManager;
import dev.sacdj.scci.menu.MainMenu;
import dev.sacdj.scci.menu.MenuManager;
import dev.sacdj.scci.team.TeamManager;
import dev.sacdj.scci.util.ChatInputManager;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** {@code export}/{@code import}/{@code settings} are deferred until their
 * underlying systems exist (see the sibling item-disabling plugin's
 * ScdiCommand for the pattern to extend this with once they land).
 * {@code dummy} needs SCDCC installed to actually do anything - see
 * {@link DummyManager}. */
public final class ScciCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS =
            List.of("menu", "reload", "status", "cooldowns", "team", "dummy", "debug", "config");
    private static final List<String> DEBUG_SUBCOMMANDS = List.of("tag", "untag", "cooldown", "cooldownclear");
    private static final List<String> CONFIG_SUBCOMMANDS = List.of("get", "set", "list");
    private static final List<String> TEAM_SUBCOMMANDS = List.of("request", "confirm", "reset");
    private static final List<String> DUMMY_SUBCOMMANDS = List.of("spawn", "remove", "removeall", "invincible", "mortal");

    private final ScciConfig config;
    private final CombatManager combat;
    private final TeamManager teams;
    private final DummyManager dummies;
    private final MenuManager menuManager;
    private final ChatInputManager chatInput;

    public ScciCommand(ScciConfig config, CombatManager combat, TeamManager teams, DummyManager dummies,
                        MenuManager menuManager, ChatInputManager chatInput) {
        this.config = config;
        this.combat = combat;
        this.teams = teams;
        this.dummies = dummies;
        this.menuManager = menuManager;
        this.chatInput = chatInput;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player player && player.hasPermission("scci.admin")) {
                menuManager.open(player, new MainMenu(config, chatInput));
            } else {
                sender.sendMessage(ChatColor.GRAY + "/scci status | cooldowns | team <request|confirm|reset>"
                        + (sender.hasPermission("scci.admin")
                        ? " | menu | reload | config <get|set|list> | debug <tag|untag>"
                        : (config.allowPlayerSettingsView() ? " | config <get|list>" : "")));
            }
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "menu" -> {
                if (!requireAdmin(sender)) {
                    break;
                }
                if (sender instanceof Player player) {
                    menuManager.open(player, new MainMenu(config, chatInput));
                } else {
                    sender.sendMessage(ChatColor.RED + "Only players can open the menu.");
                }
            }
            case "reload" -> {
                if (!requireAdmin(sender)) {
                    break;
                }
                config.reload();
                sender.sendMessage(ChatColor.GREEN + "Combat Cooldown Items config reloaded.");
            }
            case "status" -> handleStatus(sender);
            case "cooldowns" -> handleCooldowns(sender);
            case "config" -> {
                String[] configArgs = Arrays.copyOfRange(args, 1, args.length);
                if (!canViewConfig(sender, configArgs)) {
                    break;
                }
                handleConfig(sender, configArgs);
            }
            case "team" -> handleTeam(sender, Arrays.copyOfRange(args, 1, args.length));
            case "dummy" -> handleDummy(sender, Arrays.copyOfRange(args, 1, args.length));
            case "debug" -> {
                if (!requireAdmin(sender)) {
                    break;
                }
                handleDebug(sender, Arrays.copyOfRange(args, 1, args.length));
            }
            default -> sender.sendMessage(ChatColor.RED + "Unknown subcommand.");
        }
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                 @NotNull String alias, String[] args) {
        if (args.length == 1) {
            return matches(SUBCOMMANDS, args[0]);
        }
        if (args[0].equalsIgnoreCase("config")) {
            if (args.length == 2) {
                return matches(CONFIG_SUBCOMMANDS, args[1]);
            }
            if (args.length == 3 && (args[1].equalsIgnoreCase("get") || args[1].equalsIgnoreCase("set"))) {
                return matches(configKeys(), args[2]);
            }
            if (args.length == 4 && args[1].equalsIgnoreCase("set") && config.raw().contains(args[2])) {
                Object existing = config.raw().get(args[2]);
                if (existing instanceof Boolean) {
                    return matches(List.of("true", "false"), args[3]);
                }
                return matches(List.of(String.valueOf(existing)), args[3]);
            }
        }
        if (args[0].equalsIgnoreCase("team") && args.length == 2) {
            return matches(TEAM_SUBCOMMANDS, args[1]);
        }
        if (args[0].equalsIgnoreCase("dummy") && args.length == 2) {
            return matches(DUMMY_SUBCOMMANDS, args[1]);
        }
        if (args[0].equalsIgnoreCase("debug")) {
            if (args.length == 2) {
                return matches(DEBUG_SUBCOMMANDS, args[1]);
            }
            if (args.length == 3) {
                List<String> names = new ArrayList<>();
                for (Player online : sender.getServer().getOnlinePlayers()) {
                    names.add(online.getName());
                }
                return matches(names, args[2]);
            }
        }
        return List.of();
    }

    private void handleStatus(CommandSender sender) {
        if (sender instanceof Player player) {
            boolean tagged = combat.isTagged(player);
            if (tagged) {
                long seconds = combat.secondsRemaining(player);
                sender.sendMessage(ChatColor.RED + "You are currently tagged - " + seconds + "s remaining.");
            } else {
                sender.sendMessage(ChatColor.GREEN + "You are not tagged.");
            }
        } else {
            sender.sendMessage(ChatColor.GRAY + "" + combat.taggedPlayers().size() + " player(s) currently tagged.");
        }
        sender.sendMessage(ChatColor.GOLD + "Modules: " + moduleSummary());
    }

    /** Compact ON/OFF readout of the systems that actually change how
     * combat behaves, so an admin (or a curious player) doesn't have to
     * dig through /scci config list to see the shape of the setup at a
     * glance. */
    private String moduleSummary() {
        return moduleFlag("PvE", config.pveMode())
                + moduleFlag("Proximity", config.proximityEnabled())
                + moduleFlag("One-Shot", config.oneShotAnnounce())
                + moduleFlag("Teams", config.teamsEnabled())
                + moduleFlag("Dummy Tag", config.dummyTagging())
                + ChatColor.GRAY + "Duration=" + config.combatDuration().toSeconds() + "s";
    }

    private String moduleFlag(String label, boolean on) {
        return (on ? ChatColor.GREEN : ChatColor.DARK_GRAY) + label + (on ? "✓" : "✗") + ChatColor.GRAY + " ";
    }

    /** Read-only view of every item currently configured to go on
     * cooldown, both sections - a quick chat-based alternative to opening
     * the GUI just to check what a server has configured. */
    private void handleCooldowns(CommandSender sender) {
        var inCombat = config.cooldownItemRules();
        sender.sendMessage(ChatColor.GOLD + "In-combat cooldown items:");
        if (inCombat.isEmpty()) {
            sender.sendMessage(ChatColor.GRAY + "None configured.");
        } else {
            for (var rule : inCombat) {
                String ticksPart = rule.cooldownTicks() > 0 ? rule.cooldownTicks() + " ticks" : "combat duration";
                sender.sendMessage(ChatColor.AQUA + "- " + rule.material().name() + ChatColor.GRAY + " (" + ticksPart + ")");
            }
        }
        var general = config.generalCooldownRules();
        sender.sendMessage(ChatColor.GOLD + "General cooldown items (fire on use, any time):");
        if (general.isEmpty()) {
            sender.sendMessage(ChatColor.GRAY + "None configured.");
        } else {
            for (var rule : general) {
                sender.sendMessage(ChatColor.AQUA + "- " + rule.material().name() + ChatColor.GRAY + " (" + rule.cooldownTicks() + " ticks)");
            }
        }
    }

    private void handleConfig(CommandSender sender, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(ChatColor.GRAY + "/scci config <get|set|list> [key] [value]");
            return;
        }
        switch (args[0].toLowerCase()) {
            case "list" -> {
                for (String key : config.raw().getKeys(true)) {
                    if (config.raw().isConfigurationSection(key)) {
                        continue;
                    }
                    sender.sendMessage(ChatColor.AQUA + key + ChatColor.GRAY + " = " + ChatColor.YELLOW + config.raw().get(key));
                }
            }
            case "get" -> {
                if (args.length < 2) {
                    sender.sendMessage(ChatColor.RED + "Usage: /scci config get <key>");
                    return;
                }
                if (!config.raw().contains(args[1])) {
                    sender.sendMessage(ChatColor.RED + "No such key: " + args[1]);
                    return;
                }
                sender.sendMessage(ChatColor.AQUA + args[1] + ChatColor.GRAY + " = " + ChatColor.YELLOW + config.raw().get(args[1]));
            }
            case "set" -> {
                if (args.length < 3) {
                    sender.sendMessage(ChatColor.RED + "Usage: /scci config set <key> <value>");
                    return;
                }
                if (!config.raw().contains(args[1])) {
                    sender.sendMessage(ChatColor.RED + "No such key: " + args[1] + " (use 'config list' to see valid keys).");
                    return;
                }
                Object parsed = parseValue(config.raw().get(args[1]), args[2]);
                config.set(args[1], parsed);
                sender.sendMessage(ChatColor.GREEN + args[1] + " set to " + parsed + ".");
            }
            default -> sender.sendMessage(ChatColor.RED + "Unknown config subcommand.");
        }
    }

    private void handleTeam(CommandSender sender, String[] args) {
        if (!config.teamsEnabled()) {
            sender.sendMessage(ChatColor.RED + "Teams are disabled on this server.");
            return;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "Only players can use teams.");
            return;
        }
        if (args.length == 0) {
            sender.sendMessage(ChatColor.GRAY + "/scci team <request|confirm|reset> [player]");
            return;
        }
        switch (args[0].toLowerCase()) {
            case "request" -> {
                if (args.length < 2) {
                    sender.sendMessage(ChatColor.RED + "Usage: /scci team request <player>");
                    return;
                }
                Player target = player.getServer().getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(ChatColor.RED + "Player not found or offline.");
                    return;
                }
                String error = teams.request(player, target);
                if (error != null) {
                    sender.sendMessage(ChatColor.RED + error);
                    return;
                }
                player.sendMessage(ChatColor.GREEN + "Team request sent to " + target.getName() + ".");
                TextComponent accept = new TextComponent(
                        new ComponentBuilder("[Accept]").color(ChatColor.GREEN).bold(true).create());
                accept.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/scci team confirm"));
                accept.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                        new Text(new ComponentBuilder("Click to accept").color(ChatColor.GRAY).create())));
                target.sendMessage(ChatColor.GREEN + player.getName() + " wants to team up. ");
                target.spigot().sendMessage(accept);
            }
            case "confirm" -> {
                String error = teams.confirm(player);
                if (error != null) {
                    sender.sendMessage(ChatColor.RED + error);
                } else {
                    sender.sendMessage(ChatColor.GREEN + "You're now teamed up.");
                }
            }
            case "reset" -> {
                teams.reset(player);
                sender.sendMessage(ChatColor.GREEN + "You've left your team.");
            }
            default -> sender.sendMessage(ChatColor.RED + "Unknown team subcommand.");
        }
    }

    private void handleDummy(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "Only players can manage dummies.");
            return;
        }
        if (!dummies.available()) {
            sender.sendMessage(ChatColor.RED + "Test dummies need SCDCC (Combat Disable/Cooldown Core) installed alongside SCCI.");
            return;
        }
        boolean isAdmin = player.hasPermission("scci.admin");
        if (!isAdmin && !config.dummyAllowPlayerSpawn()) {
            sender.sendMessage(ChatColor.RED + "Dummies are admin-only on this server.");
            return;
        }
        if (args.length == 0) {
            sender.sendMessage(ChatColor.GRAY + "/scci dummy <spawn|remove|removeall|invincible|mortal>");
            return;
        }
        switch (args[0].toLowerCase()) {
            case "spawn" -> {
                String error = dummies.spawn(player);
                if (error != null) {
                    sender.sendMessage(ChatColor.RED + error);
                } else {
                    sender.sendMessage(ChatColor.GREEN + "Dummy spawned.");
                }
            }
            case "remove" -> {
                Mannequin nearest = nearestDummy(player);
                if (nearest == null) {
                    sender.sendMessage(ChatColor.RED + "No dummy nearby.");
                    return;
                }
                dummies.remove(nearest);
                sender.sendMessage(ChatColor.GREEN + "Dummy removed.");
            }
            case "removeall" -> {
                if (!isAdmin) {
                    sender.sendMessage(ChatColor.RED + "Only admins can remove all dummies.");
                    return;
                }
                int count = dummies.removeAll();
                sender.sendMessage(ChatColor.GREEN + "Removed " + count + " dummies.");
            }
            case "invincible" -> {
                Mannequin nearest = nearestDummy(player);
                if (nearest == null) {
                    sender.sendMessage(ChatColor.RED + "No dummy nearby.");
                    return;
                }
                dummies.setInvincible(nearest, true);
                sender.sendMessage(ChatColor.GREEN + "Dummy made invincible.");
            }
            case "mortal" -> {
                Mannequin nearest = nearestDummy(player);
                if (nearest == null) {
                    sender.sendMessage(ChatColor.RED + "No dummy nearby.");
                    return;
                }
                dummies.setInvincible(nearest, false);
                sender.sendMessage(ChatColor.GREEN + "Dummy made mortal.");
            }
            default -> sender.sendMessage(ChatColor.RED + "Unknown dummy subcommand.");
        }
    }

    private Mannequin nearestDummy(Player player) {
        Mannequin nearest = null;
        double nearestDistSq = 16 * 16;
        for (org.bukkit.entity.Entity entity : player.getNearbyEntities(16, 16, 16)) {
            if (entity instanceof Mannequin mannequin && dummies.isDummy(mannequin)) {
                double distSq = mannequin.getLocation().distanceSquared(player.getLocation());
                if (distSq < nearestDistSq) {
                    nearestDistSq = distSq;
                    nearest = mannequin;
                }
            }
        }
        return nearest;
    }

    /** /scci debug tag|untag [player] - force a player into or out of
     * combat instantly, without needing a real hit to land.
     * /scci debug cooldown <material> <ticks> [player] / cooldownclear
     * <material> [player] - manually activate/clear a vanilla item
     * cooldown on demand, however an admin pleases, independent of any
     * configured in-combat/general cooldown rule. Note vanilla already
     * ships this exact ability server-wide via /cooldown set|clear - this
     * is just a convenience alias under SCCI's own command, matching the
     * tag/untag pattern above. */
    private void handleDebug(CommandSender sender, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(ChatColor.GRAY + "/scci debug <tag|untag> [player] | cooldown <material> <ticks> [player] | cooldownclear <material> [player]");
            return;
        }
        if (args[0].equalsIgnoreCase("cooldown") || args[0].equalsIgnoreCase("cooldownclear")) {
            handleDebugCooldown(sender, args);
            return;
        }
        Player target;
        if (args.length >= 2) {
            target = sender.getServer().getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage(ChatColor.RED + "Player not found or offline.");
                return;
            }
        } else if (sender instanceof Player player) {
            target = player;
        } else {
            sender.sendMessage(ChatColor.RED + "Usage from console: /scci debug <tag|untag> <player>");
            return;
        }
        switch (args[0].toLowerCase()) {
            case "tag" -> {
                combat.tag(target);
                sender.sendMessage(ChatColor.GREEN + "Tagged " + target.getName() + ".");
            }
            case "untag" -> {
                combat.release(target);
                sender.sendMessage(ChatColor.GREEN + "Released " + target.getName() + ".");
            }
            default -> sender.sendMessage(ChatColor.RED + "Unknown debug subcommand.");
        }
    }

    private void handleDebugCooldown(CommandSender sender, String[] args) {
        boolean clearing = args[0].equalsIgnoreCase("cooldownclear");
        if (args.length < 2) {
            sender.sendMessage(ChatColor.RED + "Usage: /scci debug " + args[0] + " <material>" + (clearing ? " [player]" : " <ticks> [player]"));
            return;
        }
        Material material = Material.matchMaterial(args[1]);
        if (material == null) {
            sender.sendMessage(ChatColor.RED + "Unknown material: " + args[1]);
            return;
        }
        int playerArgIndex = clearing ? 2 : 3;
        Player target;
        if (args.length > playerArgIndex) {
            target = sender.getServer().getPlayerExact(args[playerArgIndex]);
            if (target == null) {
                sender.sendMessage(ChatColor.RED + "Player not found or offline.");
                return;
            }
        } else if (sender instanceof Player player) {
            target = player;
        } else {
            sender.sendMessage(ChatColor.RED + "Usage from console: /scci debug " + args[0] + " <material>"
                    + (clearing ? "" : " <ticks>") + " <player>");
            return;
        }
        if (clearing) {
            target.setCooldown(material, 0);
            sender.sendMessage(ChatColor.GREEN + "Cleared " + material.name() + " cooldown for " + target.getName() + ".");
            return;
        }
        if (args.length < 3) {
            sender.sendMessage(ChatColor.RED + "Usage: /scci debug cooldown <material> <ticks> [player]");
            return;
        }
        int ticks;
        try {
            ticks = Integer.parseInt(args[2]);
        } catch (NumberFormatException e) {
            sender.sendMessage(ChatColor.RED + "Not a number: " + args[2]);
            return;
        }
        target.setCooldown(material, ticks);
        sender.sendMessage(ChatColor.GREEN + "Set " + material.name() + " cooldown to " + ticks + " ticks for " + target.getName() + ".");
    }

    private boolean requireAdmin(CommandSender sender) {
        if (sender.hasPermission("scci.admin")) {
            return true;
        }
        sender.sendMessage(ChatColor.RED + "You don't have permission to do that.");
        return false;
    }

    /** {@code config get}/{@code list} (read-only) are open to any player
     * when {@code commands.allow-player-settings-view} is on - every other
     * config subcommand (set, or anything with no args at all) always
     * stays admin-only regardless of that setting. */
    private boolean canViewConfig(CommandSender sender, String[] configArgs) {
        if (sender.hasPermission("scci.admin")) {
            return true;
        }
        boolean readOnly = configArgs.length > 0
                && (configArgs[0].equalsIgnoreCase("list") || configArgs[0].equalsIgnoreCase("get"));
        if (readOnly && config.allowPlayerSettingsView()) {
            return true;
        }
        sender.sendMessage(ChatColor.RED + "You don't have permission to do that.");
        return false;
    }

    private Object parseValue(Object existing, String input) {
        if (existing instanceof Boolean) {
            return Boolean.parseBoolean(input);
        }
        if (existing instanceof Integer) {
            try {
                return Integer.parseInt(input);
            } catch (NumberFormatException e) {
                return existing;
            }
        }
        if (existing instanceof Long) {
            try {
                return Long.parseLong(input);
            } catch (NumberFormatException e) {
                return existing;
            }
        }
        if (existing instanceof Double) {
            try {
                return Double.parseDouble(input);
            } catch (NumberFormatException e) {
                return existing;
            }
        }
        return input;
    }

    private List<String> configKeys() {
        List<String> keys = new ArrayList<>();
        for (String key : config.raw().getKeys(true)) {
            if (!config.raw().isConfigurationSection(key)) {
                keys.add(key);
            }
        }
        return keys;
    }

    private List<String> matches(List<String> options, String prefix) {
        List<String> result = new ArrayList<>();
        StringUtil.copyPartialMatches(prefix, options, result);
        return result;
    }
}
