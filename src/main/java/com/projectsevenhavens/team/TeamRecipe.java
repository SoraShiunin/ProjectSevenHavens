package com.projectsevenhavens.team;

import java.util.function.Function;
import org.bukkit.entity.Player;

/** The two casts meeting in the world identify a recipe. Several recipes can share an opener. */
enum TeamRecipe {
    DragonDance("FireBlast", "AirSwipe", DragonDance::new, 12000,
            "Send out a twisting stream of fire for four seconds. Only the leading flame strikes.",
            "Sweep AirSwipe through a moving FireBlast. The AirSwipe player steers the flame by looking."),
    TidalFault("Shockwave", "WaterManipulation", TidalFault::new, 10000,
            "Run water down an earth fissure to erupt in a line of geysers.",
            "Send WaterManipulation through a Shockwave crest on level bendable ground. Geysers follow the wave outward."),
    MoltenSiege("EarthBlast", "FireBlast", MoltenSiege::new, 14000,
            "Heat a flying stone with fire and scatter molten fragments on impact.",
            "Hit a flying EarthBlast with FireBlast. Earth has five seconds to aim and punch to throw the molten boulder."),
    Cloudburst("WaterManipulation", "AirBlast", Cloudburst::new, 10000,
            "Lift the water into a cloud and steer a heavy downpour over opponents.",
            "Blow AirBlast through a moving WaterManipulation shot with eight clear blocks overhead. Air steers by looking and punches to release rain."),
    Eclipse("DarkBeam", "LightBeam", Eclipse::new, 12000,
            "Catch an incoming shot in a dark guard, then return its energy as a beam of light.",
            "Cross an active DarkBeam with LightBeam. Face the guard toward an incoming shot. Once the energy arrives, Light has three seconds to aim and punch to fire."),
    BreakingPoint("Catapult", "QuickStrike", BreakingPoint::new, 9000,
            "Launch a Chi blocker from a moving ridge of earth for a timed FlyingKick.",
            "QuickStrike the ground where Catapult launched while your partner is airborne. Face the launch direction and punch in midair to kick. FlyingKick must be ready."),
    Thunderstorm("Torrent", "Lightning", Thunderstorm::new, 15000,
            "Charge a raincloud and call down three strikes. Each strike marks its target before it falls.",
            "Leave eight clear blocks overhead and hit Torrent's ring or stream with Lightning. Lightning steers by looking between strikes."),
    CloudBending("WaterSpout", "AirSweep", CloudBending::new, 12000,
            "Steer a concealing cloud for up to six seconds.",
            "Sweep AirSweep through a WaterSpout column. Air guides the cloud by looking."),
    Slurry("Surge", "EarthBlast", Slurry::new, 12000,
            "Drive a wave of mud forward to slow and bury opponents.",
            "Strike a moving Surge wave with EarthBlast. Mud flows along the wave's course."),
    WaterSaw("WaterManipulation", "WaterManipulation", WaterSaw::new, 12000,
            "Only the teeth deal damage. Full water sources and natural ice last. Plants, snow and bent ice cost one draw per second.",
            "Cross two WaterManipulation streams within six blocks of a source both players can bend. Both hold Sneak for up to six seconds. The second player steers. The saw switches sources when one runs dry."),
    SiegePillar("RaiseEarth", "AirSlam", SiegePillar::new, 12000,
            "Hammer down a raised pillar to send a rupture through the ground.",
            "Land AirSlam on your partner's raised earth. The rupture travels outward on its own."),
    PalaceBreach("RaiseEarth", "RaiseEarth", PalaceBreach::new, 15000,
            "Ride an advancing wall that shoves enemies out of the way.",
            "Raise two touching ridges. Face the direction you want the wall to travel."),
    AirNation("Tornado", "Tornado", AirNation::new, 20000,
            "Pull airborne enemies down into a shared vortex. Up to three more airbenders can strengthen it.",
            "Overlap two Tornado funnels. Allies can send AirBlast into the vortex and hold Sneak to help."),
    CycloneShield("AirShield", "Tornado", CycloneShield::new, 16000,
            "Surround a safe center with wind that drives back opponents and projectiles.",
            "Bring a Tornado into the edge of AirShield. The hurricane stays where the shield formed."),
    Colossus("RaiseEarth", "EarthSmash", Colossus::new, 18000,
            "Topple a slab of raised terrain onto enemies in its path.",
            "Throw EarthSmash against a raised wall. Once it tips, the slab falls on its own."),
    BeifongAssault("MetalClips", "MetalClips", BeifongAssault::new, 14000,
            "Suspend an opponent between two metal cables for up to two seconds.",
            "Wrap the same opponent with MetalClips. Stay at least 90 degrees apart around them while holding Sneak. Solo requires two hits.");

    final String first, second, description, instructions;
    final Function<Player, CooperativeMove> create;
    final int cooldown;

    TeamRecipe(String first, String second, Function<Player, CooperativeMove> create, int cooldown,
               String description, String instructions) {
        this.first = first;
        this.second = second;
        this.create = create;
        this.cooldown = cooldown;
        this.description = description;
        this.instructions = instructions;
    }

    private static final TeamRecipe[] RECIPES = values();

    boolean sustained() {
        return switch (this) {
            case CloudBending, Slurry, WaterSaw, PalaceBreach, AirNation, CycloneShield, BeifongAssault -> true;
            default -> false;
        };
    }

    static final java.util.Map<String, java.util.List<TeamRecipe>> OPENERS = index(true), FINISHERS = index(false);
    private static java.util.Map<String, java.util.List<TeamRecipe>> index(boolean open) {
        return java.util.Arrays.stream(RECIPES).filter(r -> r != BeifongAssault)
                .collect(java.util.stream.Collectors.groupingBy(r -> open ? r.first : r.second));
    }
}
