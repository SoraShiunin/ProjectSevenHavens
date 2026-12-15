package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritFormAttributes;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritSizeLeases;
import com.projectsevenhavens.util.ActionBar;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.util.DamageHandler;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.util.Vector;

/** Main-thread player port of the active Wilds SelfScale session. */
public final class SelfScale extends SpiritAbility {
    private static final String PATH = "Abilities.Spirits.Neutral.SelfScale.";
    private static final String RELEASE = "SelfScaleRelease", JUMP = "SelfScaleJump", BREAK = "SelfScaleBreak";
    private static final double TINY = 1d / 7, EPS = 1e-6;
    private enum Mode { HUGE, JUMP, BREAK, SYNERGIZE, ENERGY_RELEASE, TINY, EXIT, NONE }
    private final World origin;
    private final long cooldown;
    private final int oldSlot;
    private SpiritSizeLeases.Lease body;
    private SpiritFormAttributes attributes;
    private boolean synergized, jumpAirborne, exitRequested, closing;
    private long jumpedAt = -1, breakingAt = -1, chargeAt = -1, beamAt = -1;
    private double beamGrowth;

    public SelfScale(Player player) {
        super(player);
        origin = player == null ? null : player.getWorld();
        oldSlot = player == null ? -1 : player.getInventory().getHeldItemSlot();
        cooldown = integer("Cooldown", 2000, 0, 60000);
        var manager = SpiritModule.getSizeLeases();
        if (manager == null || bPlayer == null || !bPlayer.canCurrentlyBendWithWeapons() || !bPlayer.canBend(this)
                || hasAbility(player, SelfScale.class) || hasAbility(player, com.projectsevenhavens.spirit.ability.light.LightForm.class)
                || MultiAbilityManager.hasMultiAbilityBound(player)) return;
        body = manager.acquire(player, this::allowed);
        if (body == null) return;
        start();
        if (!isStarted() || isRemoved()) { if (body != null) body.close(); return; }
        if (body == null || !body.isActive() || player.getWorld() != origin || !bPlayer.canBend(this)
                || player.getInventory().getHeldItemSlot() != oldSlot || MultiAbilityManager.hasMultiAbilityBound(player)
                || hasAbility(player, com.projectsevenhavens.spirit.ability.light.LightForm.class)) { remove(); return; }
        attributes = new SpiritFormAttributes(player);
        player.getInventory().setHeldItemSlot(0);
        BendingBoardManager.updateModeSlots(player);
        var controls = new java.util.StringJoiner(UiColors.DIVIDER + " • ");
        for (int slot = 0; slot < 7; slot++) {
            controls.add(UiColors.TITLE.toString() + (slot + 1) + " " + UiColors.TEXT + modeName(slot));
        }
        ActionBar.sendActionBar(getElement().getColor() + getName() + UiColors.DIVIDER + " | " + controls, player);
    }

    private boolean allowed(Location at) {
        return at.getWorld() == origin && at.getBlockY() >= origin.getMinHeight() && at.getBlockY() < origin.getMaxHeight()
                && origin.getWorldBorder().isInside(at) && origin.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
                && !GeneralMethods.isRegionProtectedFromBuild(this, at);
    }

    private Mode mode() {
        int slot = player.getInventory().getHeldItemSlot();
        return slot >= 0 && slot < 7 ? Mode.values()[slot] : Mode.NONE;
    }

    public static String modeName(int slot) {
        return switch (slot) {
            case 0 -> "Huge";
            case 1 -> "Jump";
            case 2 -> "Break";
            case 3 -> "Synergize";
            case 4 -> "EnergyRelease";
            case 5 -> "Tiny";
            case 6 -> "Exit";
            default -> "";
        };
    }

    public boolean modeToggled(int slot) {
        return slot == 3 && !closing && !isRemoved() && body != null && body.isActive() && synergized;
    }

    private boolean live() {
        return !closing && !isRemoved() && body != null && body.isActive() && attributes != null && player.isOnline() && !player.isDead()
                && player.getWorld() == origin && !MultiAbilityManager.hasMultiAbilityBound(player)
                && getName().equalsIgnoreCase(bPlayer.getAbilities().get(oldSlot + 1))
                && bPlayer.canBendIgnoreBindsCooldowns(this) && allowed(player.getLocation());
    }

    public static boolean ownsModeInput(Player player) {
        var form = getAbility(player, SelfScale.class);
        return form != null && form.attributes != null && !form.isRemoved();
    }

