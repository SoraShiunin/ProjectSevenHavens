package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.spirit.ability.water.SpiritConversion;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritShards;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.wilds.Wilds;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

/** Hold an operator-only conversion around the caster. Recipients can enter or leave until release. */
abstract class LandConversion extends WaterAbility {
    private static final int SHARDS = BloodTuning.Constant_LandConversion_SHARDS;
    private static final int MAX_TARGETS = BloodTuning.Constant_LandConversion_MAX_TARGETS;

    private final boolean light;
    private final SpiritPalette palette;
    private final SpiritShards shards;
    private final World world;
    private final int slot;
    private final double radius, maximumHealthRatio;
    private final long charge, duration, cooldown;
    private final boolean setElement;
    private final Effect ordinary, playerEffect;
    private boolean releasing;
    private final double[] orbit = new double[5];
    private final int[] trails = new int[MAX_TARGETS];

    private record Effect(int duration, int level, double damage) {}

    LandConversion(Player caster, boolean light) {
        // A denied constructor must not leave a startable CoreAbility, even for wildcard holders.
        super(caster != null && caster.isOp() ? caster : null);
        this.light = light;
        palette = light ? SpiritPalette.LIGHT : SpiritPalette.DARK;
        shards = new SpiritShards(SHARDS, palette);
        world = caster == null ? null : caster.getWorld();
        slot = caster == null ? 0 : caster.getInventory().getHeldItemSlot() + 1;
        double[] options = new double[8];
        options[0] = Wilds.number(this, "radius", BloodTuning.Wilds_LandConversion_Radius);
        options[1] = Wilds.ticks(this, "duration", BloodTuning.Wilds_LandConversion_Duration);
        options[2] = Wilds.ticks(this, "charge", BloodTuning.Wilds_LandConversion_Charge);
        cooldown = Wilds.cooldown(this, BloodTuning.Wilds_LandConversion_Cooldown);
        options[3] = Wilds.number(this, "maximum-health-ratio", BloodTuning.Wilds_LandConversion_MaximumHealthRatio);
        setElement = Wilds.flag(this, "set-element", BloodTuning.Wilds_LandConversion_SetElement);
        options[4] = Wilds.ticks(this, "effect-duration", BloodTuning.Wilds_LandConversion_EffectDuration);
        options[5] = Wilds.number(this, "effect-level", BloodTuning.Wilds_LandConversion_EffectLevel);
        double damage = Wilds.number(this, "damage", BloodTuning.Wilds_LandConversion_Damage);
        options[6] = Wilds.ticks(this, "player-effect-duration", BloodTuning.Wilds_LandConversion_PlayerEffectDuration);
        options[7] = Wilds.number(this, "player-effect-level", BloodTuning.Wilds_LandConversion_PlayerEffectLevel);
        double playerDamage = Wilds.number(this, "player-damage", BloodTuning.Wilds_LandConversion_PlayerDamage);
        charge = BloodRules.tide_conversion(light, options);
        radius = options[0];
        duration = (long) options[1];
        maximumHealthRatio = options[3];
        ordinary = new Effect((int) options[4], (int) options[5], damage);
        playerEffect = new Effect((int) options[6], (int) options[7], playerDamage);
        var gate2415 = BloodGate.LandConversion_Effect_gate1.observe(bPlayer == null);
        if (gate2415.probe == 2) gate2415 = gate2415.observe(current(caster) != null);
        if (gate2415.accept()) return;
        CastChecks.open(this, () -> {
            var gate2416 = BloodGate.LandConversion_Effect_gate2.observe(ownsGesture());
            if (gate2416.probe == 2) gate2416 = gate2416.observe(current(caster) != null);
            if (gate2416.accept()) return;
            start(false);
            var gate2417 = BloodGate.LandConversion_Effect_gate3.observe(isStarted());
            if (gate2417.probe == 2) gate2417 = gate2417.observe(isRemoved());
            if (gate2417.accept()) {
                if (!valid()) remove();
                else ChatUtil.castStarted(this);
            }
        });
    }

