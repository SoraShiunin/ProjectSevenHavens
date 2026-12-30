package com.projectsevenhavens.avatar;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.AvatarAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.spirit.utilities.PrimalConnectionLease;
import com.projectsevenhavens.wilds.Wilds;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectTypeCategory;

/** An active PrimalLink can awaken the recipient's normal state once per health dip. */
public final class SpiritAvatar extends AvatarAbility implements PassiveAbility {
    private boolean armed = true;
    private AvatarState awakened;
    private enum Action { RELEASE, ARM, REQUIRE_LINK, FIND_STATE, CREATE_IF_ABSENT, CLEANSE }
    private static final Action[] ACTIONS = Action.values();

    public SpiritAvatar(Player player) {
        super(player);
        // PassiveManager starts the instance after construction.
    }

    /** A permission can return during a session without an element change or rejoin. */
    public static void onLink(Player recipient) {
        var gate432 = BloodGate.SpiritAvatar_onLink_gate1.observe(hasAbility(recipient, SpiritAvatar.class));
        if (gate432.probe == 2) gate432 = gate432.observe(recipient.hasPermission("bending.avatar"));
        if (gate432.accept()) return;
        var passive = getAbility(SpiritAvatar.class);
        if (PassiveManager.hasPassive(recipient, passive)) new SpiritAvatar(recipient).start();
    }

    private boolean linked() {
        var policy = BloodGate.SpiritAvatar_linked;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CastChecks.active(this);
                case 2 -> PrimalConnectionLease.received(player);
                case 3 -> bPlayer.hasElement(Element.AVATAR);
                case 4 -> PassiveManager.hasPassive(player, this);
                case 5 -> bPlayer.canUsePassive(this);
                case 6 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override public void progress() {
        var maximum = player.getAttribute(Attribute.MAX_HEALTH);
        boolean present = maximum != null;
        double max = present ? maximum.getValue() : 0;
        double fraction = present ? Wilds.number(this, "health-threshold", BloodTuning.Wilds_SpiritAvatar_HealthThreshold) : 0;
        var effectGate66 = BloodGate.SpiritAvatar_progress_effect1.observe(present);
        if (effectGate66.probe == 2) effectGate66 = effectGate66.observe(awakened != null);
        if (effectGate66.probe == 3) effectGate66 = effectGate66.observe(awakened.isRemoved());
        if (effectGate66.accept()) awakened = null;
        int[] actions = new int[4];
        int count = BloodRules.force_spirit(present, present ? player.getHealth() : 0, max, fraction,
                armed, awakened != null, actions);
        AvatarState state = null;
        for (int i = 0; i < count; i++) {
            switch (ACTIONS[actions[i]]) {
                case RELEASE -> { release(); return; }
                case ARM -> armed = true;
                case REQUIRE_LINK -> { if (!linked()) { release(); return; } }
                case FIND_STATE -> state = getAbility(player, AvatarState.class);
                case CREATE_IF_ABSENT -> {
                    if (state != null) continue;
                    var definition = getAbility(AvatarState.class);
                    var gate433 = BloodGate.SpiritAvatar_progress_gate1.observe(definition == null);
                    if (gate433.probe == 2) gate433 = gate433.observe(bPlayer.isOnCooldown(definition));
                    if (gate433.probe == 3) gate433 = gate433.observe(Stamina.canAffordActivation(player, definition));
                    if (gate433.probe == 4) gate433 = gate433.observe(bPlayer.canBendIgnoreBinds(definition));
                    if (gate433.probe == 5) gate433 = gate433.observe(linked());
                    if (gate433.probe == 6) gate433 = gate433.observe(hasAbility(player, AvatarState.class));
                    if (gate433.accept()) return;
                    state = new AvatarState(player);
                    boolean active = CastChecks.active(state);
                    if (active) awakened = state;
                    var decision300 = BloodGate.SpiritAvatar_progress_decision1.observe(active);
                    if (decision300.probe == 2) decision300 = decision300.observe(linked());
                    boolean connected = decision300.accept();
                    int result = BloodRules.force_awaken(active, connected,
                            connected && getAbility(player, AvatarState.class) == state);
                    if (result < 0) { release(); return; }
                    if (result == 0) return;
                    player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 1, 0), 24, .5, .5, .5, .02);
                }
                case CLEANSE -> {
                    if (!CastChecks.active(state)) return;
                    armed = false;
                    for (var effect : player.getActivePotionEffects()) {
                        if (effect.getType().getCategory() != PotionEffectTypeCategory.HARMFUL) continue;
                        var gate434 = BloodGate.SpiritAvatar_progress_gate2.observe(linked());
                        if (gate434.probe == 2) gate434 = gate434.observe(CastChecks.active(state));
                        if (gate434.accept()) break;
                        player.removePotionEffect(effect.getType());
                    }
                }
            }
        }
    }

    void reset() {
        armed = true;
        release();
    }

    private void release() {
        AvatarState owned = awakened;
        awakened = null;
        var liveBranch88 = BloodGate.SpiritAvatar_release_branch1.observe(owned != null);
        if (liveBranch88.probe == 2) liveBranch88 = liveBranch88.observe(owned.isRemoved());
        if (liveBranch88.accept()) owned.remove();
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally { release(); }
    }

    @Override public String getName() { return "SpiritAvatar"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return com.projectsevenhavens.util.BloodCatalog.SpiritAvatar.getCooldown; }
    @Override public boolean isInstantiable() { return com.projectsevenhavens.util.BloodCatalog.SpiritAvatar.isInstantiable; }
    @Override public boolean isProgressable() { return com.projectsevenhavens.util.BloodCatalog.SpiritAvatar.isProgressable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.SpiritAvatar.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.SpiritAvatar.isHarmlessAbility; }
}
