package dev.sacdj.scci.combat;

import dev.sacdj.scci.config.ScciConfig;
import dev.sacdj.scci.team.TeamManager;
import org.bukkit.GameMode;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** Translates real PvP damage into tag calls, same pattern as the sibling
 * item-disabling/effect-disabling plugins' own CombatListener. Unlike
 * either sibling, death needs no special handling here beyond the usual
 * reset-on-death check: a vanilla item cooldown is live per-player state
 * that already survives death/respawn on its own (same as an enderpearl's
 * cooldown does), so there's nothing to discard/re-apply the way SCDE
 * must for potion effects. */
public final class CombatListener implements Listener {

    private final ScciConfig config;
    private final CombatManager combat;
    private final TeamManager teams;
    private final OneShotTracker oneShot;
    private final SpawnKillProtectionTracker spawnKillProtection;

    public CombatListener(ScciConfig config, CombatManager combat, TeamManager teams, OneShotTracker oneShot,
                           SpawnKillProtectionTracker spawnKillProtection) {
        this.config = config;
        this.combat = combat;
        this.teams = teams;
        this.oneShot = oneShot;
        this.spawnKillProtection = spawnKillProtection;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        Entity victimEntity = event.getEntity();
        Entity rawDamager = event.getDamager();
        Entity attackerEntity = rawDamager instanceof Projectile projectile
                ? asEntity(projectile.getShooter())
                : rawDamager;

        // self-splash (e.g. a wind charge's knockback/fall damage catching
        // its own thrower) isn't PvP - without this a player can tag
        // themselves into combat by hitting nobody but themselves.
        if (victimEntity.equals(attackerEntity)) {
            return;
        }

        boolean isRanged = rawDamager instanceof Projectile;
        if (isRanged && !config.rangedAttacksTag()) {
            return;
        }
        // snowballs deal 0 damage to players by default - a harmless toss
        // shouldn't be able to tag someone into combat the same way a
        // real hit does, so this defaults off (excluded) rather than
        // needing an admin to find and disable it after the fact. Gated
        // on the event's ACTUAL final damage, not this product's own
        // snowballs-deal-damage flag - that way it doesn't matter WHICH
        // installed SCDI-family product (or a third-party plugin) is the
        // one that made this snowball deal real damage; once it has, this
        // is observably a genuine hit for every product, not just
        // whichever one flipped its own toggle.
        if (rawDamager instanceof Snowball && !config.snowballsTag() && event.getFinalDamage() <= 0) {
            return;
        }

        boolean victimIsPlayer = victimEntity instanceof Player;
        boolean attackerIsPlayer = attackerEntity instanceof Player;

        if (victimIsPlayer && attackerIsPlayer) {
            handlePvpHit((Player) victimEntity, (Player) attackerEntity, event.getFinalDamage());
            return;
        }

        if (!config.hitTaggingEnabled() || !config.pveMode()) {
            return;
        }

        if (victimIsPlayer) {
            maybeTag((Player) victimEntity);
        } else if (attackerIsPlayer) {
            maybeTag((Player) attackerEntity);
        }
    }

    /** Snowballs deal 0 damage to a player target in vanilla, and Bukkit
     * never fires {@link EntityDamageByEntityEvent} at all for a zero-
     * damage hit - so combat.snowballs-tag can never fire from {@link
     * #onDamage} alone, no matter its value. {@link ProjectileHitEvent}
     * fires for ANY projectile-entity collision regardless of damage,
     * which is what actually makes snowball tagging possible. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onProjectileHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Snowball snowball)) {
            return;
        }
        if (!(event.getHitEntity() instanceof Player victim) || !(snowball.getShooter() instanceof Player attacker)) {
            return;
        }
        if (config.snowballsKnockback()) {
            applySnowballKnockback(victim, snowball);
        }
        if (config.snowballsDealDamage()) {
            // real damage now - the resulting EntityDamageByEntityEvent
            // handles tagging through the normal onDamage path, so don't
            // ALSO handle it here (that would double-tag/double-count
            // toward one-shot).
            victim.damage(config.snowballsDamageAmount(), snowball);
            return;
        }
        if (!config.snowballsTag()) {
            return;
        }
        handlePvpHit(victim, attacker, 0.0);
    }

    /** Independent of snowballs-tag/snowballs-deal-damage - vanilla
     * snowballs already give a target a small physics push on impact, but
     * it's easy to miss; this applies an explicit, configurable-strength
     * push in the snowball's own direction of travel, with a slight
     * upward component so it reads as a real knockback pop rather than
     * just sliding the target along the ground. */
    private void applySnowballKnockback(Player victim, Snowball snowball) {
        org.bukkit.util.Vector direction = snowball.getVelocity();
        if (direction.lengthSquared() < 1.0E-4) {
            return;
        }
        direction = direction.normalize();
        direction.setY(Math.max(direction.getY(), 0.15));
        victim.setVelocity(victim.getVelocity().add(direction.multiply(config.snowballsKnockbackStrength())));
    }

    private void handlePvpHit(Player victim, Player attacker, double damage) {
        boolean victimWasTagged = combat.isTagged(victim);
        double postDamageHealth = victim.getHealth() - damage;
        boolean wasOneShot = oneShot.onPlayerHit(victim, attacker, victimWasTagged, postDamageHealth);

        if (!config.hitTaggingEnabled()) {
            return;
        }
        boolean skipVictim = wasOneShot && config.oneShotNoTagVictim();
        boolean skipAttacker = wasOneShot && config.oneShotNoTagAttacker();
        boolean sameTeam = teams.sameTeam(victim, attacker);
        boolean victimGate = sameTeam ? config.teamTagVictim() : config.tagVictim();
        boolean attackerGate = sameTeam ? config.teamTagAttacker() : config.tagAttacker();
        // repeat-kill protection: once this specific attacker has camped/
        // killed this victim enough times, the victim stops being
        // taggable by them for a while - lets them actually escape with
        // their item cooldowns back to normal instead of getting
        // re-tagged the instant they respawn into the same camper.
        if (spawnKillProtection.isProtectedFrom(victim, attacker)) {
            victimGate = false;
        }

        if (victimGate && !skipVictim) {
            maybeTag(victim);
        }
        if (attackerGate && !skipAttacker) {
            maybeTag(attacker);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        oneShot.onDeath(player);
        Player killer = player.getKiller();
        if (killer != null) {
            spawnKillProtection.onKill(player, killer);
            applyCustomDeathMessage(event, player, killer);
        }
        if (config.resetOnDeath() && combat.isTagged(player)) {
            combat.releaseAfterDeath(player);
        }
    }

    /** {@link ScciConfig#deathMessage} blank (default) = do nothing, vanilla's
     * own death message stands untouched. Only ever called for a real PvP
     * kill (killer != null). */
    private void applyCustomDeathMessage(PlayerDeathEvent event, Player victim, Player killer) {
        String template = config.deathMessage();
        if (template.isBlank()) {
            return;
        }
        String legacy = org.bukkit.ChatColor.translateAlternateColorCodes('&',
                template.replace("{player}", victim.getName()).replace("{attacker}", killer.getName()));
        event.deathMessage(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(legacy));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        combat.releaseOnQuit(event.getPlayer());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        combat.catchUpIfExpired(event.getPlayer());
    }

    private void maybeTag(Player player) {
        if (config.ignoreCreative() && player.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        combat.tag(player);
    }

    private static Entity asEntity(org.bukkit.projectiles.ProjectileSource source) {
        return source instanceof Entity entity ? entity : null;
    }
}
