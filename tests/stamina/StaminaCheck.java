package checks;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Server;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.permissions.PermissibleBase;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.ServerOperator;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.event.AbilityDamageEntityEvent;
import com.projectsevenhavens.firebending.FireBurst;
import com.projectsevenhavens.firebending.TrainingInputs;
import com.projectsevenhavens.firebending.passive.FieryCalm;
import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.wilds.Wilds;

public final class StaminaCheck extends JavaPlugin {
    private static final String BYPASS = "bending.stamina.bypass";

    @Override public void onEnable() {
        Bukkit.getScheduler().runTask(this, () -> {
            try {
                check();
                getLogger().info("STAMINA_REGRESSION PASS");
            } catch (Throwable failure) {
                getLogger().log(java.util.logging.Level.SEVERE, "STAMINA_REGRESSION FAIL", failure);
            } finally {
                Bukkit.shutdown();
            }
        });
    }

    private void check() throws Exception {
        Server real = Bukkit.getServer();
        // Spigot's bytecode processor casts Bukkit.getServer() to CraftServer during first load.
        // Initialize the stamina state and meter, FireBurst's parent check and the contact receiver created
        // by ContactFields' static initializer before substituting the synthetic online roster.
        ClassLoader plugin = Stamina.class.getClassLoader();
        Class.forName("com.projectsevenhavens.ability.util.Stamina$State", true, plugin);
        Class.forName("com.projectsevenhavens.ability.util.Stamina$Meter", true, plugin);
        Class.forName("com.projectsevenhavens.Element$MultiSubElement", true, plugin);
        Class.forName("com.projectsevenhavens.interaction.ContactFields", true, plugin);
        // Let Spigot convert the training helpers against the real CraftServer.
        Class.forName("com.projectsevenhavens.BendingPlayer$Query", false, plugin);
        Class.forName("com.projectsevenhavens.ability.CoreAbility$AttributeFrame", false, plugin);
        Class.forName("com.projectsevenhavens.wilds.Wilds$HitChecks", false, plugin);
        Field serverField = Bukkit.class.getDeclaredField("server");
        serverField.setAccessible(true);

        SyntheticPlayer operator = new SyntheticPlayer(true);
        SyntheticPlayer regular = new SyntheticPlayer(false);
        SyntheticPlayer bypass = new SyntheticPlayer(false);
        bypass.permissions.addAttachment(this, BYPASS, true);
        List<Player> online = List.of(operator.player, regular.player, bypass.player);
        Server isolated = (Server) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Server.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("getOnlinePlayers")) return online;
                    if (method.getName().equals("getPlayer") && args.length == 1 && args[0] instanceof UUID id) {
                        return online.stream().filter(player -> player.getUniqueId().equals(id)).findFirst().orElse(null);
                    }
                    try {
                        return method.invoke(real, args);
                    } catch (InvocationTargetException failure) {
                        throw failure.getCause();
                    }
                });

        serverField.set(null, isolated);
        try {
            equal(17.75, ConfigManager.getConfig().getDouble("Abilities.Air.AirBlast.Range"), "v2 migration preserves custom AirBlast range");
            equal(2, ConfigManager.getConfig().getInt("ConfigVersion.AbilityDefaults"), "main v2 migration marker");
            var upgraded = ConfigManager.getConfig();
            equal(1, upgraded.getInt("ConfigVersion.TerrainRecovery"), "terrain migration");
            equal(1, upgraded.getInt("ConfigVersion.EarthAttacks"), "earth attack migration");
            equal(.9, upgraded.getDouble("Abilities.Earth.Push.Speed"), "old stock Push");
            equal(1.1, upgraded.getDouble("Abilities.Earth.Pull.Speed"), "unchanged retrieval speed");
            equal(67, upgraded.getInt("Abilities.Earth.EarthSmash.Shoot.AnimationInterval"), "old stock throw");
            equal(1.37, upgraded.getDouble("Abilities.Earth.MetalClips.Shoot.Speed"), "custom projectile speed");
            equal(5, upgraded.getDouble("Abilities.Earth.EarthBlast.Speed"), "old stock stone speed");
            require(!upgraded.getBoolean("Abilities.Earth.EarthBlast.MatchWaterSpeed"), "stone still linked to water");
            equal(120000, upgraded.getLong("Abilities.Earth.RaiseEarth.Duration"), "stock pillar timer");
            equal(8642, upgraded.getLong("Abilities.Earth.Collapse.Duration"), "custom column timer");
            equal(120000, upgraded.getLong("Abilities.Water.Plantbending.RegrowTime"), "stock plant timer");
            equal(2, ConfigManager.avatarStateConfig.get().getInt("ConfigVersion.AbilityDefaults"), "AvatarState v2 migration marker");
            require(ConfigManager.getConfig().getStringList("Abilities.Air.Twister.Combination").equals(java.util.List.of("AirShield:SNEAK_DOWN", "AirShield:SNEAK_UP", "Tornado:SNEAK_DOWN", "Tornado:LEFT_CLICK"))
                    && ConfigManager.getConfig().getStringList("Abilities.Air.Twister.AlternateCombination").equals(java.util.List.of("AirShield:SNEAK_DOWN", "AirShield:SNEAK_UP", "Tornado:SNEAK_DOWN", "AirBlast:LEFT_CLICK")),
                    "restore a duplicate stock Twister finish");
            var config = ConfigManager.staminaConfig.get();
            equal(1, ConfigManager.getConfig().getInt("ConfigVersion.StaminaDefaults"), "stamina migration marker");
            equal(32, config.getDouble("Abilities.LightForm.Activation"), "update previous stock stamina");
            equal(7.5, config.getDouble("Abilities.LightForm.PerSecond"), "preserve customized upkeep");
            equal(0, config.getDouble("Abilities.SelfScale.Break"), "preserve a free action");
            equal(0.08, config.getDouble("Abilities.MetalClips.ControlTick"), "migrate fractional action costs");
            equal(20, config.getDouble("Abilities.EarthSmash.Throw"), "migrate throw cost");
            equal(44, config.getDouble("Abilities.CustomAction.Activation"), "preserve addon cost");
            equal(0, config.getDouble("Abilities.DarkTether.Activation"), "custom no-cost tether");
            equal(1.25, config.getDouble("Abilities.DarkTether.PerSecond"), "custom tether upkeep");
            equal(60, config.getDouble("Abilities.SpiritTether.Activation"), "populate missing tether costs");
            equal(4, config.getDouble("Abilities.PrimalDarkTether.PerSecond"), "populate primal upkeep");
            Permission permission = Bukkit.getPluginManager().getPermission(BYPASS);
            require(permission != null && !permission.getDefault().getValue(true), "registered bypass defaults false for OP");
            require(!operator.player.hasPermission(BYPASS), "ordinary OP does not inherit stamina bypass");
            require(!regular.player.hasPermission(BYPASS), "ordinary player has no stamina bypass");
            require(bypass.player.hasPermission(BYPASS), "explicit permission grants bypass");
            require(Stamina.enabled(), "packaged stamina enabled");
            equal(1000, Stamina.maximum(), "packaged maximum");
            fastLogout(config.getLong("RegenerationDelayTicks"), config.getLong("ExhaustionTicks"), 50);
            config.set("ShowBossBar", false);
            double packagedCost = config.getDouble("Abilities.FireBlast.Activation");
            require(packagedCost > 0, "configured FireBlast activation is positive");
            require(Stamina.spend(new FireBlastCost(operator.player), false), "OP charged cast allowed");
            equal(1000 - packagedCost, Stamina.remaining(operator.player), "OP packaged cast charge");
            require(Stamina.spend(new FireBlastCost(regular.player), false), "ordinary charged cast allowed");
            equal(1000 - packagedCost, Stamina.remaining(regular.player), "ordinary packaged cast charge");
            require(Stamina.spend(new FireBlastCost(bypass.player), false), "explicit bypass cast allowed");
            equal(1000, Stamina.remaining(bypass.player), "explicit bypass leaves stamina full");

            Stamina.clear();
            config.set("Maximum", 40);
            config.set("RegenerationPerSecond", 100);
            config.set("RegenerationDelayTicks", 3);
            config.set("ExhaustionTicks", 5);
            config.set("Abilities.FireBlast.Activation", 16);
            config.set("Abilities.FireBlast.PerSecond", 20);
            var cast = new FireBlastCost(operator.player);

            require(Stamina.spend(cast, false), "first cast passes");
            equal(24, Stamina.remaining(operator.player), "first cast spends 16 points");
            require(Stamina.spend(cast, true), "sustain passes");
            equal(23, Stamina.remaining(operator.player), "sustained tick spends one point");
            Stamina.tick();
            Stamina.tick();
            equal(23, Stamina.remaining(operator.player), "no regeneration before delay");
            Stamina.tick();
            equal(28, Stamina.remaining(operator.player), "regeneration resumes at delay deadline");
            operator.sprinting = true;
            Stamina.tick();
            equal(28, Stamina.remaining(operator.player), "sprinting suppresses regeneration");
            operator.sprinting = false;

            require(Stamina.spend(cast, false), "second cast with enough stamina passes");
            equal(12, Stamina.remaining(operator.player), "second cast spends 16 points");
            require(!Stamina.spend(cast, false), "insufficient stamina rejects cast");
            equal(0, Stamina.remaining(operator.player), "failed cast depletes remaining pool");
            require(Stamina.exhausted(operator.player), "OP enters exhaustion");
            require(!operator.flying && !operator.allowFlight, "survival exhaustion disables flight");
            require(operator.effects.stream().anyMatch(effect -> effect.getType().equals(PotionEffectType.SLOWNESS))
                    && operator.effects.stream().anyMatch(effect -> effect.getType().equals(PotionEffectType.MINING_FATIGUE)), "exhaustion adds native penalties");
            require(!operator.messages.isEmpty(), "exhaustion sends feedback");
            Stamina.leave(operator.player);
            equal(0, Stamina.remaining(operator.player), "rejoin restores persisted zero stamina");
            require(Stamina.exhausted(operator.player), "rejoin restores exhaustion");
            require(!Stamina.spend(cast, false), "exhaustion rejects cast");
            for (int i = 0; i < 4; i++) Stamina.tick();
            equal(0, Stamina.remaining(operator.player), "exhaustion prevents regeneration");
            Stamina.tick();
            require(!Stamina.exhausted(operator.player), "exhaustion expires");
            equal(5, Stamina.remaining(operator.player), "regeneration resumes at exhaustion deadline");
            for (int i = 0; i < 8; i++) Stamina.tick();
            equal(40, Stamina.remaining(operator.player), "regeneration caps at maximum");

            config.set("Abilities.FireBlast.Group", 2.5);
            require(Stamina.spendForAction(cast, "Group", 0), "empty group is free");
            require(Stamina.spendForAction(cast, "Group", 16), "exact payment accepted");
            equal(0, Stamina.remaining(operator.player), "group debit is exact");
            require(!Stamina.exhausted(operator.player), "exact payment completes");
            Stamina.tick();
            require(Stamina.exhausted(operator.player), "zero stamina exhausts next tick");
            for (int i = 0; i < 5; i++) Stamina.tick();
            equal(5, Stamina.remaining(operator.player), "exact payment exhaustion expires once");

            fastLogout(3, 5, 4);
            reconnect(operator);
            donation(operator.player, regular.player);
            double[] frame = new double[5];
            int tint = BloodRules.chain_meter(2147483648d, 4294967296d, 0, 0, false, -1, 0, 0, frame);
            require(tint == 1 && frame[1] == Integer.MAX_VALUE && frame[2] == Integer.MAX_VALUE
                    && frame[4] == 1, "oversized meter labels saturate while tint tracks half capacity");
            training(operator, regular);

            config.set("Enabled", false);
            Stamina.tick();
            require(Stamina.spend(cast, false) && !Stamina.exhausted(operator.player), "disabled stamina admits casts");
            equal(40, Stamina.remaining(operator.player), "disabled stamina leaves full display balance");
        } finally {
            serverField.set(null, real);
            Stamina.clear();
        }
    }

    private void fastLogout(long delay, long duration, long offlineTicks) {
        // Fixed wall times let a rejoin fall strictly between the ordinary
        // spend delay and the end of exhaustion without a real sleep.
        long clock = 100, now = 50_000, rejoin = now + offlineTicks * 50;
        long recovery = BloodRules.stamina_deadline(clock, now, clock + delay, false);
        long pending = BloodRules.stamina_pending_deadline(clock, now, 0, duration);
        require(recovery < rejoin && rejoin < pending && pending == now + (duration + 1) * 50,
                "fast logout spans the normal delay with exhaustion still owed (" + duration + " ticks)");
        long[] gates = new long[3];
        double[] pool = {BloodRules.stamina_restore(clock, rejoin, recovery, 0, pending, 0, 100, 1000, gates)};
        require(pool[0] == 0 && BloodRules.stamina_pending_deadline(clock, rejoin, gates[2], duration) == pending,
                "fast rejoin cannot earn early stamina or reset the pending deadline");
        int stage = BloodRules.fatigue_tick(clock + 1, delay, 1000, 100, 0, pool[0],
                false, false, -1, 1, 1, pool, gates);
        require(stage == BloodRules.FATIGUE_OP_EMPTY, "fast rejoin requests the unpaid penalty");
        long effects = BloodRules.fatigue_penalty(clock + 1, duration, pool, gates);
        require((effects >>> 20) == duration - offlineTicks && gates[0] == gates[1] && gates[2] == 0,
                "fast rejoin serves only the remaining " + (duration - offlineTicks) + " ticks");
        pool[0] = BloodRules.stamina_restore(clock, pending - 1, recovery, 0, pending, 0, 100, 1000, gates);
        stage = BloodRules.fatigue_tick(clock + 1, delay, 1000, 100, 0, pool[0],
                false, false, -1, 1, 1, pool, gates);
        require(stage == BloodRules.FATIGUE_OP_READY && gates[2] == 0,
                "pending penalty expiring on the first live tick goes straight to recovery");
        equal(5, BloodRules.stamina_restore(clock, pending + 50, recovery, 0, pending, 0, 100, 1000, gates),
                "offline recovery starts after the exact-depletion penalty");
    }

    private void reconnect(SyntheticPlayer subject) {
        Stamina.clear();
        Player player = subject.player;
        var cast = new FireBlastCost(player);
        var data = player.getPersistentDataContainer();
        var balance = new NamespacedKey("projectsevenhavens", "stamina_remaining");
        var recovery = new NamespacedKey("projectsevenhavens", "stamina_regeneration_at");
        var exhaustion = new NamespacedKey("projectsevenhavens", "stamina_exhaustion_ends");
        var pending = new NamespacedKey("projectsevenhavens", "stamina_pending_exhaustion_ends");
        var config = ConfigManager.staminaConfig.get();
        Object rate = config.get("RegenerationPerSecond");
        Object duration = config.get("ExhaustionTicks");
        try {
            config.set("ExhaustionTicks", 1200);
            require(Stamina.spendAmount(cast, 40), "spend final point just before disconnect");
            Stamina.leave(player);
            long resume = data.getOrDefault(recovery, PersistentDataType.LONG, 0L);
            require(Long.valueOf(0).equals(data.get(exhaustion, PersistentDataType.LONG))
                    && data.getOrDefault(pending, PersistentDataType.LONG, 0L) == resume + (1201 - 3) * 50L,
                    "logout records a pending penalty distinct from a served one");
            // Advance the synthetic player's ordinary deadline into the past.
            data.set(recovery, PersistentDataType.LONG, 1L);
            require(!Stamina.exhausted(player) && Stamina.remaining(player) == 0
                    && !data.has(pending, PersistentDataType.LONG), "pending penalty survives rejoin without early regeneration");
            int warnings = subject.messages.size(), effects = subject.effects.size();
            Stamina.tick();
            require(Stamina.exhausted(player) && subject.messages.size() == warnings + 1
                    && subject.effects.size() == effects + 2, "rejoin applies the pending penalty once");

            Stamina.clear();
            config.set("ExhaustionTicks", duration);
            require(!Stamina.spendAmount(cast, 41) && Stamina.exhausted(player), "start a five-tick penalty before sprinting");
            warnings = subject.messages.size();
            effects = subject.effects.size();
            subject.sprinting = true;
            for (int i = 0; i < 4; i++) Stamina.tick();
            subject.sprinting = false;
            Stamina.leave(player);
            long end = data.getOrDefault(exhaustion, PersistentDataType.LONG, 0L);
            require(end > 0 && data.getOrDefault(recovery, PersistentDataType.LONG, 0L) > end,
                    "sprint delays recovery beyond the active penalty");
            data.set(exhaustion, PersistentDataType.LONG, 1L);
            data.set(recovery, PersistentDataType.LONG, System.currentTimeMillis() + 60_000);
            Stamina.tick();
            require(!Stamina.exhausted(player) && Stamina.remaining(player) == 0
                    && subject.messages.size() == warnings && subject.effects.size() == effects,
                    "served exhaustion stays expired when rejoining before sprint recovery");
            Stamina.leave(player);
            require(data.getOrDefault(exhaustion, PersistentDataType.LONG, 0L) > 0,
                    "a second disconnect preserves the served penalty");
            config.set("RegenerationPerSecond", 0);
            data.set(recovery, PersistentDataType.LONG, 1L);
            data.set(exhaustion, PersistentDataType.LONG, 1L);
            Stamina.tick();
            require(!Stamina.exhausted(player) && Stamina.remaining(player) == 0
                    && subject.messages.size() == warnings, "zero regeneration cannot repeat a served penalty");
            config.set("RegenerationPerSecond", rate);
            Stamina.tick();
            equal(5, Stamina.remaining(player), "recovery resumes after served exhaustion");
            require(Stamina.spendAmount(cast, 5), "spend newly recovered points");
            Stamina.tick();
            require(Stamina.exhausted(player) && subject.messages.size() == warnings + 1,
                    "a fresh depletion can exhaust again");
        } finally {
            subject.sprinting = false;
            config.set("RegenerationPerSecond", rate);
            config.set("ExhaustionTicks", duration);
            data.remove(balance);
            data.remove(recovery);
            data.remove(exhaustion);
            data.remove(pending);
            Stamina.clear();
        }
    }

    private void donation(Player donor, Player recipient) {
        Stamina.clear();
        // Model the accepted opening cast without attaching a synthetic ability to the server's cast list.
        var opening = new FireBlastCost(donor, true);
        var receiver = new FireBlastCost(recipient);
        double[] receipt = new double[2];
        try {
            require(BloodRules.finalsymbiosis_donate(5, 80, 200, 0, receipt) == 1
                    && receipt[0] == 20 && receipt[1] == .0001, "EnergyTransfer opening offer and minimum gain");
            require(Stamina.spendAmount(opening, 8), "open donor recovery window");
            Stamina.tick();
            require(Stamina.spendAmount(receiver, .00005), "recipient missing less than the minimum gain");
            double before = Stamina.remaining(recipient);
            double gain = Stamina.transfer(donor, recipient, receipt[0], .8, 9, opening, receipt[1]);
            require(gain == 0 && BloodRules.halo_transfer_commit(gain, .8, 0, 200, receipt) < 0
                    && Stamina.remaining(donor) == 32 && Stamina.remaining(recipient) == before,
                    "rejected transfer pays neither activation nor donation");
            Stamina.tick();
            Stamina.tick();
            equal(37, Stamina.remaining(donor), "rejected transfer preserves the donor recovery deadline");
            double small = Stamina.transfer(donor, recipient, 1, .8, 9);
            require(small > 0 && small < .0001 && Stamina.remaining(recipient) == 40
                    && Stamina.remaining(donor) < 37, "ordinary transfer still accepts a small positive gain");

            Stamina.clear();
            require(Stamina.spendAmount(receiver, 20), "make room for a useful transfer");
            gain = Stamina.transfer(donor, recipient, receipt[0], .8, 9, opening, receipt[1]);
            require(gain == 12 && Stamina.remaining(donor) == 9 && Stamina.remaining(recipient) == 32,
                    "accepted transfer pays activation once and preserves the donor reserve");
            require(BloodRules.halo_transfer_commit(gain, .8, 0, 200, receipt) == 0 && receipt[0] == 15,
                    "EnergyTransfer records only the donated amount");
            require(Stamina.transfer(donor, recipient, 1, .8, 9) == 0 && Stamina.remaining(donor) == 9
                    && Stamina.remaining(recipient) == 32, "donor at reserve cannot give another point");
        } finally {
            Stamina.clear();
        }
    }

    private void training(SyntheticPlayer student, SyntheticPlayer partner) {
        Stamina.clear();
        Player player = student.player;
        var profile = new BendingPlayer(player);
        profile.getElements().addAll(List.of(Element.FIRE, Element.CHI));
        var grant = student.permissions.addAttachment(this);
        grant.setPermission("bending.fire.passive", true);
        grant.setPermission("bending.chi.passive", true);
        for (String name : List.of("FieryCalm", "FieryRage", "TrainedBody", "WeaponProspector", "KyoshiArts")) {
            require(CoreAbility.getAbility(name) instanceof com.projectsevenhavens.ability.PassiveAbility,
                    name + " registered passive");
            grant.setPermission("bending.ability." + name, true);
        }
        grant.setPermission("bending.fire.dayfactor", false);
        grant.setPermission("bending.ability.FireBurst", true);
        grant.setPermission("bending.ability.FireBlast", true);
        require(BendingPlayer.getPlayers().putIfAbsent(student.id, profile) == null, "isolated training profile");
        try {
            var cast = new FireBlastCost(player);
            student.health = 18;
            // Unbound: initialize the stock fields and exercise the real recalculation event without launching.
            var burst = new FireBurst(player);
            try {
                require(!burst.isStarted(), "no active burst during attribute check");
                long baseCharge = burst.getChargeTime(), baseCooldown = burst.getCooldown();
                require(baseCharge > 0 && baseCooldown > 0, "positive FireBurst timings");
                burst.recalculateAttributes();
                burst.recalculateAttributes();
                equal((long) (baseCharge * .8), burst.getChargeTime(), "FieryCalm native charge applies once");
                equal((long) (baseCooldown * .8), burst.getCooldown(), "FieryCalm native cooldown applies once");
                equal(48, FieryCalm.chargeTicks(burst, 60, 1, 200), "FieryCalm shortens tick windup");
                equal(48, Wilds.ticks(cast, "charge", 60), "FieryCalm shortens Wilds windup");
                student.health = 17.99;
                burst.recalculateAttributes();
                equal(baseCharge, burst.getChargeTime(), "FieryCalm threshold restores native charge");
                equal(60, FieryCalm.chargeTicks(burst, 60, 1, 200), "ordinary tick windup below 90 percent");
            } finally {
                burst.remove();
            }

            var hit = new AbilityDamageEntityEvent(player, new FireBlastCost(partner.player), 10, false);
            Bukkit.getPluginManager().callEvent(hit);
            equal(8, hit.getDamage(), "KyoshiArts mitigates one bending hit once");
            var recoil = new AbilityDamageEntityEvent(player, cast, 10, false);
            Bukkit.getPluginManager().callEvent(recoil);
            equal(10, recoil.getDamage(), "KyoshiArts excludes self damage");
            var listener = new TrainingInputs();
            for (Material item : List.of(Material.IRON_SWORD, Material.IRON_PICKAXE, Material.AIR)) {
                student.held = item;
                var strike = new EntityDamageByEntityEvent(player, partner.player, DamageCause.ENTITY_ATTACK,
                        DamageSource.builder(DamageType.PLAYER_ATTACK).build(), 10);
                listener.weaponHit(strike);
                equal(item == Material.IRON_SWORD ? 12 : 10, strike.getDamage(), "WeaponProspector " + item);
            }

            require(Stamina.spend(cast, false), "training debit");
            Stamina.tick();
            Stamina.tick();
            equal(24, Stamina.remaining(player), "TrainedBody respects the delay");
            Stamina.tick();
            equal(31.5, Stamina.remaining(player), "TrainedBody normal rate times 1.5");
            student.sprinting = true;
            Stamina.tick();
            equal(31.5, Stamina.remaining(player), "TrainedBody respects sprint");
            student.health = 4;
            require(Stamina.spend(cast, true), "low-health sustained cast");
            Stamina.tick();
            equal(33, Stamina.remaining(player), "FieryRage half rate during sprint and upkeep");
            student.sprinting = false;
            for (int i = 0; i < 3; i++) Stamina.tick();
            equal(40, Stamina.remaining(player), "low-health recovery respects cap");
            require(Stamina.spend(cast, false) && Stamina.spend(cast, false) && !Stamina.spend(cast, false),
                    "low-health exhaustion starts");
            Stamina.tick();
            equal(2.5, Stamina.remaining(player), "FieryRage restores during exhaustion");
            require(Stamina.exhausted(player) && !Stamina.spend(cast, true)
                    && !profile.canBendIgnoreBindsCooldowns(cast)
                    && !profile.canUsePassive(CoreAbility.getAbility("TrainedBody")),
                    "recovered points cannot bypass exhaustion");
            student.health = 4.01;
            Stamina.tick();
            equal(2.5, Stamina.remaining(player), "above 20 percent stops emergency recovery");
            student.health = 4;
            var denyRage = student.permissions.addAttachment(this, "bending.ability.FieryRage", false);
            try {
                Stamina.tick();
                equal(2.5, Stamina.remaining(player), "FieryRage permission enforced while exhausted");
            } finally {
                student.permissions.removeAttachment(denyRage);
            }
            Stamina.tick();
            require(Stamina.exhausted(player), "exhaustion remains through tick four");
            Stamina.tick();
            require(!Stamina.exhausted(player), "exhaustion expires at original deadline");
            equal(7.5, Stamina.remaining(player), "half rate replaces ordinary bonuses after expiry");
            profile.setIndividualPassive(CoreAbility.getAbility("FieryRage"), false);
            Stamina.tick();
            equal(15, Stamina.remaining(player), "disabling FieryRage restores TrainedBody");
        } finally {
            BendingPlayer.getPlayers().remove(student.id, profile);
            student.permissions.removeAttachment(grant);
            Stamina.clear();
        }
    }

    private void equal(double expected, double observed, String check) {
        require(Math.abs(expected - observed) < .001, check + " expected=" + expected + " actual=" + observed);
    }

    private void require(boolean passed, String check) {
        if (!passed) throw new AssertionError(check);
        getLogger().info("PASS " + check);
    }

    private final class SyntheticPlayer {
        final UUID id = UUID.randomUUID();
        final PermissibleBase permissions;
        final Player player;
        final List<PotionEffect> effects = new ArrayList<>();
        final List<String> messages = new ArrayList<>();
        boolean flying = true;
        boolean allowFlight = true;
        boolean sprinting;
        boolean op;
        double health = 20;
        Material held = Material.AIR;

        SyntheticPlayer(boolean op) {
            this.op = op;
            var data = new ItemStack(Material.DIRT).getItemMeta().getPersistentDataContainer();
            var spawn = Bukkit.getWorlds().getFirst().getSpawnLocation();
            spawn.getChunk(); // Physical hits require a loaded, unprotected target location.
            var maximum = Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AttributeInstance.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "getValue" -> 20d;
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
            var inventory = Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{PlayerInventory.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "getHeldItemSlot" -> 0;
                        case "getItemInMainHand" -> new ItemStack(held);
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
            permissions = new PermissibleBase(new ServerOperator() {
                public boolean isOp() { return SyntheticPlayer.this.op; }
                public void setOp(boolean value) { SyntheticPlayer.this.op = value; }
            });
            player = (Player) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Player.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "getUniqueId" -> id;
                        case "getWorld" -> spawn.getWorld();
                        case "getLocation" -> spawn.clone();
                        case "getHealth" -> health;
                        case "getAttribute" -> args[0] == Attribute.MAX_HEALTH ? maximum : null;
                        case "getInventory" -> inventory;
                        case "getScoreboard" -> Bukkit.getScoreboardManager().getMainScoreboard();
                        case "hasMetadata", "isInvulnerable" -> false;
                        case "canSee" -> true;
                        case "getName" -> op ? "SimulatedOp" : "SimulatedPlayer";
                        case "isOp" -> this.op;
                        case "getGameMode" -> GameMode.SURVIVAL;
                        case "isSprinting" -> sprinting;
                        case "isDead" -> false;
                        case "isOnline", "isValid" -> true;
                        case "getPersistentDataContainer" -> data;
                        case "hasPermission" -> args[0] instanceof Permission perm ? permissions.hasPermission(perm) : permissions.hasPermission((String) args[0]);
                        case "addPotionEffect" -> effects.add((PotionEffect) args[0]);
                        case "setFlying" -> { flying = (boolean) args[0]; yield null; }
                        case "setAllowFlight" -> { allowFlight = (boolean) args[0]; yield null; }
                        case "sendMessage" -> { messages.add((String) args[0]); yield null; }
                        case "hashCode" -> id.hashCode();
                        case "equals" -> proxy == args[0];
                        case "toString" -> "SyntheticPlayer[" + id + "]";
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
        }
    }

    private static final class FireBlastCost extends FireAbility {
        final Player caster;
        final boolean selected;
        FireBlastCost(Player caster) { this(caster, false); }
        FireBlastCost(Player caster, boolean selected) { super(null); this.caster = caster; this.selected = selected; }
        @Override public boolean isStarted() { return selected || super.isStarted(); }
        @Override public Player getPlayer() { return caster; }
        @Override public String getName() { return "FireBlast"; }
        @Override public Element getElement() { return Element.FIRE; }
        @Override public Location getLocation() { return null; }
        @Override public long getCooldown() { return 0; }
        @Override public boolean isSneakAbility() { return false; }
        @Override public boolean isHarmlessAbility() { return false; }
        @Override public boolean isIgniteAbility() { return false; }
        @Override public boolean isExplosiveAbility() { return false; }
        @Override public void progress() {}
    }
}
