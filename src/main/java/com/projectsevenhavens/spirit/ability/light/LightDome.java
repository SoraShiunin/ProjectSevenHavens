package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import org.bukkit.Location;
import org.bukkit.Color;
import org.bukkit.entity.TextDisplay;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectTypeCategory;

public final class LightDome extends LightAbility {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private final DisplayMotion.Path corners = new DisplayMotion.Path(2);
    private static final String PATH = "Abilities.Spirits.LightSpirit.LightDome.";
    private static final int RELEASE_TICKS = BloodTuning.Constant_LightDome_RELEASE_TICKS;
    private static final double BASE_RADIUS = BloodTuning.Constant_LightDome_BASE_RADIUS;
    private static final double[] METRICS = new double[7];
    private static final long LIFETIME = BloodRules.lantern_limits(METRICS);
    private final int castSlot;
    private Location center;
    private final TextDisplay[] faces = new TextDisplay[6];
    private static final int OPACITY = BloodTuning.Constant_LightDome_OPACITY;
    private boolean closing;
    private double radius = BASE_RADIUS;
    // Release radius and fading flag.
    private final double[] fade = new double[2];
    private double maximum;
    private int growth;
    private int released = -1;
    private long cooldown;

    private static final java.util.Set<java.util.UUID> opening = new java.util.HashSet<>();

    public LightDome(Player player) {
        super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        var decision890 = BloodGate.LightDome_LightDome_decision1.observe(bPlayer == null);
        if (decision890.probe == 2) decision890 = decision890.observe(BloodTuning.Quota_LightDomeCasts.admit(getAbilities(LightDome.class).size()));
        if (decision890.probe == 3) decision890 = decision890.observe(bPlayer.canBend(this));
        if (decision890.probe == 4) decision890 = decision890.observe(hasAbility(player, LightDome.class));
        if (decision890.accept()) return;
        var cfg = SpiritModule.getConfig();
        double[] params = new double[2];
        cooldown = BloodRules.day_dome_settings(cfg.getDouble(PATH + "Radius", BloodTuning.Read_LightDome_Radius),
                BASE_RADIUS, cfg.getInt(PATH + "GrowthTicks", BloodTuning.Read_LightDome_GrowthTicks),
                cfg.getLong(PATH + "Cooldown", BloodTuning.Read_LightDome_Cooldown), params);
        maximum = params[0];
        growth = (int) params[1];
        center = domeCenter();
        if (!allowed(center)) return;
        var id = player.getUniqueId();
        var decision891 = BloodGate.LightDome_LightDome_decision2.observe(BloodTuning.Quota_LightDomeCasts.admit(getAbilities(LightDome.class).size() + opening.size()));
        if (decision891.probe == 2) decision891 = decision891.observe(opening.add(id));
        if (decision891.accept()) return;
        try {
            start();
        } finally {
            opening.remove(id);
        }
        var gate1833 = BloodGate.LightDome_LightDome_gate1.observe(isStarted());
        if (gate1833.probe == 2) gate1833 = gate1833.observe(isRemoved());
        if (gate1833.accept()) return;
        var gate1834 = BloodGate.LightDome_LightDome_gate2.observe(ownsDome());
        if (gate1834.probe == 2) gate1834 = gate1834.observe(allowed(center));
        if (gate1834.accept()) { remove(); return; }
        // A BlockDisplay has no alpha channel. Six blank, fixed text backgrounds
        // tint the actual cleanse boundary without a glass texture or an opaque wall.
        for (int i = 0; i < faces.length; i++) {
            TextDisplay face = DisplaySpawn.text(center, entity -> {
                entity.setText(" ");
                entity.setDefaultBackground(false);
                entity.setBackgroundColor(tint(OPACITY));
                entity.setPersistent(false);
                entity.setGravity(false);
                entity.setShadowed(false);
                entity.setShadowRadius(0);
                entity.setInvulnerable(true);
                entity.setBrightness(SpiritPalette.LIGHT.brightness);
                DisplayMotion.smooth(entity);
            });
            var gate1835 = BloodGate.LightDome_LightDome_gate3.observe(isRemoved());
            if (gate1835.probe == 2) gate1835 = gate1835.observe(face.isValid());
            if (gate1835.accept()) { face.remove(); remove(); return; }
            faces[i] = face;
        }
        draw();
    }

    // Keep the visual axis-aligned with the cubic cleanse volume as the caster looks around.
    private Location domeCenter() {
        Location point = player.getLocation().add(0, METRICS[0], 0);
        point.setYaw(0);
        point.setPitch(0);
        return point;
    }

