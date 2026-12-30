package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.EffectTravel;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.earthbending.metal.Extraction;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.PermanentTerrain;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** A single permanent, journaled extraction. A charge never follows the cursor to another ore. */
public final class OrePull extends EarthAbility {
    private record Deposit(Material host, Material item, int count) {}

    private static final java.util.List<Material> ORES = java.util.List.of(
            Material.IRON_ORE, Material.DEEPSLATE_IRON_ORE, Material.GOLD_ORE, Material.DEEPSLATE_GOLD_ORE,
            Material.COPPER_ORE, Material.DEEPSLATE_COPPER_ORE, Material.COAL_ORE, Material.DEEPSLATE_COAL_ORE,
            Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE, Material.EMERALD_ORE, Material.DEEPSLATE_EMERALD_ORE,
            Material.LAPIS_ORE, Material.DEEPSLATE_LAPIS_ORE, Material.REDSTONE_ORE, Material.DEEPSLATE_REDSTONE_ORE,
            Material.NETHER_QUARTZ_ORE, Material.NETHER_GOLD_ORE);
    private static final Material[] HOSTS = {Material.STONE, Material.DEEPSLATE, Material.NETHERRACK};
    private static final Material[] DROPS = {Material.RAW_IRON, Material.RAW_GOLD, Material.RAW_COPPER, Material.COAL,
            Material.DIAMOND, Material.EMERALD, Material.LAPIS_LAZULI, Material.REDSTONE, Material.QUARTZ, Material.GOLD_NUGGET};

    private static Deposit deposit(Material ore) {
        int[] recipe = new int[2];
        int count = BloodRules.ore_deposit(ORES.indexOf(ore), recipe);
        return count == 0 ? null : new Deposit(HOSTS[recipe[0]], DROPS[recipe[1]], count);
    }

    private final boolean rich;
    private final MetalModel chip = new MetalModel(this, 1);
    private Block source;
    private BlockData original;
    private Deposit ore;
    private double range;
    private int charge;
    private int slot;
    private EffectTravel.Flight returning;

    public OrePull(Player player, boolean chargeUp) {
        super(player);
        rich = chargeUp;
        CastChecks.open(this, () -> {
            double[] setup = new double[1];
            charge = BloodRules.ore_charge(Wilds.number(this, "range", BloodTuning.Wilds_OrePull_Range),
                    Wilds.ticks(this, "charge", BloodTuning.Wilds_OrePull_Charge), setup);
            range = setup[0];
            slot = player.getInventory().getHeldItemSlot();
            source = BlockSource.aimed(player, range);
            var gate836 = BloodGate.OrePull_OrePull_gate1.observe(source == null);
            if (gate836.probe == 2) gate836 = gate836.observe(MetalSupply.ready(player));
            if (gate836.accept()) return;
            original = source.getBlockData();
            ore = deposit(original.getMaterial());
            var liveBranch358 = BloodGate.OrePull_open_branch1.observe(ore == null);
            if (liveBranch358.probe == 2) liveBranch358 = liveBranch358.observe(unchanged());
            if (liveBranch358.accept()) return;
            start(false);
            if (!CastChecks.active(this)) return;
            if (!unchanged()) { remove(); return; }
            if (!rich) {
                BlockSource.reserveMiningClick(player, source);
                draw();
            }
        });
    }

    private boolean unchanged() {
        var policy = BloodGate.OrePull_unchanged;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> source.getWorld() == player.getWorld();
                case 2 -> PermanentTerrain.available(this, source);
                case 3 -> source.equals(BlockSource.aimed(player, range));
                case 4 -> source.getBlockData().equals(original);
                case 5 -> TempBlock.ownsForEdit(source);
                case 6 -> player.getInventory().getHeldItemSlot() == slot;
                case 7 -> MetalSupply.ready(player);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean valid() {
        var decision500 = BloodGate.OrePull_valid_decision1.observe(CastChecks.active(this));
        if (decision500.probe == 2) decision500 = decision500.observe(bPlayer.canBend(this));
        if (decision500.probe == 3) decision500 = decision500.observe(BloodRules.ore_authorized(rich, returning != null, rich && returning == null && player.isSneaking()));
        if (decision500.probe == 4) decision500 = decision500.observe(unchanged());
        if (decision500.probe == 5) decision500 = decision500.observe(CastChecks.active(this));
        return decision500.accept();
    }

    private void draw() {
        Location eye = GeneralMethods.getBendingEye(player);
        Location start = com.projectsevenhavens.interaction.SourceExit.toward(this, source, eye, 0);
        if (start == null) { remove(); return; }
        returning = new EffectTravel.Flight(start, .9);
    }

    private void extract() {
        try {
            int units = BloodRules.rocks_reward(rich, getRunningTicks(), charge, ore.count());
            if (units == 0) return;
            ItemStack reward = new ItemStack(ore.item(), units);
            var edit = new PermanentTerrain.Cell(source, original, ore.host().createBlockData());
            if (!Extraction.pullOre(this, edit, reward, this::valid)) return;
            // Do this after the cancellable break probe so it cannot veto its own transaction.
            bPlayer.addCooldown(this);
            ChatUtil.castStarted(this);
            Location at = getLocation();
            if (!BlockSource.loaded(at)) return;
            at.getWorld().spawnParticle(Particle.BLOCK, at, 20, .3, .3, .3, 0, original);
            at.getWorld().spawnParticle(Particle.CRIT, at, 8, .3, .3, .3, .02);
            at.getWorld().playSound(at, Sound.BLOCK_STONE_BREAK, .7f, .8f);
        } finally {
            remove();
        }
    }

    @Override public void progress() {
        if (!valid()) { remove(); return; }
        double size = BloodRules.magma_ore(getRunningTicks(), charge, returning != null);
        if (size == -3) { remove(); return; }
        if (size == -2) {
            Location eye = GeneralMethods.getBendingEye(player);
            if (!returning.advance(this, eye)) { remove(); return; }
            Location point = returning.head();
            if (returning.arrived()) { extract(); return; }
            var direction = eye.toVector().subtract(point.toVector()).normalize();
            chip.piece(0, point, original.getMaterial(), direction, .15, .15, .15);
            point.getWorld().spawnParticle(Particle.CRIT, point, 2, .04, .04, .04, .002);
            return;
        }
        if (size == -1) { draw(); return; }
        if (size == 0) return;
        Location eye = GeneralMethods.getBendingEye(player);
        var hit = source.getBoundingBox().rayTrace(eye.toVector(), eye.getDirection(), range);
        var gate837 = BloodGate.OrePull_progress_gate1.observe(hit == null);
        if (gate837.probe == 2) gate837 = gate837.observe(hit.getHitBlockFace() == null);
        if (gate837.accept()) return;
        var normal = hit.getHitBlockFace().getDirection();
        Location point = hit.getHitPosition().toLocation(eye.getWorld()).add(normal.clone().multiply(size / 2));
        if (!CastChecks.permitted(this, point)) return;
        chip.piece(0, point, original.getMaterial(), normal, size, size, size);
        if (!isRemoved()) point.getWorld().spawnParticle(Particle.CRIT, point, 2, .09, .09, .09, .01);
    }

    @Override public void remove() {
        chip.close();
        super.remove();
    }

    @Override public String getName() { return "OrePull"; }
    @Override public Location getLocation() { return source == null ? null : source.getLocation().add(.5, .5, .5); }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.OrePull.getCooldown); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.OrePull.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.OrePull.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.OrePull.isHarmlessAbility; }
}
