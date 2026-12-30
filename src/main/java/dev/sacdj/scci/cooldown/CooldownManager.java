package dev.sacdj.scci.cooldown;

import dev.sacdj.scci.combat.CombatManager;
import dev.sacdj.scci.config.ScciConfig;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * The actual "in-combat cooldown" mechanic: a real vanilla item cooldown
 * (the same swipe-animation/"can't use yet" state a shield or ender pearl
 * naturally has) applied the instant a listed item is actually used -
 * thrown, drunk/eaten, right-click-activated, or swung to land a melee
 * hit - while the user is tagged. This is a genuine cooldown BETWEEN
 * uses, not a lockout: getting tagged does nothing to the item by itself;
 * only actually using it while tagged starts the countdown, and once it
 * expires the item is usable again immediately, same fight or not,
 * exactly like {@link GeneralCooldownManager}'s always-on cooldowns
 * except gated on combat state. The item stays exactly itself the whole
 * time - not disguised, not removed, not frozen like an effect.
 *
 * <p>Same four use-detecting events as {@link GeneralCooldownManager} -
 * see its own doc for why each one is needed. The only difference from
 * that class is the {@link CombatManager#isTagged} gate here.
 */
public final class CooldownManager implements Listener {

    private final ScciConfig config;
    private CombatManager combat;

    public CooldownManager(ScciConfig config) {
        this.config = config;
    }

    /** {@link CombatManager} isn't constructed yet when this class is -
     * wired in right after both exist, from ScciPlugin's own onEnable. */
    public void setCombatManager(CombatManager combat) {
        this.combat = combat;
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            // avoid double-firing the same physical click via the off-hand
            // event Bukkit sends alongside the main-hand one.
            return;
        }
        apply(event.getPlayer(), event.getItem());
    }

    @EventHandler(ignoreCancelled = true)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        Projectile projectile = event.getEntity();
        if (!(projectile.getShooter() instanceof Player player)) {
            return;
        }
        apply(player, Material.matchMaterial(projectile.getType().name()));
    }

    @EventHandler(ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        apply(event.getPlayer(), event.getItem());
    }

    /** Melee weapons (a mace, an axe, ...) are "used" by landing a hit
     * with them, not by right-clicking or throwing - MONITOR + ignoreCancelled
     * so this only reacts to damage that actually landed. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        Entity rawDamager = event.getDamager();
        if (!(rawDamager instanceof Player player)) {
            return;
        }
        // self-inflicted damage isn't a landed melee hit - without this,
        // e.g. an ender pearl's own landing/teleport damage (a real
        // self-hit, damager == victim) would be misread as "just used
        // whatever's in my main hand right now", re-triggering that
        // item's cooldown (another pearl in the same stack, most often)
        // the instant the FIRST pearl lands, well after it was actually
        // thrown. Same class of bug as the wind-charge self-splash guard
        // in CombatListener.
        if (event.getEntity().equals(player)) {
            return;
        }
        apply(player, player.getInventory().getItemInMainHand());
    }

    private void apply(Player player, ItemStack item) {
        if (item == null) {
            return;
        }
        apply(player, item.getType());
    }

    private void apply(Player player, Material material) {
        if (material == null || combat == null || !combat.isTagged(player)) {
            return;
        }
        for (ScciConfig.CooldownRule rule : config.cooldownItemRules()) {
            if (rule.material() != material) {
                continue;
            }
            long ticks = rule.cooldownTicks() > 0
                    ? rule.cooldownTicks()
                    : Math.max(1, config.combatDuration().toMillis() / 50);
            // don't shorten an already-longer cooldown (e.g. a general
            // cooldown on the same material that's currently longer) -
            // only extend/set, same guard GeneralCooldownManager uses.
            if (player.getCooldown(material) < ticks) {
                player.setCooldown(material, (int) Math.min(Integer.MAX_VALUE, ticks));
            }
            return;
        }
    }
}