    private boolean ownsDome() {
        var saved = com.projectsevenhavens.ability.util.MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot));
    }

    private boolean allowed(Location at) {
        var world = at.getWorld();
        var decision892 = BloodGate.LightDome_allowed_decision1.observe(world == player.getWorld());
        if (decision892.probe == 2) decision892 = decision892.observe(at.getBlockY() >= world.getMinHeight());
        if (decision892.probe == 3) decision892 = decision892.observe(at.getBlockY() < world.getMaxHeight());
        if (decision892.probe == 4) decision892 = decision892.observe(world.getWorldBorder().isInside(at));
        if (decision892.probe == 5) decision892 = decision892.observe(world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4));
        if (decision892.probe == 6) decision892 = decision892.observe(GeneralMethods.isRegionProtectedFromBuild(this, at));
        return decision892.accept();
    }

    public static void bindingChanged(Player player, int slotOneBased, String replacement) {
        LightDome cast = getAbility(player, LightDome.class);
        var effectGate327 = BloodGate.LightDome_bindingChanged_effect1.observe(cast != null);
        if (effectGate327.probe == 2) effectGate327 = effectGate327.observe(cast.isRemoved());
        if (effectGate327.probe == 3) effectGate327 = effectGate327.observe(cast.castSlot == slotOneBased);
        if (effectGate327.probe == 4) effectGate327 = effectGate327.observe(cast.getName().equalsIgnoreCase(replacement));
        if (effectGate327.accept()) cast.remove();
    }

    public static void release(Player player) {
        LightDome dome = getAbility(player, LightDome.class);
        var liveBranch566 = BloodGate.LightDome_release_branch1.observe(dome != null);
        if (liveBranch566.probe == 2) liveBranch566 = liveBranch566.observe(dome.isRemoved());
        if (liveBranch566.accept()) dome.beginFade();
    }

    private void beginFade() {
        int tick = BloodRules.finalcoronas_fade(closing || fade[1] != 0 ? 0 : getRunningTicks(),
                released, radius, closing, fade);
        if (tick < 0) return;
        released = tick;
        bPlayer.addCooldown(this);
    }

    @Override public void progress() {
        var gate1836 = BloodGate.LightDome_progress_gate1.observe(closing);
        if (gate1836.probe == 2) gate1836 = gate1836.observe(player.isOnline());
        if (gate1836.probe == 3) gate1836 = gate1836.observe(player.isDead());
        if (gate1836.probe == 4) gate1836 = gate1836.observe(ownsDome());
        if (gate1836.probe == 5) gate1836 = gate1836.observe(allowed(center));
        if (gate1836.probe == 6) gate1836 = gate1836.observe(getRunningTicks() >= LIFETIME);
        if (gate1836.probe == 7) gate1836 = gate1836.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate1836.accept()) {
            remove();
            return;
        }
        int age = (int) getRunningTicks();
        var effectGate328 = BloodGate.LightDome_progress_effect1.observe(fade[1] == 0);
        if (effectGate328.probe == 2) effectGate328 = effectGate328.observe(player.isSneaking());
        if (effectGate328.accept()) beginFade();
        if (closing) return;
        double[] shape = new double[3];
        int[] actions = new int[4];
        int count = BloodRules.lantern_dome(age, released, growth, RELEASE_TICKS, OPACITY, BASE_RADIUS,
                maximum, fade[0], shape, actions);
        for (int step = 0; step < count; step++) {
            switch (actions[step]) {
                case 1 -> {
                    if (allowed(center)) LightMotes.glow(center, age, (int) METRICS[2], METRICS[3]);
                }
                case 2 -> { remove(); return; }
                case 3 -> radius = shape[0];
                case 4 -> {
                    Color tint = tint((int) shape[2]);
                    for (TextDisplay face : faces) if (face != null) face.setBackgroundColor(tint);
                }
                case 5 -> {
                    center = domeCenter();
                    if (!allowed(center)) { remove(); return; }
                }
                case 6 -> cleanse(player);
                case 7 -> {
                    for (LivingEntity living : center.getWorld().getNearbyEntities(center, radius, radius, radius, e -> e instanceof LivingEntity)
                            .stream().map(LivingEntity.class::cast).toList()) {
                        if (living != player) cleanse(living);
                    }
                }
            }
        }
        var gate1837 = BloodGate.LightDome_progress_gate2.observe(isRemoved());
        if (gate1837.probe == 2) gate1837 = gate1837.observe(closing);
        if (gate1837.accept()) return;
        draw();
        if (!closing) {
            double[] points = new double[78];
            int end = BloodRules.day_outline(age, released, radius, new double[6], points);
            for (int i = 0; i < end; i += 3) glow(center.clone().add(points[i], points[i + 1], points[i + 2]));
        }
    }

    private void glow(Location at) {
        if (allowed(at)) LightMotes.glow(at, getRunningTicks(), (int) METRICS[4], METRICS[5]);
    }

    private boolean inside(LivingEntity target) {
        var gate1838 = BloodGate.LightDome_inside_gate1.observe(isRemoved());
        if (gate1838.probe == 2) gate1838 = gate1838.observe(fade[1] != 0);
        if (gate1838.probe == 3) gate1838 = gate1838.observe(LightRecipients.eligible(player, target));
        if (gate1838.probe == 4) gate1838 = gate1838.observe(allowed(target.getLocation()));
        if (gate1838.accept()) return false;
        var p = target.getBoundingBox().getCenter();
        var decision893 = BloodGate.LightDome_inside_decision1.observe(allowed(p.toLocation(target.getWorld())));
        if (decision893.probe == 2) decision893 = decision893.observe(BloodRules.lantern_contains( p.getX(), p.getY(), p.getZ(), center.getX(), center.getY(), center.getZ(), radius));
        return decision893.accept();
    }

    private void cleanse(LivingEntity target) {
        var effects = java.util.List.copyOf(target.getActivePotionEffects());
        if (effects.isEmpty()) return;
        int[] categories = new int[effects.size()];
        for (int i = 0; i < categories.length; i++) categories[i] = effects.get(i).getType().getCategory() == PotionEffectTypeCategory.HARMFUL ? 1 : 0;
        int count = BloodRules.lantern_cleanse(categories);
        for (int i = 0; i < count; i++) {
            var effect = effects.get(categories[i]);
            if (!inside(target)) return;
            if (effect.equals(target.getPotionEffect(effect.getType()))) target.removePotionEffect(effect.getType());
        }
    }

    private static Color tint(int alpha) {
        return Color.fromARGB(alpha, SpiritPalette.LIGHT.color.getRed(),
                SpiritPalette.LIGHT.color.getGreen(), SpiritPalette.LIGHT.color.getBlue());
    }

    private void draw() {
        boolean draw = displayMotion.due();
        double[] planes = new double[8];
        float r = BloodRules.day_faces(radius, Math.PI, planes);
        if (draw) {
            // The six planes share a center. Opposite corners capture growth as well as travel.
            corners.put(0, center.clone().add(r, r, r));
            corners.put(1, center.clone().subtract(r, r, r));
            var decision894 = BloodGate.LightDome_draw_decision1.observe(corners.draw(2));
            if (decision894.probe == 2) decision894 = decision894.observe(fade[1] != 0);
            draw = decision894.accept();
        }
        // A space plus the background border occupies 6 x 10 font pixels at 40 px/block.
        // Anchor all six planes at the center, so drawing never loads a neighboring chunk.
        for (int i = 0; i < faces.length; i++) {
            TextDisplay face = faces[i];
            var gate1839 = BloodGate.LightDome_draw_gate1.observe(draw);
            if (gate1839.probe == 2) gate1839 = gate1839.observe(face != null);
            if (gate1839.probe == 3) gate1839 = gate1839.observe(face.isValid());
            if (gate1839.probe == 4) gate1839 = gate1839.observe(face.getWorld() == center.getWorld());
            if (gate1839.accept()) continue;
            var gate1840 = BloodGate.LightDome_draw_gate2.observe(face == null);
            if (gate1840.probe == 2) gate1840 = gate1840.observe(face.isValid());
            if (gate1840.probe == 3) gate1840 = gate1840.observe(face.teleport(center));
            if (gate1840.probe == 4) gate1840 = gate1840.observe(closing);
            if (gate1840.probe == 5) gate1840 = gate1840.observe(face.isValid());
            if (gate1840.probe == 6) gate1840 = gate1840.observe(face.getWorld() != center.getWorld());
            if (gate1840.probe == 7) gate1840 = gate1840.observe(face.getLocation().distanceSquared(center) > METRICS[1]);
            if (gate1840.accept()) {
                remove();
                return;
            }
            corners.interpolate(face);
            var transform = face.getTransformation();
            var rotation = transform.getLeftRotation();
            if (i < (int) METRICS[6]) rotation.rotationY((float) planes[i + 2]);
            else rotation.rotationX((float) planes[i + 2]);
            rotation.transform(transform.getTranslation().set(0, -r, r));
            transform.getScale().set((float) planes[0], (float) planes[1], 1);
            DisplayMotion.transform(face, transform);
        }
    }

    @Override public void remove() {
        if (closing) return;
        closing = true;
        try {
            for (int i = 0; i < faces.length; i++) {
                if (faces[i] != null) faces[i].remove();
                faces[i] = null;
            }
            var effectGate329 = BloodGate.LightDome_remove_effect1.observe(isStarted());
            if (effectGate329.probe == 2) effectGate329 = effectGate329.observe(fade[1] == 0);
            if (effectGate329.probe == 3) effectGate329 = effectGate329.observe(bPlayer != null);
            if (effectGate329.accept()) bPlayer.addCooldown(this);
        } finally {
            super.remove();
        }
    }
    @Override public String getName() { return "LightDome"; }
    @Override public String getAbilityType() { return UTILITY; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return center == null && player != null ? player.getLocation() : center; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", BloodTuning.Read_LightDome_Enabled); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.LightDome.isSneakAbility; }
    @Override public boolean consumesSustainedStamina() {
        if (fade == null) return false; // Registry prototypes skip field initialization.
        var policy = BloodGate.LightDome_consumesSustainedStamina;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> fade[1] == 0;
                case 2 -> player.isSneaking();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.LightDome.isHarmlessAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.LightDome.isExplosiveAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.LightDome.isIgniteAbility; }
    @Override public String getDescription() { return "Expand a dome of light that clears harmful effects from everyone inside. It shrinks after release."; }
    @Override public String getInstructions() { return "Hold sneak to expand and cleanse. Release sneak to dissolve."; }
}
