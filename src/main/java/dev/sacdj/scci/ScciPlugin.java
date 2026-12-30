package dev.sacdj.scci;

import dev.sacdj.scci.combat.CombatListener;
import dev.sacdj.scci.combat.CombatManager;
import dev.sacdj.scci.combat.OneShotTracker;
import dev.sacdj.scci.combat.SpawnKillProtectionTracker;
import dev.sacdj.scci.command.ScciCommand;
import dev.sacdj.scci.config.ScciConfig;
import dev.sacdj.scci.cooldown.CooldownManager;
import dev.sacdj.scci.cooldown.GeneralCooldownManager;
import dev.sacdj.scci.dummy.DummyListener;
import dev.sacdj.scci.dummy.DummyManager;
import dev.sacdj.scci.menu.MenuManager;
import dev.sacdj.scci.proximity.ProximityManager;
import dev.sacdj.scci.team.TeamManager;
import dev.sacdj.scci.util.ChatInputManager;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

public final class ScciPlugin extends JavaPlugin {

    private ScciConfig config;
    private CooldownManager cooldownManager;
    private CombatManager combatManager;
    private ProximityManager proximityManager;
    private TeamManager teamManager;
    private MenuManager menuManager;

    @Override
    public void onEnable() {
        config = new ScciConfig(this);
        cooldownManager = new CooldownManager(config);
        OneShotTracker oneShotTracker = new OneShotTracker(config);
        SpawnKillProtectionTracker spawnKillProtection = new SpawnKillProtectionTracker(config);
        combatManager = new CombatManager(this, config, oneShotTracker);
        // CooldownManager needs to ask "is this player tagged" on every
        // item use, but CombatManager doesn't exist yet when CooldownManager
        // is constructed - wired the other direction here, right after both
        // exist, instead of a circular constructor.
        cooldownManager.setCombatManager(combatManager);
        teamManager = new TeamManager(this, config);
        proximityManager = new ProximityManager(this, config, combatManager, teamManager);
        DummyManager dummyManager = new DummyManager();
        // registered as a plain internal service (not a cross-plugin
        // Family* API) purely so DummyListMenu/DummyDetailMenu - which
        // live several "back button" hops away from here - can look it up
        // without threading a new constructor parameter through every
        // leaf menu screen.
        getServer().getServicesManager().register(DummyManager.class, dummyManager, this, ServicePriority.Normal);
        menuManager = new MenuManager(this);
        ChatInputManager chatInput = new ChatInputManager(this);

        getServer().getPluginManager().registerEvents(
                new CombatListener(config, combatManager, teamManager, oneShotTracker, spawnKillProtection), this);
        getServer().getPluginManager().registerEvents(new DummyListener(dummyManager, combatManager, config), this);
        getServer().getPluginManager().registerEvents(new GeneralCooldownManager(config), this);
        getServer().getPluginManager().registerEvents(cooldownManager, this);
        getCommand("scci").setExecutor(new ScciCommand(config, combatManager, teamManager, dummyManager, menuManager, chatInput));

        combatManager.start();
        proximityManager.start();
        teamManager.start();
        menuManager.start();
        getLogger().info("Combat Cooldown Items enabled.");
    }

    @Override
    public void onDisable() {
        getServer().getServicesManager().unregisterAll(this);
        if (combatManager != null) {
            combatManager.stop();
        }
        if (proximityManager != null) {
            proximityManager.stop();
        }
        if (teamManager != null) {
            teamManager.stop();
        }
        if (menuManager != null) {
            menuManager.stop();
        }
        getLogger().info("Combat Cooldown Items disabled.");
    }
}
