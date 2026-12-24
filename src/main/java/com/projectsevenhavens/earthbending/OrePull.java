package com.projectsevenhavens.earthbending;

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

    private static Deposit deposit(Material ore) {
        Material rock = ore.name().startsWith("DEEPSLATE_") ? Material.DEEPSLATE : Material.STONE;
        return switch (ore) {
            case IRON_ORE, DEEPSLATE_IRON_ORE -> new Deposit(rock, Material.RAW_IRON, 1);
            case GOLD_ORE, DEEPSLATE_GOLD_ORE -> new Deposit(rock, Material.RAW_GOLD, 1);
            case COPPER_ORE, DEEPSLATE_COPPER_ORE -> new Deposit(rock, Material.RAW_COPPER, 1);
            case COAL_ORE, DEEPSLATE_COAL_ORE -> new Deposit(rock, Material.COAL, 1);
            case DIAMOND_ORE, DEEPSLATE_DIAMOND_ORE -> new Deposit(rock, Material.DIAMOND, 1);
            case EMERALD_ORE, DEEPSLATE_EMERALD_ORE -> new Deposit(rock, Material.EMERALD, 1);
            case LAPIS_ORE, DEEPSLATE_LAPIS_ORE -> new Deposit(rock, Material.LAPIS_LAZULI, 4);
            case REDSTONE_ORE, DEEPSLATE_REDSTONE_ORE -> new Deposit(rock, Material.REDSTONE, 4);
            case NETHER_QUARTZ_ORE -> new Deposit(Material.NETHERRACK, Material.QUARTZ, 1);
            case NETHER_GOLD_ORE -> new Deposit(Material.NETHERRACK, Material.GOLD_NUGGET, 6);
            default -> null;
        };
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
            range = Math.clamp(Wilds.number(this, "range", 4), 1, 24);
            charge = Math.clamp(Wilds.ticks(this, "charge", 40), 1, 240);
            slot = player.getInventory().getHeldItemSlot();
            source = BlockSource.aimed(player, range);
            if (source == null || !MetalSupply.ready(player)) return;
            original = source.getBlockData();
            ore = deposit(original.getMaterial());
            if (ore == null || !unchanged()) return;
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
        return source.getWorld() == player.getWorld() && PermanentTerrain.available(this, source)
                && source.equals(BlockSource.aimed(player, range)) && source.getBlockData().equals(original)
                && !TempBlock.ownsForEdit(source)
                && player.getInventory().getHeldItemSlot() == slot && MetalSupply.ready(player);
    }

    private boolean valid() {
        return CastChecks.active(this) && bPlayer.canBend(this) && (!rich || returning != null || player.isSneaking())
                && unchanged() && CastChecks.active(this);
    }

    private void draw() {
        Location eye = GeneralMethods.getBendingEye(player);
        Location start = com.projectsevenhavens.interaction.SourceExit.toward(this, source, eye, 0);
        if (start == null) { remove(); return; }
        returning = new EffectTravel.Flight(start, .9);
    }

    private void extract() {
        try {
            if (rich && getRunningTicks() < charge) return;
            ItemStack reward = new ItemStack(ore.item(), ore.count() * (rich ? 3 : 1));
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
        if (!valid() || getRunningTicks() > charge + 60) { remove(); return; }
        if (returning != null) {
            Location eye = GeneralMethods.getBendingEye(player);
            if (!returning.advance(this, eye)) { remove(); return; }
            Location point = returning.head();
            if (returning.arrived()) { extract(); return; }
            var direction = eye.toVector().subtract(point.toVector()).normalize();
            chip.piece(0, point, original.getMaterial(), direction, .15, .15, .15);
            point.getWorld().spawnParticle(Particle.CRIT, point, 2, .04, .04, .04, .002);
            return;
        }
        if (getRunningTicks() >= charge) { draw(); return; }
        if (getRunningTicks() % 2 != 0) return;
        Location eye = GeneralMethods.getBendingEye(player);
        var hit = source.getBoundingBox().rayTrace(eye.toVector(), eye.getDirection(), range);
        if (hit == null || hit.getHitBlockFace() == null) return;
        var normal = hit.getHitBlockFace().getDirection();
        double size = .07 + .13 * getRunningTicks() / charge;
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
    @Override public long getCooldown() { return Wilds.cooldown(this, 1000); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
}
