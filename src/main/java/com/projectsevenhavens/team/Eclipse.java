package com.projectsevenhavens.team;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.BeamRope;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.spirit.ability.light.Shelter;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritShards;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.waterbending.SurgeWall;

/** The beams leave a guard at their meeting point. Light aims and returns one caught shot. */
public final class Eclipse extends CooperativeMove implements ContactFields.Receiver {
    private enum Stage { GUARD, PASS, READY, BEAM, SPENT }

    // Use the shared directional guard and its collision veto without impersonating a water source.
    private static final ElementalPart GUARD = ElementalPart.of(ElementalPart.Matter.NONE,
            ElementalPart.State.FIELD, ElementalPart.Effect.GUARD);
    private static final ElementalPart RETURN = ElementalPart.of(ElementalPart.Matter.NONE, ElementalPart.State.LAUNCHED);
    private static final SpiritPalette DARK = SpiritPalette.DARK, LIGHT = SpiritPalette.LIGHT;
    private static final double GUARD_RADIUS = 1.65, BEAM_RADIUS = .32;
    private static final int GUARD_TICKS = 80, PASS_TICKS = 40, AIM_TICKS = 60;
    private static final int TRAIL = 4, RANGE = 24;
    private final SpiritShards shadow = new SpiritShards(8, DARK);
    private final SpiritShards light = new SpiritShards(6, LIGHT);
    private final List<Location> path = new ArrayList<>(TRAIL + 1);
    private BeamRope beam;
    private Stage stage;
    private long expires;
    private Location head;
    private Vector direction;
    private int distance;

    public Eclipse(Player player) { super(player); }

    private static Location chest(Player who) {
        return who.getLocation().add(0, Math.min(1.05, who.getHeight() * .6), 0);
    }

    private static void hint(Player who, String message) {
        ChatUtil.sendActionBar(UiColors.TITLE + "Eclipse" + UiColors.DOT + UiColors.TEXT + message, who);
    }

    @Override protected boolean prepare() {
        if (!Reaction.WATER_INTERCEPTION.enabled() || !player.getWorld().getPVP()) {
            hint(player, "Enemy projectile interception is disabled here.");
            return false;
        }
        head = contact();
        return clear(arrival(), head, .08);
    }

    @Override protected boolean activate() {
        return Reaction.WATER_INTERCEPTION.enabled() && player.getWorld().getPVP()
                && clear(head, chest(partner()), .1);
    }

    @Override protected void advance(int tick) {
        // The field only exists after both participants have paid.
        if (stage == null) {
            stage = Stage.GUARD;
            expires = getCurrentTick() + GUARD_TICKS;
            hint(player, "Face the incoming shot to catch it.");
            if (!solo()) hint(partner(), "Wait for the catch, then aim and punch.");
        }
        if (getCurrentTick() >= expires) {
            if (stage == Stage.GUARD) hint(player, "The guard expired.");
            if (stage == Stage.PASS) hint(partner(), "The charge faded before it reached you.");
            if (stage == Stage.READY) hint(partner(), "The charge faded.");
            remove();
            return;
        }
        switch (stage) {
            case GUARD -> {
                if (!Reaction.WATER_INTERCEPTION.enabled() || !clear(head, head, .08)) { remove(); return; }
                guard(head, GUARD_RADIUS, tick);
                if (!isRemoved() && stage == Stage.GUARD) ContactFields.publish(this, List.of(head), GUARD_RADIUS);
            }
            case PASS -> pass(tick);
            case READY -> {
                head = chest(partner());
                if (!clear(head, head, .1)) { remove(); return; }
                charge(.56, tick);
                if (expires - getCurrentTick() == 20) hint(partner(), "Aim and punch now!");
            }
            case BEAM -> fly();
            case SPENT -> remove();
        }
    }

    @Override public ElementalPart material(CoreAbility cast, Location point) {
        return stage == Stage.GUARD ? GUARD : ElementalPart.NONE;
    }

