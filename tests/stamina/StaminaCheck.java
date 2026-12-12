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
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.PermissibleBase;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.ServerOperator;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.configuration.ConfigManager;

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
        Class.forName("com.projectsevenhavens.ability.util.Stamina$State", true, Stamina.class.getClassLoader());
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

            config.set("Enabled", false);
            Stamina.tick();
            require(Stamina.spend(cast, false) && !Stamina.exhausted(operator.player), "disabled stamina admits casts");
            equal(40, Stamina.remaining(operator.player), "disabled stamina leaves full display balance");
        } finally {
            Stamina.clear();
            serverField.set(null, real);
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

        SyntheticPlayer(boolean op) {
            this.op = op;
            var data = new ItemStack(Material.DIRT).getItemMeta().getPersistentDataContainer();
            permissions = new PermissibleBase(new ServerOperator() {
                public boolean isOp() { return SyntheticPlayer.this.op; }
                public void setOp(boolean value) { SyntheticPlayer.this.op = value; }
            });
            player = (Player) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Player.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "getUniqueId" -> id;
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

    private static final class FireBlastCost extends CoreAbility {
        final Player caster;
        FireBlastCost(Player caster) { super(null); this.caster = caster; }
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