    static LandConversion current(Player player) {
        LandPurity purity = getAbility(player, LandPurity.class);
        return purity != null ? purity : getAbility(player, LandCorruption.class);
    }

    int slot() { return slot; }

    private boolean ownsGesture() {
        var policy = BloodGate.LandConversion_ownsGesture;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> isRemoved();
                case 2 -> player != null;
                case 3 -> player.isOp();
                case 4 -> isEnabled();
                case 5 -> player.isOnline();
                case 6 -> player.isValid();
                case 7 -> player.isDead();
                case 8 -> player.hasMetadata("NPC");
                case 9 -> player.getGameMode() != GameMode.SPECTATOR;
                case 10 -> player.getWorld() == world;
                case 11 -> player.getInventory().getHeldItemSlot() + 1 == slot;
                case 12 -> MultiAbilityManager.hasMultiAbilityBound(player);
                case 13 -> getName().equalsIgnoreCase(bPlayer.getAbilities().get(slot));
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean valid() {
        var decision1157 = BloodGate.LandConversion_valid_decision1.observe(isStarted());
        if (decision1157.probe == 2) decision1157 = decision1157.observe(BloodRules.drain_window(getRunningTicks(), duration, charge, false));
        if (decision1157.probe == 3) decision1157 = decision1157.observe(ownsGesture());
        if (decision1157.probe == 4) decision1157 = decision1157.observe(CastChecks.maintain(this, true));
        if (decision1157.probe == 5) decision1157 = decision1157.observe(CastChecks.permitted(this, player.getLocation()));
        if (decision1157.probe == 6) decision1157 = decision1157.observe(ownsGesture());
        return decision1157.accept();
    }

    private BoundingBox area() {
        // The original area is a cube centered on the feet, including bodies touching its faces.
        Location feet = player.getLocation();
        double[] box = new double[6];
        BloodRules.drain_cube(feet.getX(), feet.getY(), feet.getZ(), radius, box);
        return new BoundingBox(box[0], box[1], box[2], box[3], box[4], box[5]);
    }

    private List<LivingEntity> recipients() {
        Location eye = player.getEyeLocation();
        var candidates = world.getNearbyEntities(area(), e -> e != player && e instanceof LivingEntity).stream()
                .map(LivingEntity.class::cast).toList();
        if (candidates.isEmpty()) return List.of();
        double[] distances = new double[candidates.size()];
        int[] order = new int[candidates.size()];
        if (candidates.size() > 1) {
            for (int i = 0; i < distances.length; i++) distances[i] = candidates.get(i).getLocation().distanceSquared(eye);
        }
        // Filter after ranking so protected targets do not consume the cap.
        int count = BloodRules.haunt_rank(distances, -1, order);
        var selected = new ArrayList<LivingEntity>();
        for (int i = 0; i < count && selected.size() < MAX_TARGETS; i++) {
            var candidate = candidates.get(order[i]);
            if (SpiritConversion.reachable(this, candidate, light)) selected.add(candidate);
        }
        return List.copyOf(selected);
    }

    private boolean canAffect(LivingEntity target) {
        var policy = BloodGate.LandConversion_canAffect;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> valid();
                case 2 -> target.getWorld() == world;
                case 3 -> area().overlaps(target.getBoundingBox());
                case 4 -> SpiritConversion.reachable(this, target, light);
                case 5 -> ownsGesture();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override public void progress() {
        if (releasing) return;
        var gate2418 = BloodGate.LandConversion_progress_gate1.observe(valid());
        if (gate2418.probe == 2) gate2418 = gate2418.observe(player.isSneaking());
        if (gate2418.accept()) {
            remove();
            return;
        }
        long age = getRunningTicks();
        int percent = BloodRules.tidepool_charge(age, charge, light, orbit);
        boolean ready = orbit[4] != 0;
        if (percent >= 0) {
            ChatUtil.sendActionBar(getElement().getColor() + getName() + " " + UiColors.TITLE
                    + percent + "%"
                    + (ready ? UiColors.DIVIDER + " | " + UiColors.POSITIVE + "Ready" : ""), player);
        }
        double angle = orbit[0];
        List<LivingEntity> targets = recipients();
        // Stagger trails only in crowds, retaining all recipients for release.
        int count = BloodRules.tide_recipients(age, targets.size(), Math.cos(angle), Math.sin(angle), orbit, trails);
        int index = 0;
        for (int i = 0; i < count; i++) {
            if (!ownsGesture()) { remove(); return; }
            boolean trailTick = trails[i] != 0;
            var gate2419 = BloodGate.LandConversion_progress_gate2.observe(trailTick);
            if (gate2419.probe == 2) gate2419 = gate2419.observe(index >= SHARDS);
            if (gate2419.accept()) continue;
            Location point = targets.get(i).getLocation().add(orbit[2], orbit[1], orbit[3]);
            if (!CastChecks.permitted(this, point)) continue;
            if (trailTick) palette.conversion(point, ready);
            if (index < SHARDS) {
                shards.place(index++, point, ready ? palette.accent : palette.core,
                        .085f, ready ? .19f : .12f, .085f, -angle, .55);
            }
        }
        while (index < SHARDS) shards.hide(index++);
    }

    /** A lost sneak or expired hold is free. Only an accepted release with recipients settles once. */
    void release() {
        var gate2420 = BloodGate.LandConversion_release_gate1.observe(releasing);
        if (gate2420.probe == 2) gate2420 = gate2420.observe(isRemoved());
        if (gate2420.accept()) return;
        releasing = true;
        boolean paid = false;
        try {
            var decision1158 = BloodGate.LandConversion_release_decision1.observe(BloodRules.drain_window(getRunningTicks(), duration, charge, true));
            if (decision1158.probe == 2) decision1158 = decision1158.observe(valid());
            if (decision1158.accept()) return;
            for (LivingEntity target : recipients()) {
                boolean owns = ownsGesture();
                int action = BloodRules.tidepool_release(owns, owns && canAffect(target), paid);
                if (action < 0) break;
                if (action == 0) continue;
                if (action == 1) {
                    if (!Stamina.spend(this, false)) return;
                    paid = true;
                }
                apply(target);
            }
        } finally {
            try { if (paid) bPlayer.addCooldown(this); }
            finally { remove(); }
        }
    }

    private void apply(LivingEntity target) {
        Location at = target.getLocation();
        var recipient = new SpiritConversion.Recipient(this, target, light, () -> canAffect(target));
        int plan = BloodRules.tidepool_effect(target instanceof Player, setElement, light);
        var decision1159 = BloodGate.LandConversion_apply_decision1.observe((plan & 1) != 0);
        if (decision1159.probe == 2) decision1159 = decision1159.observe(recipient.convert(maximumHealthRatio));
        boolean converted = decision1159.accept();
        if (!converted) {
            Effect effect = (plan & 2) != 0 ? playerEffect : ordinary;
            if (!recipient.fallback(effect.duration, effect.level, effect.damage)) return;
        }
        var gate2421 = BloodGate.LandConversion_apply_gate1.observe(ownsGesture());
        if (gate2421.probe == 2) gate2421 = gate2421.observe(CastChecks.permitted(this, at));
        if (gate2421.accept()) return;
        var decision1160 = BloodGate.LandConversion_apply_decision2.observe(converted);
        if (decision1160.probe == 2) decision1160 = decision1160.observe((plan & 4) != 0);
        boolean portal = decision1160.accept();
        world.spawnParticle(portal ? Particle.PORTAL : (plan & 8) != 0 ? Particle.FIREWORK : Particle.WITCH,
                at, portal ? 8 : 3, .35, .45, .35, .025);
    }

    @Override public void remove() {
        var liveBranch750 = BloodGate.LandConversion_remove_branch1.observe(player == null);
        if (liveBranch750.probe == 2) liveBranch750 = liveBranch750.observe(isRemoved());
        if (liveBranch750.accept()) return;
        try { shards.close(); }
        finally { super.remove(); }
    }

    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.LandConversion.isCollidable; }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.LandConversion.consumesSustainedStamina; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.LandConversion.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.LandConversion.isHarmlessAbility; }
}
