package dev.sacdj.scci.cooldown;

import dev.sacdj.scci.config.ScciConfig;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * The OTHER cooldown mechanic (see {@link CooldownManager} for the
 * in-combat one) - fires the instant a listed item is actually used
 * (thrown, drunk/eaten, right-click-activated, or swung to land a hit),
 * completely independent of combat/tag state, same as a classic
 * ability-cooldown plugin. An ender pearl configured here goes on
 * cooldown every time it's thrown, a mace every time it lands a hit,
 * whether or not the user is anywhere near a fight.
 *
 * <p>Vanilla's own {@link Player#setCooldown} already blocks the item
 * from being used again while active (not just a UI overlay) - this class
 * only has to decide WHEN to start that cooldown, not enforce it.
 *
 * <p>Four events cover the vast majority of "using" an item: {@link
 * PlayerInteractEvent} (right-click-activated items - ender pearls, goat
 * horns, most tools), {@link ProjectileLaunchEvent} (thrown items -
 * snowballs, eggs, tridents - shooter is the player), {@link
 * PlayerItemConsumeEvent} (food, potions, milk), and {@link
 * EntityDamageByEntityEvent} (melee weapons - a mace's "use" is landing a
 * hit with it, not right-clicking or throwing it). A single real action
 * can fire more than one of these (an ender pearl throw fires both
 * interact and projectile-launch) - harmless here, since re-applying the
 * same cooldown to a material already on cooldown for at least that long
 * is a no-op via the same never-shorten guard {@link CooldownManager}
 * uses.
 */
public final class GeneralCooldownManager implements Listener {

    private final ScciConfig config;

    public GeneralCooldownManager(ScciConfig config) {
        this.config = config;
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
        apply(player, materialFromProjectile(projectile.getType().name()));
    }

    @EventHandler(ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        apply(event.getPlayer(), event.getItem());
    }

    /** Melee weapons (a mace, an axe, ...) are "used" by landing a hit
     * with them, not by right-clicking or throwing - MONITOR + ignoreCancelled
     * so this only reacts to damage that actually landed. */
    @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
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
        if (material == null) {
            return;
        }
        for (ScciConfig.GeneralCooldownRule rule : config.generalCooldownRules()) {
            if (rule.material() != material) {
                continue;
            }
            long ticks = rule.cooldownTicks();
            // don't shorten an already-longer cooldown (e.g. an in-combat
            // cooldown on the same material that's currently longer) -
            // only extend/set, same guard CooldownManager uses.
            if (player.getCooldown(material) < ticks) {
                player.setCooldown(material, (int) Math.min(Integer.MAX_VALUE, ticks));
            }
            return;
        }
    }

    /** {@link ProjectileLaunchEvent} gives an entity type name (e.g.
     * "SNOWBALL"), not the thrown ItemStack's material - the two share the
     * same name for every throwable vanilla item, so a straight lookup is
     * enough; falls back to null (no match, no-op) for anything without a
     * same-named Material (most projectiles - arrows, fireballs, etc. -
     * aren't held/cooldown-able items in the first place). */
    private Material materialFromProjectile(String entityTypeName) {
        return Material.matchMaterial(entityTypeName);
    }
}
