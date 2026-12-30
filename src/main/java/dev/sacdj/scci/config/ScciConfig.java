package dev.sacdj.scci.config;

import dev.sacdj.scdcc.FamilyOverrideApi;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Thin typed wrapper over config.yml, same pattern as the sibling SCDI/
 * SCDE plugins' own config classes - reload-safe, and {@link
 * #mergeMissingDefaults()} additively fills in anything missing from the
 * bundled default so a plugin update that adds new keys doesn't silently
 * no-op on an already-installed config.yml.
 */
public final class ScciConfig {

    private final JavaPlugin plugin;
    private FileConfiguration cfg;

    public ScciConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        plugin.saveDefaultConfig();
        this.cfg = plugin.getConfig();
        mergeMissingDefaults();
        applyFamilyOverrides();
    }

    /** SCDCC's optional, generic per-key config override system (see
     * {@code dev.sacdj.scdcc.FamilyOverrideApi}) - applied in memory only
     * (never saved to disk), after defaults are merged so an override can
     * target a brand-new key too. A no-op if SCDCC isn't installed or has
     * nothing configured for "scci". */
    private void applyFamilyOverrides() {
        FamilyOverrideApi family = Bukkit.getServicesManager().load(FamilyOverrideApi.class);
        if (family == null) {
            return;
        }
        for (Map.Entry<String, Object> entry : family.overridesFor("scci").entrySet()) {
            cfg.set(entry.getKey(), entry.getValue());
        }
    }

    private void mergeMissingDefaults() {
        try (InputStream in = plugin.getResource("config.yml")) {
            if (in == null) {
                return;
            }
            YamlConfiguration bundled = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
            boolean changed = false;
            for (String key : bundled.getKeys(true)) {
                if (bundled.isConfigurationSection(key)) {
                    continue;
                }
                // ignoreDefault=true is load-bearing here: plugin.getConfig()
                // auto-layers this same bundled resource as a DEFAULTS
                // fallback, so a plain contains(key) is ALWAYS true for
                // anything in the bundled config - even a key never
                // actually written to the physical file.
                if (!cfg.contains(key, true)) {
                    cfg.set(key, bundled.get(key));
                    changed = true;
                }
            }
            if (changed) {
                plugin.saveConfig();
            }
        } catch (java.io.IOException e) {
            plugin.getLogger().warning("Couldn't merge new config defaults: " + e.getMessage());
        }
    }

    public void reload() {
        plugin.reloadConfig();
        this.cfg = plugin.getConfig();
        mergeMissingDefaults();
        applyFamilyOverrides();
    }

    public FileConfiguration raw() {
        return cfg;
    }

    public void set(String path, Object value) {
        cfg.set(path, value);
        plugin.saveConfig();
    }

    // ---- combat ----

    public Duration combatDuration() {
        return Duration.ofMillis(cfg.getLong("combat.duration-ms", 10000));
    }

    public boolean hitTaggingEnabled() {
        return cfg.getBoolean("combat.hit-tagging-enabled", true);
    }

    /** Hitting a test dummy tags the attacker, same as hitting a real
     * player - lets the whole tag flow be tested solo. Needs SCDCC
     * installed for dummies to exist at all; see {@link
     * dev.sacdj.scci.dummy.DummyManager}. */
    public boolean dummyTagging() {
        return cfg.getBoolean("combat.dummy-tagging", true);
    }

    /** Off by default: only scci.admin players can spawn a test dummy. */
    public boolean dummyAllowPlayerSpawn() {
        return cfg.getBoolean("combat.dummy-allow-player-spawn", false);
    }

    public boolean tagAttacker() {
        return cfg.getBoolean("combat.tag-attacker", true);
    }

    public boolean tagVictim() {
        return cfg.getBoolean("combat.tag-victim", true);
    }

    public boolean pveMode() {
        return cfg.getBoolean("combat.pve-mode", false);
    }

    public boolean retagResetsTimer() {
        return cfg.getBoolean("combat.retag-resets-timer", true);
    }

    /** Whether a hit that retags (resets the timer while already tagged)
     * also gets the same brief actionbar flash a fresh tag does. */
    public boolean showRetagFlash() {
        return cfg.getBoolean("combat.show-retag-flash", true);
    }

    /** Off by default: anti-camping safety net - see {@link
     * dev.sacdj.scci.combat.SpawnKillProtectionTracker}. */
    public boolean spawnKillProtectionEnabled() {
        return cfg.getBoolean("combat.spawn-kill-protection-enabled", false);
    }

    /** How many kills by the same attacker, within the window, before the
     * victim gets protected from that attacker specifically. */
    public long spawnKillProtectionThreshold() {
        return Math.max(1, cfg.getLong("combat.spawn-kill-protection-threshold", 3));
    }

    /** Rolling window (seconds) the repeat-kill count is measured over -
     * kills older than this age out and stop counting toward the
     * threshold. */
    public long spawnKillProtectionWindowSeconds() {
        return Math.max(1, cfg.getLong("combat.spawn-kill-protection-window-seconds", 120));
    }

    /** How long (seconds), once triggered, the victim stays untaggable by
     * that specific attacker. */
    public long spawnKillProtectionDurationSeconds() {
        return Math.max(1, cfg.getLong("combat.spawn-kill-protection-duration-seconds", 30));
    }

    /** How fast the "(Tagged!)" flash alternates white/yellow, in ticks per
     * color - 1 (default) is every tick. The flash always covers the same
     * ~1s total window regardless of this value. */
    public long tagFlashIntervalTicks() {
        return Math.max(1, cfg.getLong("combat.tag-flash-interval-ticks", 1));
    }

    public boolean resetOnDeath() {
        return cfg.getBoolean("combat.reset-on-death", false);
    }

    /** Discourages combat logging: when on (default), quitting mid-tag does
     * NOT end the tag - the countdown keeps running server-side regardless
     * of connection state, and relogging before it expires drops the
     * player right back into the same combat state. Only a genuinely
     * offline expiry or an actual death still fully clears the tag. */
    public boolean persistTimerThroughRelog() {
        return cfg.getBoolean("combat.persist-timer-through-relog", true);
    }

    public boolean ignoreCreative() {
        return cfg.getBoolean("combat.ignore-creative", false);
    }

    public boolean rangedAttacksTag() {
        return cfg.getBoolean("combat.ranged-attacks-tag", true);
    }

    /** Snowballs deal 0 damage to players - off by default so a harmless
     * toss can't tag someone into combat the way a real hit does. */
    public boolean snowballsTag() {
        return cfg.getBoolean("combat.snowballs-tag", false);
    }

    public boolean teamTagAttacker() {
        return cfg.getBoolean("combat.team-tag-attacker", true);
    }

    public boolean teamTagVictim() {
        return cfg.getBoolean("combat.team-tag-victim", false);
    }

    /** Off by default: restores the old (pre-1.0-era) vanilla behavior of
     * snowballs actually dealing damage to players, not just knockback. When
     * on, the resulting real damage event handles tagging through the normal
     * PvP path - snowballsTag doesn't need to also be on. */
    public boolean snowballsDealDamage() {
        return cfg.getBoolean("combat.snowballs-deal-damage", false);
    }

    public double snowballsDamageAmount() {
        return cfg.getDouble("combat.snowballs-damage-amount", 1.0);
    }

    /** Off by default: vanilla snowballs already give a target a small
     * physics push on impact, but it's easy to miss - this is a separate,
     * explicit knockback applied in the snowball's own direction of
     * travel, independent of whether snowballs-tag/snowballs-deal-damage
     * are also on. */
    public boolean snowballsKnockback() {
        return cfg.getBoolean("combat.snowballs-knockback", false);
    }

    public double snowballsKnockbackStrength() {
        return cfg.getDouble("combat.snowballs-knockback-strength", 0.6);
    }

    // ---- cooldown-items ----

    /** A rule matches a material and, the instant it's used WHILE the
     * player is tagged, puts it on a vanilla item cooldown for
     * cooldownTicks - a genuine cooldown between uses (can be used again
     * once it expires, same fight or not), not a lockout for the rest of
     * combat. Getting tagged does nothing to the item by itself; only
     * actually using it while tagged starts the countdown. 0/omitted
     * falls back to combat.duration-ms - an admin who genuinely wants a
     * fight-length lock (single use, then nothing until combat ends) can
     * still get that by leaving cooldownTicks unset. */
    public record CooldownRule(Material material, long cooldownTicks) {
        Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("material", material.name());
            if (cooldownTicks > 0) {
                map.put("cooldown-ticks", cooldownTicks);
            }
            return map;
        }
    }

    public List<CooldownRule> cooldownItemRules() {
        List<Map<?, ?>> entries = cfg.getMapList("cooldown-items.types");
        List<CooldownRule> rules = new ArrayList<>();
        for (Map<?, ?> entry : entries) {
            Object rawMaterial = entry.get("material");
            Material material = rawMaterial == null ? null : Material.matchMaterial(String.valueOf(rawMaterial));
            if (material == null) {
                continue;
            }
            long ticks = 0;
            Object rawTicks = entry.get("cooldown-ticks");
            if (rawTicks instanceof Number number) {
                ticks = number.longValue();
            }
            rules.add(new CooldownRule(material, ticks));
        }
        return rules;
    }

    public void addCooldownItem(Material material, long cooldownTicks) {
        List<Map<String, Object>> entries = new ArrayList<>();
        for (CooldownRule existing : cooldownItemRules()) {
            if (existing.material() == material) {
                return;
            }
            entries.add(existing.toMap());
        }
        entries.add(new CooldownRule(material, cooldownTicks).toMap());
        set("cooldown-items.types", entries);
    }

    public void removeCooldownItem(int index) {
        List<CooldownRule> existing = cooldownItemRules();
        if (index < 0 || index >= existing.size()) {
            return;
        }
        List<Map<String, Object>> entries = new ArrayList<>();
        for (int i = 0; i < existing.size(); i++) {
            if (i != index) {
                entries.add(existing.get(i).toMap());
            }
        }
        set("cooldown-items.types", entries);
    }

    public boolean isInCombatCooldownItem(Material material) {
        for (CooldownRule rule : cooldownItemRules()) {
            if (rule.material() == material) {
                return true;
            }
        }
        return false;
    }

    // ---- general-cooldowns ----

    /** Unlike {@link CooldownRule} (in-combat only, applied for the
     * duration of a tag), a general cooldown fires the moment the item is
     * actually used - thrown, drunk/eaten, or right-click-activated -
     * regardless of whether the player is in combat at all, same as a
     * classic ability-cooldown plugin. cooldownTicks is NOT optional here
     * (there's no combat.duration-ms to fall back to since this isn't tied
     * to combat) - 0/omitted falls back to a fixed default instead. If a
     * material is listed in BOTH sections, both cooldowns are tracked
     * independently and whichever is currently longer just naturally wins
     * (see {@link dev.sacdj.scci.cooldown.GeneralCooldownManager} and
     * {@link dev.sacdj.scci.cooldown.CooldownManager} - both only ever
     * raise a material's cooldown, never lower it). */
    public record GeneralCooldownRule(Material material, long cooldownTicks) {
        Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("material", material.name());
            map.put("cooldown-ticks", cooldownTicks);
            return map;
        }
    }

    private static final long DEFAULT_GENERAL_COOLDOWN_TICKS = 100;

    public List<GeneralCooldownRule> generalCooldownRules() {
        List<Map<?, ?>> entries = cfg.getMapList("general-cooldowns.types");
        List<GeneralCooldownRule> rules = new ArrayList<>();
        for (Map<?, ?> entry : entries) {
            Object rawMaterial = entry.get("material");
            Material material = rawMaterial == null ? null : Material.matchMaterial(String.valueOf(rawMaterial));
            if (material == null) {
                continue;
            }
            long ticks = DEFAULT_GENERAL_COOLDOWN_TICKS;
            Object rawTicks = entry.get("cooldown-ticks");
            if (rawTicks instanceof Number number && number.longValue() > 0) {
                ticks = number.longValue();
            }
            rules.add(new GeneralCooldownRule(material, ticks));
        }
        return rules;
    }

    public void addGeneralCooldownItem(Material material, long cooldownTicks) {
        List<Map<String, Object>> entries = new ArrayList<>();
        for (GeneralCooldownRule existing : generalCooldownRules()) {
            if (existing.material() == material) {
                return;
            }
            entries.add(existing.toMap());
        }
        long ticks = cooldownTicks > 0 ? cooldownTicks : DEFAULT_GENERAL_COOLDOWN_TICKS;
        entries.add(new GeneralCooldownRule(material, ticks).toMap());
        set("general-cooldowns.types", entries);
    }

    public void removeGeneralCooldownItem(int index) {
        List<GeneralCooldownRule> existing = generalCooldownRules();
        if (index < 0 || index >= existing.size()) {
            return;
        }
        List<Map<String, Object>> entries = new ArrayList<>();
        for (int i = 0; i < existing.size(); i++) {
            if (i != index) {
                entries.add(existing.get(i).toMap());
            }
        }
        set("general-cooldowns.types", entries);
    }

    public boolean isGeneralCooldownItem(Material material) {
        for (GeneralCooldownRule rule : generalCooldownRules()) {
            if (rule.material() == material) {
                return true;
            }
        }
        return false;
    }

    // ---- proximity ----

    public boolean proximityEnabled() {
        return cfg.getBoolean("proximity.enabled", false);
    }

    public double proximityDistance() {
        return cfg.getDouble("proximity.distance", 6.0);
    }

    public double proximityRetagDistance() {
        return cfg.getDouble("proximity.retag-distance", 6.0);
    }

    public boolean proximityRoleByMovement() {
        return cfg.getBoolean("proximity.role-by-movement", false);
    }

    public boolean teamTagProximity() {
        return cfg.getBoolean("proximity.team-tag-proximity", false);
    }

    public long proximityIntervalTicks() {
        return Math.max(1, cfg.getLong("proximity.interval-ticks", 5));
    }

    // ---- commands ----

    /** Off by default: {@code /scci config list} and {@code /scci config
     * get <key>} (read-only) stay admin-only, same as before this setting
     * existed. On lets any player run those two to see the server's
     * current settings - {@code config set} (and every other admin
     * subcommand) always stays admin-only regardless of this. */
    public boolean allowPlayerSettingsView() {
        return cfg.getBoolean("commands.allow-player-settings-view", false);
    }

    // ---- teams ----

    /** On by default. When off, /scci team is disabled entirely - lets a
     * server that already runs its own faction/party plugin turn off this
     * plugin's own built-in team system instead of the two colliding. */
    public boolean teamsEnabled() {
        return cfg.getBoolean("teams.enabled", true);
    }

    public long teamRequestTimeoutSeconds() {
        return Math.max(1, cfg.getLong("teams.request-timeout-seconds", 30));
    }

    // ---- one-shot ----

    public boolean oneShotAnnounce() {
        return cfg.getBoolean("one-shot.announce", true);
    }

    public boolean oneShotIgnoreTag() {
        return cfg.getBoolean("one-shot.ignore-tag", false);
    }

    /** Empty/unset (default) means the original built-in broadcast line -
     * any other value replaces it, with {player} substituted for the
     * victim's name. Clearing it back to blank restores the original. */
    public String oneShotMessage() {
        return cfg.getString("one-shot.message", "");
    }

    /** Empty/unset (default) means vanilla's own death message, completely
     * untouched - any other value replaces it, but ONLY for a death with
     * a player killer (a real PvP kill). {player}/{attacker} substituted
     * for the victim's/killer's name. */
    public String deathMessage() {
        return cfg.getString("death.message", "");
    }

    public boolean oneShotCooldownEnabled() {
        return cfg.getBoolean("one-shot.cooldown-enabled", false);
    }

    public long oneShotCooldownSeconds() {
        return cfg.getLong("one-shot.cooldown-seconds", 10);
    }

    public boolean oneShotNoTagAttacker() {
        return cfg.getBoolean("one-shot.no-tag-attacker-on-kill", false);
    }

    public boolean oneShotNoTagVictim() {
        return cfg.getBoolean("one-shot.no-tag-victim-on-kill", true);
    }

    /** Empty/unset (default) means no sound at all - a one-shot is
     * already loud via its broadcast message, so this is opt-in, not on
     * by default like combat/safe. Not validated against vanilla's sound
     * registry (unlike most other sound settings) - played via the raw
     * sound-key overload of playSound so a resourcepack-defined custom
     * sound event works here too, not just real vanilla sounds. */
    public String oneShotSound() {
        String id = cfg.getString("one-shot.sound", "");
        return id == null || id.isBlank() ? null : id.trim();
    }

    public float oneShotSoundPitch() {
        return (float) cfg.getDouble("one-shot.sound-pitch", 1.0);
    }

    public float oneShotSoundVolume() {
        return (float) cfg.getDouble("one-shot.sound-volume", 1.0);
    }

    /** Off (default): only players near the victim's death location hear
     * it, like a normal world sound. On: every online player hears it
     * regardless of distance, matching how the kill broadcast itself is
     * already server-wide. */
    public boolean oneShotSoundGlobal() {
        return cfg.getBoolean("one-shot.sound-global", false);
    }

    // ---- sounds ----

    /** Raw sound key, not validated against vanilla's sound registry -
     * played via the raw sound-key overload of playSound, so a
     * resourcepack-defined custom sound event works here too, not just a
     * real vanilla sound. An invalid/unknown key just plays nothing
     * client-side instead of falling back to a default sound. */
    public String combatSound() {
        return cfg.getString("sounds.combat", "block.conduit.deactivate").trim();
    }

    public float combatPitch() {
        return (float) cfg.getDouble("sounds.combat-pitch", 2.0);
    }

    public float combatVolume() {
        return (float) cfg.getDouble("sounds.combat-volume", 1.0);
    }

    public String safeSound() {
        return cfg.getString("sounds.safe", "block.beacon.activate").trim();
    }

    public float safePitch() {
        return (float) cfg.getDouble("sounds.safe-pitch", 2.0);
    }

    public float safeVolume() {
        return (float) cfg.getDouble("sounds.safe-volume", 1.0);
    }

    /** Off by default: a retag (a hit while already tagged that resets the
     * timer) only gets the actionbar flash, no sound, same as before this
     * setting existed - on adds a distinct sound for it too. */
    public boolean playRetagSound() {
        return cfg.getBoolean("sounds.play-retag-sound", false);
    }

    public String retagSound() {
        return cfg.getString("sounds.retag", "block.note_block.bit").trim();
    }

    public float retagPitch() {
        return (float) cfg.getDouble("sounds.retag-pitch", 1.5);
    }

    public float retagVolume() {
        return (float) cfg.getDouble("sounds.retag-volume", 1.0);
    }

    // ---- display ----

    public boolean showActionBar() {
        return cfg.getBoolean("display.actionbar", true);
    }

    public boolean showDisabledText() {
        return cfg.getBoolean("display.show-disabled-text", true);
    }

    /** Full control over the actionbar sentence's wording/word order,
     * beyond just the icon/color/suffix-toggle pieces. Placeholders:
     * {icon} (pre-colored icon glyph), {phase} (a raw color code matching
     * the current red/gold/yellow countdown fade - applies to whatever
     * follows it in the template, same as any other color code), {seconds}
     * (the plain remaining-seconds number), {disabled-text} (" - items on
     * cooldown", or empty when display.show-disabled-text is off). The
     * default reproduces today's exact wording. */
    public String actionbarFormat() {
        return cfg.getString("display.actionbar-format", "{icon} {phase}In Combat{disabled-text} ({seconds}s)");
    }

    /** Same placeholders as {@link #actionbarFormat}, for the compact
     * fragment shown in SCDCC's combined actionbar instead of the full
     * sentence. */
    public String actionbarFamilyFormat() {
        return cfg.getString("display.actionbar-family-format", "{icon} {phase}{seconds}s");
    }

    public boolean showTitleOnTag() {
        return cfg.getBoolean("display.title-on-tag", true);
    }

    /** Off by default: the fresh-tag actionbar flash uses the literal text
     * "(Tagged!) " as its prefix, same as before this setting existed. On
     * replaces it with {@link #tagFlashSymbol}, which reads much more
     * compact in a combined actionbar where two or three products' own
     * "(Tagged!) " prefixes would otherwise all show at once. */
    public boolean tagFlashUseSymbol() {
        return cfg.getBoolean("display.tag-flash-use-symbol", false);
    }

    public String tagFlashSymbol() {
        String symbol = cfg.getString("display.tag-flash-symbol", "⚔");
        return symbol == null || symbol.isBlank() ? "⚔" : symbol;
    }

    /** Fade-in/stay/fade-out for the fresh-tag title popup, in ms. */
    public long titleFadeInMs() {
        return Math.max(0, cfg.getLong("display.title-fade-in-ms", 0));
    }

    public long titleStayMs() {
        return Math.max(0, cfg.getLong("display.title-stay-ms", 1000));
    }

    public long titleFadeOutMs() {
        return Math.max(0, cfg.getLong("display.title-fade-out-ms", 250));
    }

    /** Fixed color for the icon specifically, independent of the red/gold/
     * yellow phase-fade applied to the countdown digits next to it -
     * default LIGHT_PURPLE to visually distinguish from SCDI's GOLD and
     * SCDE's AQUA once multiple icons show together in a combined
     * actionbar (see SCDCC). */
    public net.md_5.bungee.api.ChatColor actionbarIconColor() {
        try {
            return net.md_5.bungee.api.ChatColor.valueOf(
                    cfg.getString("display.icon-color", "LIGHT_PURPLE").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return net.md_5.bungee.api.ChatColor.LIGHT_PURPLE;
        }
    }

    /** The glyph itself, independent of {@link #actionbarIconColor} -
     * default a reload/refresh-style symbol, matching what a cooldown
     * visually represents. */
    public String actionbarIcon() {
        String icon = cfg.getString("display.icon", "⟳");
        return icon == null || icon.isEmpty() ? "⟳" : icon;
    }

    /** Floating countdown that follows above a tagged player's head - a
     * real in-world text_display entity, not the actionbar/title. On by
     * default, matching the sibling plugins' own default. */
    public boolean showTimerTextDisplay() {
        return cfg.getBoolean("display.show-timer-text-display", true);
    }

    /** Off by default: an alternate/additional countdown display via the
     * BELOW_NAME scoreboard slot (a small number under the player's
     * nametag), same as the original datapack's own show_timer_above_head
     * setting - independent of display.show-timer-text-display above,
     * both can be on at once. BELOW_NAME is a single GLOBAL slot shared
     * by the whole server (and by every SCDI-family product, if more than
     * one has this on at once) - only turn this on in ONE product at a
     * time unless you're fine with them fighting over the slot. */
    public boolean showTimerAboveHead() {
        return cfg.getBoolean("display.show-timer-above-head", false);
    }

    /** Off (default): the floating timer display's icon keeps its own
     * fixed color above, only the seconds phase-fade/flash - matches how
     * the actionbar already renders it. On restores the icon also
     * following that color. */
    public boolean timerDisplayIconFollowsPhase() {
        return cfg.getBoolean("display.timer-icon-follows-phase", false);
    }

    /** Ticks the floating timer display smoothly glides over on each
     * reposition instead of snapping instantly. 0 disables smoothing. */
    public long timerDisplayTeleportDurationTicks() {
        return Math.max(0, cfg.getLong("display.timer-teleport-duration-ticks", 3));
    }

    private static Sound soundOrNull(String key) {
        String path = key.startsWith("minecraft:") ? key.substring("minecraft:".length()) : key;
        Sound sound = Registry.SOUNDS.get(NamespacedKey.minecraft(path));
        return sound != null ? sound : Sound.BLOCK_NOTE_BLOCK_BIT;
    }
}