    @Override public boolean accepts(Reaction rule, CoreAbility source, Location contact) {
        // A returned beam can strike ordinary guards but can never charge another Eclipse.
        if (rule != Reaction.WATER_INTERCEPTION || stage != Stage.GUARD || getCurrentTick() >= expires
                || source instanceof Eclipse || contact.getWorld() != player.getWorld()) return false;
        Location center = head;
        Vector toShot = contact.toVector().subtract(center.toVector());
        double depth = GeneralMethods.getBendingEye(player).getDirection().dot(toShot);
        // The attacking cast may be progressing between our ticks. Recheck both players
        // here, including when a collision listener changed a slot or revoked permission.
        return depth > 0 && depth >= .6 * toShot.length() && toShot.lengthSquared() <= GUARD_RADIUS * GUARD_RADIUS
                && maintained() && enemy(source.getPlayer()) && clear(contact, center, .01);
    }

    @Override public boolean receive(Reaction rule, CoreAbility source, Location contact) {
        if (!accepts(rule, source, contact) || stage != Stage.GUARD || isRemoved()) return false;
        // Retire the receiver before any effects can trigger another contact. The incoming
        // ability owns removal of the intercepted component, including multi-shot casts.
        stage = Stage.PASS;
        expires = getCurrentTick() + PASS_TICKS;
        ContactFields.forget(this);
        head = contact.clone();
        shadow.close();
        spark(head, DARK, 12);
        head.getWorld().playSound(head, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, .8f, .55f);
        hint(player, "Shot caught!");
        return true;
    }

    private void pass(int tick) {
        Location end = chest(partner());
        if (head.getWorld() != end.getWorld()) { remove(); return; }
        Location next = EffectTravel.tip(head, end, 1);
        if (!clear(head, next, .1)) {
            if (!isRemoved()) hint(partner(), "The charge was blocked.");
            remove();
            return;
        }
        head = next;
        spark(head, LIGHT, 3);
        if (head.distanceSquared(end) < 1e-8) {
            stage = Stage.READY;
            expires = getCurrentTick() + AIM_TICKS;
            head.getWorld().playSound(head, Sound.BLOCK_AMETHYST_BLOCK_CHIME, .8f, 1.5f);
            hint(partner(), "Aim and punch to return the shot within 3 seconds.");
        }
        charge(stage == Stage.READY ? .56 : .18, tick);
    }

    @Override protected boolean acceptsPunch(Player actor) {
        return actor == partner() && stage == Stage.READY && getCurrentTick() < expires;
    }

    @Override protected void trigger(Player actor) {
        Location eye = GeneralMethods.getBendingEye(actor);
        Vector aim = eye.getDirection();
        if (!Double.isFinite(aim.lengthSquared()) || aim.lengthSquared() < .001) return;
        if (!clear(chest(actor), eye, .08) || !GeneralMethods.projectileClear(eye, BEAM_RADIUS)) {
            if (!isRemoved()) hint(actor, "Move clear and punch to fire.");
            return;
        }
        if (isRemoved() || stage != Stage.READY) return;
        stage = Stage.BEAM;
        expires = getCurrentTick() + RANGE + 1;
        direction = aim.normalize();
        head = eye;
        path.add(head);
        beam = new BeamRope(this, TRAIL, LIGHT.brightness);
        light.close();
        head.getWorld().playSound(head, Sound.ENTITY_EVOKER_CAST_SPELL, .65f, 1.8f);
    }

    private boolean clear(Location from, Location to, double width) {
        return from.getWorld() == to.getWorld() && partner().getWorld() == from.getWorld()
                && CastChecks.permitted(this, from) && CastChecks.permitted(this, to)
                && AirMovementRoute.clear(this, partner(), from, to.toVector().subtract(from.toVector()), width)
                && !isRemoved();
    }