    /** The seventh action is Exit. Slots eight and nine never expose ordinary bindings. */
    public static boolean modeSlot(Player player, int slot) {
        if (!ownsModeInput(player)) return com.projectsevenhavens.spirit.ability.light.LightForm.modeSlot(player, slot);
        if (slot >= 0 && slot < 7) ActionBar.sendActionBar(UiColors.hint(SpiritElement.NEUTRAL.getColor(), "SelfScale", UiColors.TITLE, modeName(slot)), player);
        return true;
    }

    private void punch() {
        if (!live() || beamAt >= 0 || exitRequested) return;
        Mode mode = mode();
        if (mode == Mode.EXIT) {
            exitRequested = true;
            return;
        }
        if (body.factor() < 7 - EPS) return;
        long tick = getRunningTicks();
        switch (mode) {
            case JUMP -> {
                if (jumpedAt >= 0 || !player.isOnGround() || bPlayer.isOnCooldown(JUMP)) return;
                Vector velocity = horizontal(GeneralMethods.getBendingEye(player).getDirection()).multiply(.4)
                        .setY(number("JumpVelocity", 1.6, .5, 3));
                if (!GeneralMethods.tryDirectMotion(this, player, velocity, (affected, impulse) -> affected == player
                        && live() && AirMovementRoute.permitted(this, player.getLocation(), impulse) && !isRemoved()
                        && Stamina.spendForAction(this, "Jump"))) return;
                bPlayer.addCooldown(JUMP, integer("JumpCooldown", 8000, 0, 60000), false);
                jumpedAt = tick;
                jumpAirborne = false;
            }
            case BREAK -> {
                if (breakingAt < 0 && !bPlayer.isOnCooldown(BREAK) && Stamina.spendForAction(this, "Break")) {
                    breakingAt = tick;
                    bPlayer.addCooldown(BREAK, integer("BreakCooldown", 6000, 0, 60000), false);
                }
            }
            case SYNERGIZE -> changeHealth(!synergized);
            default -> { }
        }
    }

    @Override public void progress() {
        if (!live()) { remove(); return; }
        long tick = getRunningTicks();
        body.refresh();
        if (closing || isRemoved()) return;
        if (exitRequested) {
            if (body.restoreBody()) remove();
            else if (tick % 20 == 0) ActionBar.sendActionBar(getElement().getColor() + "SelfScale: " + UiColors.WARNING + "move into open space to restore your size.", player);
            return;
        }
        if (beamAt >= 0) {
            if (!player.isSneaking() || tick - beamAt >= integer("BeamDurationTicks", 40, 1, 200)) { remove(); return; }
            beam(tick);
            return;
        }
        Mode mode = mode();
        switch (mode) {
            case HUGE -> body.resize(Math.min(7, body.factor() + 6d / integer("GrowthTicks", 120, 1, 1200)));
            case TINY -> {
                changeHealth(false);
                body.resize(Math.max(TINY, body.factor() - (1 - TINY) / integer("ShrinkTicks", 60, 1, 1200)));
            }
            default -> { }
        }
        if (closing || isRemoved()) return;
        attributes.set(Attribute.MOVEMENT_SPEED, body.factor() <= TINY + EPS ? 2 : 1);
        if (body.factor() < 7 - EPS || (synergized && tick % 20 == 0 && !Stamina.spendForAction(this, "Synergize")))
            changeHealth(false);
        if (jumpedAt >= 0) {
            jumpAirborne |= !player.isOnGround();
            if (jumpAirborne && player.isOnGround()) {
                impact(player.getLocation(), number("ImpactRadius", 4, 1, 8), number("ImpactDamage", 5, 0, 200), false);
                if (!live()) return;
                jumpedAt = -1;
            } else if (tick - jumpedAt > 200) jumpedAt = -1;
        }
        if (breakingAt >= 0) {
            Methods.spawnParticle(Particle.END_ROD, player.getEyeLocation().add(player.getEyeLocation().getDirection()), 2, .25, .25, .25, 0);
            if (tick - breakingAt >= integer("BreakWindupTicks", 12, 1, 120)) {
                impact(player.getLocation().add(0, 1, 0), number("BreakRange", 6, 1, 8), number("BreakDamage", 6, 0, 200), true);
                if (!live()) return;
                breakingAt = -1;
            }
        }
        if (mode == Mode.ENERGY_RELEASE && player.isSneaking() && body.factor() > 1) {
            if (chargeAt < 0) chargeAt = tick;
            double progress = Math.min(1, (double) (tick - chargeAt) / integer("BeamChargeTicks", 20, 1, 200));
            double spread = .5 * (1 - progress);
            Methods.spawnParticle(Particle.END_ROD, player.getEyeLocation(), 2, spread, spread, spread, 0);
            if (progress >= 1 && !bPlayer.isOnCooldown(RELEASE)) {
                double stored = body.factor();
                if (body.restoreBody() && live()) {
                    beamGrowth = stored;
                    changeHealth(false);
                    attributes.set(Attribute.MOVEMENT_SPEED, 1);
                    jumpedAt = breakingAt = -1;
                    beamAt = tick;
                    bPlayer.addCooldown(RELEASE, integer("BeamCooldown", 120000, 0, 300000), false);
                    bPlayer.addCooldown(this);
                }
            }
        } else chargeAt = -1;
        if (tick % 20 == 0) ActionBar.sendActionBar(getElement().getColor() + "SelfScale: " + UiColors.TEXT + mode + "  " + UiColors.TITLE + Math.round(body.factor() * 100) + "%", player);
    }

