package checks;

import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.plugin.java.JavaPlugin;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirBlast;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.event.*;
import com.projectsevenhavens.earthbending.RaiseEarth;
import com.projectsevenhavens.waterbending.OctopusForm;
import com.projectsevenhavens.waterbending.Torrent;
import com.projectsevenhavens.waterbending.WaterManipulation;
import com.projectsevenhavens.waterbending.plant.PlantRegrowth;
import com.projectsevenhavens.board.BendingBoardManager;

/** Only observes actions arriving over the loopback connection. No grants, binds or artificial events. */
public final class PacketCheck extends JavaPlugin implements Listener {
    private static final Set<String> WATCH = Set.of("AirBlast", "FireBlast", "Agility2", "Agility", "Float2", "SpiritStruck", "AirShield", "AirSuction", "AirStream", "Tornado", "Twister",
            "RaiseEarth", "Torrent", "OctopusForm", "RapidPunch", "WaterManipulation");
    @Override public void onEnable() {
        if (!"127.0.0.1".equals(Bukkit.getIp()) || Bukkit.getOnlineMode()) throw new IllegalStateException("loopback only");
        Bukkit.getPluginManager().registerEvents(this, this);
    }
    void note(String v){getLogger().info("PACKET_CHECK " + v);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void start(AbilityStartEvent e) {
        var a=e.getAbility();
        // All plant claims are staged synchronously before the draw pays. Sampling
        // here avoids counting stamina regenerated between server ticks.
        if (a instanceof PlantRegrowth && gather != null && a.getPlayer() == gather.getPlayer()) {
            if (plants++ == 0) beforeDraw = Stamina.remaining(a.getPlayer());
        }
        if (a.getPlayer()==null || !WATCH.contains(a.getName())) return;
        var p=a.getPlayer();
        if (p.getName().equals("AuditOne") && (a instanceof Torrent || a instanceof OctopusForm)) {
            gather = (CoreAbility) a;
            plants = travelTicks = 0;
            lastStamina = Stamina.remaining(p);
        }
        if (a instanceof AirBlast gust && gust.getDirection().getX() > .99)
            note("TURN AirBlast east raw=" + p.getEyeLocation().getYaw()
                    + " aim=" + GeneralMethods.getBendingEye(p).getYaw());
        note("START "+p.getName()+" "+a.getName()+" "+a.getClass().getSimpleName()+" at "+Stamina.remaining(p));
        Bukkit.getScheduler().runTaskLater(this, ()->{
            if (!p.isOnline()) return;
            note("AFTER "+p.getName()+" "+a.getName()+" at "+Stamina.remaining(p)
                    +" active="+(a instanceof CoreAbility core && core.isStarted() && !core.isRemoved()));
        }, 2L);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void cooldown(PlayerCooldownChangeEvent e) {
        if(e.getPlayer()!=null)note("COOLDOWN "+e.getPlayer().getName()+" "+e.getAbility()+" "+e.getResult()+" "+e.getCooldown());
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void use(PlayerInteractEvent e) {
        var p = e.getPlayer();
        note("INTERACT "+p.getName()+" "+e.getAction()+" "+e.getHand());
        if (!CoreAbility.getAbilities(p, WaterManipulation.class).isEmpty()) {
            var target = p.getTargetBlockExact(25, org.bukkit.FluidCollisionMode.ALWAYS);
            note("WATER input yaw="+p.getLocation().getYaw()+" used="+GeneralMethods.getBendingEye(p).getYaw()
                    +" pitch="+p.getLocation().getPitch()+" nativeRay="
                    +(target == null ? "open" : target.getType()+"@"+target.getLocation().toVector()));
        }
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void crouch(PlayerToggleSneakEvent e){note("SNEAK "+e.getPlayer().getName()+" "+e.isSneaking()+" canceled="+e.isCancelled());}
    @EventHandler(priority=EventPriority.MONITOR)
    public void melee(EntityDamageByEntityEvent e) {
        if(e.getDamager() instanceof Player p && e.getEntity() instanceof Player target)
            note("DAMAGE "+p.getName()+" "+target.getName()+" "+e.getCause()+" "+e.getFinalDamage()+" canceled="+e.isCancelled());
    }
    private final Set<Integer> waterPair = new java.util.HashSet<>();
    private final Set<String> observed = new java.util.HashSet<>();
    private CoreAbility gather;
    private int plants, travelTicks;
    private double beforeDraw, lastStamina;

    private void observeGather(Block source, boolean selected, boolean moving, boolean building) {
        String move = gather.getName();
        if (source == null) {
            note("MISSING PLANT " + move);
            gather = null;
            return;
        }
        double remaining = Stamina.remaining(gather.getPlayer());
        if (building && !moving && !selected) {
            note("ARRIVED " + move + " ticks=" + travelTicks + " plants=" + plants
                    + " extracted=" + PlantRegrowth.extracted(gather, source)
                    + " debit=" + (beforeDraw - remaining));
            gather = null;
            return;
        }
        if (plants != 0 || remaining < lastStamina || building || gather.getBendingPlayer().isOnCooldown(move))
            note("EARLY " + move + " plants=" + plants + " debit=" + (lastStamina - remaining));
        lastStamina = remaining;
        if (selected && observed.add("selected " + move))
            note("SELECTED " + move + " " + source.getType() + "@" + source.getX() + "," + source.getY() + "," + source.getZ());
        if (moving) {
            travelTicks++;
            var head = gather.getLocation();
            if (head != null && head.getBlock().getType() == Material.WATER && observed.add("moving " + move))
                note("MOVING " + move + " water=" + head.toVector());
        }
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void observe(AbilityProgressEvent event) {
        var cast = event.getAbility();
        if (cast.getPlayer() == null || !cast.getPlayer().getName().equals("AuditOne")
                || observed.contains(cast.getName())) return;
        if (cast instanceof WaterManipulation) {
            var owner = cast.getPlayer();
            var shots = CoreAbility.getAbilities(owner, WaterManipulation.class);
            var active = shots.stream().filter(WaterManipulation::isProgressing).toList();
            var pending = shots.stream().filter(WaterManipulation::isPrepared).findFirst().orElse(null);
            if (pending != null && pending.getSourceBlock().equals(owner.getWorld().getBlockAt(20,119,6))
                    && pending.getSourceBlock().getType() == org.bukkit.Material.WATER) {
                if (active.isEmpty() && observed.add("initial")) note("WATER initial");
                if (active.size() == 1 && BendingPlayer.getBendingPlayer(owner).isOnCooldown(pending)
                        && observed.add("recalled")) note("WATER recalled");
            }
            // Trace the two turns themselves. A bounded number of progress events can
            // run out before the client receives the pair marker and sends its punch.
            if (observed.contains("redirect")) return;
            boolean pair = waterPair.isEmpty() && active.size() == 2 && shots.size() == 2
                    && active.stream().allMatch(shot -> !shot.isSettingUp() && shot.getTargetDirection().getZ() < -.7);
            if (pair) {
                for (var shot : active) waterPair.add(shot.getId());
                note("WATER pair");
            }
            if (waterPair.size() != 2) return;
            // A ready punch also launches a third shot. It cannot count as a redirect.
            boolean redirect = active.stream().filter(shot -> waterPair.contains(shot.getId())
                    && !shot.isSettingUp() && shot.getTargetDirection().getX() > .6).count() == 2;
            if (pair || redirect || (GeneralMethods.getBendingEye(owner).getDirection().getX() > .6
                    && observed.add("turned"))) {
                for (var shot : active) note("WATER trace yaw=" + owner.getLocation().getYaw()
                        + " head=" + shot.getId() + " pos=" + shot.getLocation().toVector()
                        + " dir=" + shot.getTargetDirection() + " setup=" + shot.isSettingUp());
            }
            if (redirect && observed.add("redirect")) note("WATER redirect");
            return;
        }
        if (cast == gather && cast instanceof Torrent t)
            observeGather(t.getSourceBlock(), t.isSourceSelected(), t.isSettingUp(), t.isForming() || t.isFormed());
        if (cast == gather && cast instanceof OctopusForm o)
            observeGather(o.getSourceBlock(), o.isSourceSelected(), o.isSettingUp(), o.isForming() || o.isFormed());
        boolean reached = cast instanceof RaiseEarth pillar && pillar.getLocation().getBlockY() == 127
                && pillar.getLocation().getBlock().getType() == org.bukkit.Material.GRASS_BLOCK
                || cast instanceof Torrent torrent && torrent.isFormed() && !torrent.getBlocks().isEmpty()
                || cast instanceof OctopusForm form && form.isFormed();
        if (reached && observed.add(cast.getName())) note("FORMED " + cast.getName());
    }

    private static String boardText(Player player) {
        var board = player.getScoreboard();
        var sidebar = board.getObjective(DisplaySlot.SIDEBAR);
        if (sidebar == null) return "";
        return board.getTeams().stream()
                .filter(team -> team.getEntries().stream().anyMatch(entry -> sidebar.getScore(entry).isScoreSet()))
                .map(team -> ChatColor.stripColor(team.getPrefix() + team.getSuffix()))
                .sorted().collect(Collectors.joining("|"));
    }

    @Override public boolean onCommand(CommandSender source,Command cmd,String label,String[] args){
        if (source!=Bukkit.getConsoleSender())return false;
        for(Player p:Bukkit.getOnlinePlayers()){
            var bp=BendingPlayer.getBendingPlayer(p);
            if(bp==null){note("loading "+p.getName());continue;}
            var board=BendingBoardManager.getBoard(p);
            var active=CoreAbility.getAbilitiesByInstances().stream().filter(a->a.getPlayer()==p && WATCH.contains(a.getName())).map(CoreAbility::getName).sorted().toList();
            var block = p.getTargetBlockExact(16, org.bukkit.FluidCollisionMode.ALWAYS);
            String aim = block == null ? "none" : block.getType()+"@"+block.getX()+","+block.getY()+","+block.getZ();
            note("STATE "+p.getName()+" slot="+(p.getInventory().getHeldItemSlot()+1)+" bind="+bp.getBoundAbilityName()
                    +" stamina="+Stamina.remaining(p)+" board="+(board.isPresent()&&board.get().isVisible())
                    +" plant="+bp.canPlantbend()+" elements="+bp.getElements().stream().map(t->t.getName()).collect(Collectors.joining(","))
                    +" active="+active+" health="+p.getHealth()+" pos="+p.getLocation().toVector()
                    +" aim="+aim+" rows="+boardText(p));
        }
        note("END STATE");
        return true;
    }
}