    private boolean blocked(Location next) {
        if (!clear(head, next, BEAM_RADIUS) || GeneralMethods.crossesClosedCorner(head, next)
                || AirShield.blocksAttack(this, head, next) || SurgeWall.getWallBlocks().containsKey(next.getBlock())) return true;
        for (Shelter shelter : getAbilities(Shelter.class)) {
            if (shelter.getPlayer() != player && shelter.getPlayer() != partner() && shelter.protects(next)) return true;
        }
        return ContactFields.intercept(this, next, RETURN, direction) || isRemoved();
    }

    private void fly() {
        // Only the moving front hits. The trailing braid occupies the last four traveled blocks.
        for (int step = 0; step < 5; step++) {
            Location next = head.clone().add(direction.clone().multiply(.2));
            if (blocked(next)) { remove(); return; }
            for (var body : ProjectileContact.between(this, head, next, BEAM_RADIUS)) {
                if (!(body instanceof LivingEntity target) || target instanceof ArmorStand || !enemy(target)) continue;
                Location center = target.getBoundingBox().getCenter().toLocation(target.getWorld());
                if (!clear(next, center, .01) || AirShield.blocksAttack(this, next, center) || isRemoved()) continue;
                stage = Stage.SPENT;
                head = next;
                spark(head, LIGHT, 12);
                DamageHandler.damageEntity(target, partner(), 6, this);
                remove();
                return;
            }
            head = next;
        }
        spark(head, LIGHT, 3);
        if (path.size() > TRAIL) path.removeFirst();
        path.add(head);
        int spans = path.size() - 1;
        beam.begin(spans, path::get, i -> BEAM_RADIUS);
        try {
            for (int i = 0; i < spans && !isRemoved(); i++) {
                if (!beam.segment(path.get(i), path.get(i + 1), LIGHT.core, LIGHT.accent, DARK.core, BEAM_RADIUS)
                        && CastChecks.permitted(this, path.get(i))) spark(path.get(i), DARK, 2);
            }
        } finally {
            beam.end();
        }
        if (++distance >= RANGE) remove();
    }

    // The rim sits at the boundary of the forward spherical cap accepted above.
    private void guard(Location center, double radius, int tick) {
        Location eye = GeneralMethods.getBendingEye(player);
        double yaw = Math.toRadians(eye.getYaw());
        Vector forward = eye.getDirection(), side = new Vector(Math.cos(yaw), 0, Math.sin(yaw));
        Vector up = forward.clone().crossProduct(side);
        Location middle = center.clone().add(forward.multiply(.6 * radius));
        for (int i = 0; i < 8 && !isRemoved(); i++) {
            double angle = -.11 * tick + i * Math.TAU / 8;
            Location at = middle.clone().add(side.clone().multiply(.8 * radius * Math.cos(angle)))
                    .add(up.clone().multiply(.8 * radius * Math.sin(angle)));
            if (!clear(at, center, .01) || !GeneralMethods.projectileClear(at, .1)) shadow.hide(i);
            else shadow.place(i, at, DARK.segment(i), .12f, .48f, .13f, -yaw, angle);
        }
    }

    private void charge(double radius, int tick) {
        for (int i = 0; i < 6 && !isRemoved(); i++) {
            double angle = tick * .17 + i * Math.TAU / 6;
            Location at = head.clone().add(radius * Math.cos(angle), .08 * Math.sin(2 * angle), radius * Math.sin(angle));
            if (!CastChecks.permitted(this, at) || !GeneralMethods.projectileClear(at, .1)) light.hide(i);
            else light.place(i, at, LIGHT.segment(i), .12f, .22f, .13f, -angle, .36);
        }
    }

    private static void spark(Location at, SpiritPalette palette, int count) {
        at.getWorld().spawnParticle(palette.particle, at, count, .09, .09, .09, 0);
    }

    @Override public Location getLocation() {
        return head == null ? super.getLocation() : head.clone();
    }

    @Override protected void cleanup() {
        ContactFields.forget(this);
        shadow.close();
        light.close();
        if (beam != null) beam.close();
    }
}