    private void changeHealth(boolean wanted) {
        if (wanted != synergized && attributes != null && attributes.set(Attribute.MAX_HEALTH, wanted ? 2 : 1)) {
            synergized = wanted;
            BendingBoardManager.updateModeSlots(player);
        }
    }

    private void impact(Location center, double radius, double damage, boolean forward) {
        if (!allowed(center)) return;
        Vector aim = horizontal(GeneralMethods.getBendingEye(player).getDirection());
        int scanned = 0;
        for (var candidate : origin.getNearbyEntities(center, radius, radius, radius, LivingEntity.class::isInstance)) {
            if (++scanned > 128) break;
            if (!(candidate instanceof LivingEntity target) || !hostile(target)) continue;
            Vector offset = target.getBoundingBox().getCenter().subtract(center.toVector());
            if (offset.lengthSquared() > radius * radius || forward && horizontal(offset).dot(aim) <= .4
                    || !AirMovementRoute.clear(this, center, offset, .05)) continue;
            if (damage <= 0 || !DamageHandler.damageEntityConfirmed(target, damage, this)) continue;
            if (!isRemoved() && target.isValid() && !target.isDead() && hostile(target)) {
                Vector impulse = offset.lengthSquared() > EPS ? offset.normalize().multiply(.8).add(new Vector(0, .4, 0)) : new Vector(0, .4, 0);
                GeneralMethods.trySetVelocity(this, target, impulse, (affected, velocity) -> affected == target
                        && live() && hostile(target) && AirMovementRoute.permitted(this, target.getLocation(), velocity)
                        && !isRemoved());
            }
        }
        for (int i = 0; i < 24; i++) {
            double angle = i * Math.PI / 12;
            Vector offset = new Vector(Math.cos(angle), 0, Math.sin(angle));
            var spot = center.clone().add(offset.clone().multiply(radius)).add(0, .2, 0);
            if ((!forward || offset.dot(aim) > .4) && allowed(spot)) Methods.spawnParticle(Particle.END_ROD, spot, 1, .1, .1, .1, 0);
        }
        origin.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, .7f, .7f);
        if (live()) ExplosionDebris.burst(this, center, SpiritPalette.SPIRIT.body);
    }

    private void beam(long tick) {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector aim = eye.getDirection().normalize();
        double range = number("BeamRange", 20, 1, 32);
        Location end = eye;
        for (int i = 1; i <= 24; i++) {
            var spot = eye.clone().add(aim.clone().multiply(range * i / 24));
            if (!allowed(spot) || !AirMovementRoute.clear(this, end, spot.toVector().subtract(end.toVector()), .1)
                    || com.projectsevenhavens.airbending.AirShield.blocksAttack(this, end, spot)) break;
            end = spot;
            if (tick % 2 == 0) Methods.spawnParticle(Particle.END_ROD, spot, 1, .15, .15, .15, 0);
        }
        range = end.distance(eye);
        if ((tick - beamAt) % 10 != 0 || range < EPS) return;
        int scanned = 0;
        for (var candidate : origin.getNearbyEntities(org.bukkit.util.BoundingBox.of(eye, end).expand(.3), LivingEntity.class::isInstance)) {
            if (++scanned > 128) break;
            if (!(candidate instanceof LivingEntity target) || !hostile(target)) continue;
            var hit = target.getBoundingBox().clone().expand(.3).rayTrace(eye.toVector(), aim, range);
            if (hit != null && allowed(hit.getHitPosition().toLocation(origin))
                    && AirMovementRoute.clear(this, eye, target.getBoundingBox().getCenter().subtract(eye.toVector()), .1)) {
                double damage = number("BeamDamage", 1, 0, 200) * beamGrowth;
                if (damage > 0 && DamageHandler.damageEntityConfirmed(target, damage, this) && live())
                    ExplosionDebris.burst(this, hit.getHitPosition().toLocation(origin), SpiritPalette.SPIRIT.accent);
            }
        }
    }

    private boolean hostile(LivingEntity target) {
        return !closing && !isRemoved() && player.getWorld() == origin && player.isOnline() && !player.isDead()
                && Methods.canHarm(this, target);
    }

    static Vector horizontal(Vector v) {
        Vector xz = v.clone().setY(0);
        return xz.lengthSquared() < EPS ? new Vector() : xz.normalize();
    }

    @Override public void remove() {
        if (isRemoved() || closing) return;
        closing = true;
        if (attributes != null) {
            attributes.close();
            attributes = null;
            if (player.isOnline() && !MultiAbilityManager.hasMultiAbilityBound(player) && oldSlot >= 0) {
                player.getInventory().setHeldItemSlot(oldSlot);
                BendingBoardManager.updateModeSlots(player);
            }
            if (bPlayer != null && beamAt < 0) bPlayer.addCooldown(this);
        }
        if (body != null) { body.close(); body = null; }
        super.remove();
    }

    private static double number(String key, double fallback, double min, double max) {
        double n = SpiritModule.getConfig().getDouble(PATH + key, fallback);
        return Double.isFinite(n) ? Math.clamp(n, min, max) : fallback;
    }
    private static int integer(String key, int fallback, int min, int max) {
        return Math.clamp(SpiritModule.getConfig().getInt(PATH + key, fallback), min, max);
    }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", true); }
    @Override public String getName() { return "SelfScale"; }
    @Override public String getAbilityType() { return MOBILITY; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() {
        return beamAt >= 0 ? Math.max(cooldown, integer("BeamCooldown", 120000, 0, 300000)) : cooldown;
    }
    @Override public boolean consumesSustainedStamina() { return attributes != null; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isExplosiveAbility() { return false; }

    public static final class Controls implements Listener {
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onAnimation(PlayerAnimationEvent event) {
            if (event.getAnimationType() != PlayerAnimationType.ARM_SWING) return;
            Player player = event.getPlayer();
            if (com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player)) return;
            var active = getAbility(player, SelfScale.class);
            if (active != null) { if (active.mode() != Mode.NONE) active.punch(); return; }
            var bender = com.projectsevenhavens.BendingPlayer.getBendingPlayer(player);
            if (bender != null && "SelfScale".equalsIgnoreCase(bender.getBoundAbilityName())
                    && !com.projectsevenhavens.BendingListener.spiritInputReserved(player, bender.getBoundAbilityName())) new SelfScale(player);
        }

        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onFall(EntityDamageEvent event) {
            if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player p)) return;
            var active = getAbility(p, SelfScale.class);
            if (active != null && active.jumpedAt >= 0 && active.live()) event.setCancelled(true);
        }

        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onMelee(EntityDamageByEntityEvent event) {
            var damager = event.getDamager();
            Player player = damager instanceof Player p ? p
                    : damager instanceof Projectile shot && shot.getShooter() instanceof Player p ? p : null;
            if (player == null) return;
            var active = getAbility(player, SelfScale.class);
            if (active == null || active.body == null) {
                var leases = SpiritModule.getSizeLeases();
                if (leases != null && leases.awaitingTinyReturn(player)) event.setCancelled(true);
                return;
            }
            double scale = active.body.factor();
            if (scale <= TINY + EPS) { event.setCancelled(true); return; }
            if (scale >= 7 - EPS && damager == player && event.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK
                    && player.getInventory().getItemInMainHand().getType().isAir()
                    && event.getEntity() instanceof LivingEntity target && active.live() && active.hostile(target)
                    && !DamageHandler.isReceivingDamage(target)) {
                event.setDamage(event.getDamage() * 3);
                Methods.spawnParticle(Particle.END_ROD, target.getLocation().add(0, .6, 0), 8, .3, .3, .3, 0);
            }
        }
    }
}
