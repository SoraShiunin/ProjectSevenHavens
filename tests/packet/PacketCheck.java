package checks;

import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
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
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.event.*;
import com.projectsevenhavens.board.BendingBoardManager;

/** Only observes actions arriving over the 26.3 protocol. No grants, binds or artificial events. */
public final class PacketCheck extends JavaPlugin implements Listener {
    private static final Set<String> WATCH = Set.of("AirBlast", "FireBlast", "Agility2", "Agility", "Float2", "SpiritStruck", "AirShield", "AirSuction", "AirStream", "Tornado", "Twister");
    @Override public void onEnable() {
        if (!"127.0.0.1".equals(Bukkit.getIp()) || Bukkit.getOnlineMode()) throw new IllegalStateException("loopback only");
        Bukkit.getPluginManager().registerEvents(this, this);
    }
    void note(String v){getLogger().info("PACKET_CHECK " + v);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void start(AbilityStartEvent e) {
        var a=e.getAbility();
        if (a.getPlayer()==null || !WATCH.contains(a.getName())) return;
        var p=a.getPlayer();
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
    public void use(PlayerInteractEvent e){note("INTERACT "+e.getPlayer().getName()+" "+e.getAction()+" "+e.getHand());}
    @EventHandler(priority=EventPriority.MONITOR)
    public void crouch(PlayerToggleSneakEvent e){note("SNEAK "+e.getPlayer().getName()+" "+e.isSneaking()+" canceled="+e.isCancelled());}
    @EventHandler(priority=EventPriority.MONITOR)
    public void melee(EntityDamageByEntityEvent e) {
        if(e.getDamager() instanceof Player p && e.getEntity() instanceof Player target)
            note("DAMAGE "+p.getName()+" "+target.getName()+" "+e.getCause()+" "+e.getFinalDamage()+" canceled="+e.isCancelled());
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
            note("STATE "+p.getName()+" slot="+(p.getInventory().getHeldItemSlot()+1)+" bind="+bp.getBoundAbilityName()
                    +" stamina="+Stamina.remaining(p)+" board="+(board.isPresent()&&board.get().isVisible())
                    +" elements="+bp.getElements().stream().map(t->t.getName()).collect(Collectors.joining(","))
                    +" active="+active+" health="+p.getHealth()+" pos="+p.getLocation().toVector()
                    +" rows="+boardText(p));
        }
        note("END STATE");
        return true;
    }
}
