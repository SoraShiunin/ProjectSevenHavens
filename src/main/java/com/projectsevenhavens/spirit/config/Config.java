package com.projectsevenhavens.spirit.config;

import org.bukkit.configuration.file.FileConfiguration;

import com.projectsevenhavens.configuration.ConfigManager;

import com.projectsevenhavens.spirit.SpiritModule;

public class Config {
    private static final String DEFAULTS_VERSION = "ConfigVersion.ReferenceDefaults";

    public Config() {
        this(true);
    }

    public Config(boolean save) {
        loadConfig(save);
    }

    private void loadConfig(boolean save) {
        FileConfiguration config = SpiritModule.getConfig();
        FileConfiguration language = ConfigManager.languageConfig.get();

        //Rank configuration
        language.addDefault("Chat.Prefixes.Spirit", "[Spirit]");
        language.addDefault("Chat.Prefixes.LightSpirit", "[LightSpirit]");
        language.addDefault("Chat.Prefixes.DarkSpirit", "[DarkSpirit]");
        language.addDefault("Chat.Prefixes.Primal", "[Primal]");

        //Descriptions & Instructions
        refreshStockHelp(config, "Language.Abilities.Spirit.Agility.Description", "This ability offers you 2 modes of mobility. The first being the ability to dash forward very quickly. The second being the ability to soar through the skies as if gravity is non-existant.", "Dash forward with a short speed boost, or soar in the direction you look. Switching slots ends this flight.");
        config.addDefault("Language.Abilities.Spirit.Agility.Instructions", "Left-Click: Dash ⏐ Hold shift: Soar");
        
        refreshStockHelp(config, "Language.Abilities.Spirit.Swap.Description", "Conjure a makeshift portal, which swaps places of creatures hit.", "Launch a portal to trade places with a creature. Both destinations must be safe and unprotected.");
        refreshStockHelp(config, "Language.Abilities.Spirit.Swap.Instructions", "Aim at a target and left-click to exchange positions.", "Punch once for a single portal. Sneak and punch to open a volley, then sneak and punch again for each remaining shot. Fire up to three within five seconds, at least six ticks apart.");
        
        refreshStockHelp(config, "Language.Abilities.Spirit.Vortex.Description", "Create a Gravity Well using energy that sends any being to the ground. This ability was used by the ancients to collect grapes from the giraffe palm trees", "Create a stationary gravity well that pushes nearby opponents downward. Releasing Sneak leaves the well in place.");
        refreshStockHelp(config, "Language.Abilities.Spirit.Vortex.Instructions", "Shift and Left-Click: Create Well", "Hold Sneak and punch to place the well.");
        
        refreshStockHelp(config, "Language.Abilities.Spirit.SpiritStruck.Description", "Temporarily disturb the targets spirit, stunning their body. The less HP you have, the less you can tinker with their energy and the more you are influenced by it. Deals extra damage to mobs.", "Briefly restrain and weaken an opponent. At two-thirds health or more the effects strengthen. Below half health you also suffer Slowness and Mining Fatigue. Mobs take extra direct damage.");
        refreshStockHelp(config, "Language.Abilities.Spirit.SpiritStruck.Instructions", "Punch someone", "Punch a nearby opponent.");
        
        refreshStockHelp(config, "Language.Abilities.Spirit.Calling.Description", "Tap into the energies of the world and use your body as a medium to open a rift, which will let spirits out that target anything else. This will cost you health. You may also sacrifice all your energy to create a more powerful Rift", "Spend health (four by default, leaving at least two) to open a rift and summon short-lived spirits. They pursue an eligible target together, attribute damage to you and drop no rewards.");
        refreshStockHelp(config, "Language.Abilities.Spirit.Calling.Description", "Sacrifice some health to open a rift and summon temporary vexes. Each vex seeks its own eligible targets.", "Spend health (four by default, leaving at least two) to open a rift and summon short-lived spirits. They pursue an eligible target together, attribute damage to you and drop no rewards.");
        refreshStockHelp(config, "Language.Abilities.Spirit.Calling.Description", "Spend health (four by default, leaving at least two) to open a rift and summon short-lived spirits. They pursue an eligible target together, attribute damage to you and drop no rewards.",
        		"Spend health to summon short-lived vexes that pursue a shared target. They can be defeated and drop no rewards. The cast costs four health by default and must leave at least two.");
        config.addDefault("Language.Abilities.Spirit.Calling.Instructions", "Calling: Hold Sneak + Left Click");
        
        refreshStockHelp(config, "Language.Abilities.Spirit.Paint.Description", "Create a small disruption in the energy in front of you. Leaving a temporary mark", "Draw a temporary trail of colored marks in the air or place a single mark.");
        refreshStockHelp(config, "Language.Abilities.Spirit.Paint.Instructions", "Paint: Left Click", "Hold sneak to draw where you aim, or left-click to place one mark. Sneak and left-click to clear your marks and pause drawing until you release sneak.");
        
        refreshStockHelp(config, "Language.Abilities.Primal.CallingRift.Description", "Unleash Terror by using your massive energy to open a rift that immediatly sucks in something into your world from another plane. You need High Health to use Dark Terror. Terrors will attack ANYTHING.", "Open a small or large rift at a health cost to summon temporary attackers. Summons seek eligible nearby targets; they do not attack indiscriminately.");
        refreshStockHelp(config, "Language.Abilities.Primal.CallingRift.Description", "Open a small or large rift at a health cost to summon temporary attackers. Summons seek eligible nearby targets; they do not attack indiscriminately.",
        		"Open a small or large rift at a health cost. The summoned Terrors can be defeated and seek eligible targets every second.");
        refreshStockHelp(config, "Language.Abilities.Primal.CallingRift.Instructions", "Left-click to summon a Terror. Tap sneak or left-click while sneaking to open the dark rift.", "Punch to summon a Terror. For a dark rift, tap sneak or punch while sneaking. The dark rift requires near-full health and leaves you with one health point.");
        
        refreshStockHelp(config, "Language.Abilities.Spirit.Exchange.Description", "Change different materials in your hand", "Turn plain iron ore into the same amount of gold ore, or trade 64 diamond ore for one nether star.");
        refreshStockHelp(config, "Language.Abilities.Spirit.Exchange.Instructions", "Exchange: Left Click", "Hold the ore in your main hand and punch in Survival or Adventure mode.");
        

        config.addDefault("Language.Abilities.Primal.SummonSheepOnABoatAndPiston.Description", "Unleash either terror or nurture those around you");
        config.addDefault("Language.Abilities.Primal.SummonSheepOnABoatAndPiston.Instructions", "Terror: Left-Click. Nurture: Hold Sneak");
        
        refreshStockHelp(config, "Language.Abilities.LightSpirit.LightAgility.Description", "Just like a Spirits Agility, except... the landing is much rougher and you can't really keep it as long.", "Dash where you aim, or steer while soaring with Resistance I. Release sneak to land.");
        config.addDefault("Language.Abilities.LightSpirit.LightAgility.Instructions", "Left-Click: Dash ⏐ Hold shift: Soar");
 
        config.addDefault("Language.Abilities.LightSpirit.LightShot.Description", "Spend health (8 by default, leaving at least 2) to launch a light orb. On impact or at maximum range, it grants Regeneration, Resistance, and Health Boost to exposed targets in the blast, including you if nearby.");
        config.addDefault("Language.Abilities.LightSpirit.LightShot.Instructions", "Hold Sneak, then punch to fire.");
        
        refreshStockHelp(config, "Language.Abilities.DarkSpirit.DarkAgility.Description", "You gave in to the earthly tethers, you are not as free but your Dash is strong", "Dash where you aim, including up or down. Hold sneak to steer in flight and release to land.");
        config.addDefault("Language.Abilities.DarkSpirit.DarkAgility.Instructions", "Left-Click: Dash ⏐ Hold shift: Soar");

        refreshStockHelp(config, "Language.Abilities.DarkSpirit.Berserker.Description", "Sacrifice your spirit in exchange of a massive power surge. You need atleast half health to activate this ability and you will lose most of it, power depends on life sacrificed.", "Sacrifice up to 75% of your current health for a brief outgoing damage surge. Start with at least half health and retain at least two health points. The more health you spend, the stronger the surge.");
        refreshStockHelp(config, "Language.Abilities.DarkSpirit.Berserker.Instructions", "Left-Click to Activate", "Left-click while bound to activate.");
        
        refreshStockHelp(config, "Language.Abilities.Spirit.Passive.SpiritualBody.Description", "Spirits do not have a physical form. As such, they are immune to all forms of kinetic damage like fall damage", "Reduces fall damage for spirits. It does not grant immunity to unrelated kinetic attacks.");
        refreshStockHelp(config, "Language.Abilities.Spirit.Passive.SpiritualBody.Instructions", "Spirits are passively immune to fall damage", "Passively reduces fall damage. The default setting prevents it entirely.");
        //Abilities.SpiritModule.LightSpirit.Passive.EphemerealBody.FallDamageModifier
        config.addDefault("Language.Abilities.DarkSpirit.Passive.EtherealBody.Description", "DarkSpirits are natural fighters and their bodies have adapted to take strong hits");
        refreshStockHelp(config, "Language.Abilities.DarkSpirit.Passive.EtherealBody.Instructions", "DarkSpirits are take reduced fall and attack damage", "Dark spirits take reduced fall and eligible melee damage.");
        
        config.addDefault("Language.Abilities.LightSpirit.Passive.EphemeralBody.Description", "LightSpirits naturally manipulate and restore their energy, their flow is highly tuned to the earthly tethers");
        refreshStockHelp(config, "Language.Abilities.LightSpirit.Passive.EphemeralBody.Instructions", "LightSpirits are take reduced fall and maguc damage", "Light spirits take reduced fall and magic damage.");
        
        config.addDefault("Language.Abilities.Spirit.Passive.EnergyVeil.Description", "Spirits naturally draw more energy to them and use it more efficiently.");
        config.addDefault("Language.Abilities.Spirit.Passive.EnergyVeil.Instructions", "Spirits gain a boosted amount of XP based on their current Health. The healthier you are, the more you get.");

        refreshStockHelp(config, "Language.Abilities.Spirit.Combo.Levitation.Description", "Spirits lack any earthly tethers which allow themselves to detach and enter the void, empty and become wind. Using this combo takes a toll on your essence and may weaken your mobility for a time.", "Fly within a limited radius. Losing too much health or leaving the allowed area ends the flight.");
        refreshStockHelp(config, "Language.Abilities.Spirit.Combo.Levitation.Instructions", "Agility (Left-click) > Agility (Hold shift) > Vanish (Left-click)", "");

        refreshStockHelp(config, "Language.Abilities.Spirit.Possess.Description", "Allows the spirit to possess the body of a human. Successful possession will slow the target and damage them, but if the target fights back, they can break possession and harm the possessor", "Send your spirit toward a living target. The target can fight back by punching and can break the link.");
        refreshStockHelp(config, "Language.Abilities.Spirit.Possess.Instructions", "Tap sneak and ram into a player/mob", "Hold sneak to prepare, release to project, then steer with your aim. Sneak again to cancel travel or end the link.");
        refreshStockHelp(config, "Language.Abilities.Spirit.Possess.Possessed", "&9** Possessed **", "&#FFB86B** Possessed **");
        refreshStockHelp(config, "Language.Abilities.Spirit.Possess.PossessionEnd", "&9** Possession Ended **", "&#7CE9B0** Possession Ended **");
        refreshStockHelp(config, "Language.Abilities.Spirit.Possess.PossessionBreak", "&9** Broken Possession **", "&#FF8989** Broken Possession **");
        refreshStockHelp(config, "Language.Abilities.Spirit.Possess.Durability", "&9Durability: {durability}", "&#B2BFD2Durability: {durability}");
        config.addDefault("Language.Abilities.Spirit.Possess.DurabilityChar", "\u2B1B");
        language.addDefault("Abilities.Spirit.Possess.DeathMessage", "{victim} succumbed to {attacker}'s {ability}");
        language.addDefault("Abilities.Spirit.PossessRecoil.DeathMessage", "{victim} failed to possess {attacker}");

        /*config.addDefault("Language.Abilities.Spirit.SpiritBlast.Description", "Release multiple blasts of spirit energy in quick succession that damages all enemies they come across");
        config.addDefault("Language.Abilities.Spirit.SpiritBlast.Instructions", "Left-Click (Multiple): Release Spirit Blast | Tap Sneak: Redirect");
        language.addDefault("Abilities.Spirit.SpiritBlast.DeathMessage", "{victim} was torn apart by {attacker}'s {ability}");
*/

        refreshStockHelp(config, "Language.Abilities.Spirit.Combo.Phase.Description", "This advanced combo allows a Spirit to dematerialize into a state where they can walk through walls and fly around a certain radius. They are able to do this because of their unqiue molecular makeup not seen in any other being!", "Fly briefly and move through thin walls with a clear exit. Sneak to end Phase.");
        refreshStockHelp(config, "Language.Abilities.Spirit.Combo.Phase.Instructions", "Vanish (Left-click 2x) > Possess (Left Click)", "");

        refreshStockHelp(config, "Language.Abilities.Spirit.Vanish.Description", "Spirits are often seen disappearing into thin air and then reappearing somewhere different. With this ability, you can harness that power as well! However, there is a certain duration you are able to vanish for an a radius of how far away from your original location you're allowed to get!", "Disappear and drift where you aim. Stay near your starting point. Low health shortens the final blink.");
        refreshStockHelp(config, "Language.Abilities.Spirit.Vanish.Instructions", "Hold shift: Disappear ⏐ Release shift: Reappear", "Hold sneak to charge and vanish. Release while aiming to blink along a clear path.");

        refreshStockHelp(config, "Language.Abilities.LightSpirit.Alleviate.Description", "The healing ability for LightSpirits, this allows you to heal yourself and others! When healing, whoever is being healed will be removed of ANY negative potion effects aswell as recieve regeneration for a period of time.", "Cleanse and regenerate yourself, or channel healing to a nearby creature. Healing another creature spends health; your own health cannot fall below two.");
        refreshStockHelp(config, "Language.Abilities.LightSpirit.Alleviate.Instructions", "Hold Shift while lookat at a target: Heal them ⏐ Hold Shift while looking away: Heal yourself.", "Hold sneak while facing a nearby creature to heal it. Aim away from creatures and hold sneak to heal yourself.");

        /*config.addDefault("Language.Abilities.LightSpirit.LightBlast.Description", "Shoot a radiating blast of light towards your opponent!");
        config.addDefault("Language.Abilities.LightSpirit.LightBlast.Instructions", "Left-click to shoot the blast ⏐ Tap-shift to select a target then left-click to shoot a different kind of blast.");
*/
        config.addDefault("Language.Abilities.LightSpirit.Combo.Rejuvenate.Description", "Leave a field that grants regeneration to peaceful targets and harms eligible monsters and dark spirits.");
        refreshStockHelp(config, "Language.Abilities.LightSpirit.Combo.Rejuvenate.Description", "After executing the combo sequence, you will mark the ground with positively charged spiritual energy for a duration of time. Entities can come to this location to heal themselves, but dark creatures must beware!", "Leave a field that grants regeneration to peaceful targets and harms eligible monsters and dark spirits.");
        refreshStockHelp(config, "Language.Abilities.LightSpirit.Combo.Rejuvenate.Instructions", "Alleviate (Left Click) > Alleviate (Left Click) > Alleviate (Sneak)", "");

        refreshStockHelp(config, "Language.Abilities.LightSpirit.Combo.RadiantCorruption.Description", "Effects similar to LuminousCorruption applied as an Area of Effect.", "Create an expanding radiant field that drains enemies' saturation and turns their regeneration, absorption, and health boost into Wither.");
        refreshStockHelp(config, "Language.Abilities.LightSpirit.Combo.RadiantCorruption.Instructions", "LuminousCorruption (Left Click) > LuminousCorruption (Left Click) > LuminousCorruption (Sneak)", "");

        refreshStockHelp(config, "Language.Abilities.LightSpirit.Orb.Description", "Plant an orb of positive energy on the ground which awaits for oncoming entities. If the orb detects something moving past it, it'll expand and harm anyone in its wake! More features to come...", "Charge an orb and place it where you aim. After warming up it bursts when an opponent approaches, damaging and disorienting nearby opponents.");
        refreshStockHelp(config, "Language.Abilities.LightSpirit.Orb.Description", "Plants an orb that detonates after an eligible target approaches, or when you trigger it yourself.", "Charge an orb and place it where you aim. After warming up it bursts when an opponent approaches, damaging and disorienting nearby opponents.");
        refreshStockHelp(config, "Language.Abilities.LightSpirit.Orb.Instructions", "Hold shift until you see particles. Release shift while looking at an area nearby on the ground to plant it there.", "Hold sneak to charge, then release while aiming to place the orb. It only detonates when an eligible opponent approaches after the warm-up.");
        refreshStockHelp(config, "Language.Abilities.LightSpirit.Orb.Instructions", "Hold sneak to charge, then release while aiming near suitable ground to plant. Sneak again with Orb selected to detonate it immediately, or wait for an eligible target to approach after its warm-up.", "Hold sneak to charge, then release while aiming to place the orb. It only detonates when an eligible opponent approaches after the warm-up.");

        refreshStockHelp(config, "Language.Abilities.DarkSpirit.Intoxicate.Description", "Sacrifice some of your energy to pour a bit of chaos into the souls of your nearby enemies by taking away their positive potion effects and adding negative ones. Then watch as it destroys them from the inside out! The great spirit Vaatu was known to have this influence over other unbalanced Spirits.", "Channel aimed pulses that strip buffs and afflict enemies with Wither, Hunger, Nausea, and Darkness. A successful pulse costs the caster health; misses do not.");
        refreshStockHelp(config, "Language.Abilities.DarkSpirit.Intoxicate.Description", "Channels harmful effects into an eligible target you lock onto. Free-aim projectile pulses are optional and off by default.", "Channel aimed pulses that strip buffs and afflict enemies with Wither, Hunger, Nausea, and Darkness. A successful pulse costs the caster health; misses do not.");
        refreshStockHelp(config, "Language.Abilities.DarkSpirit.Intoxicate.Instructions", "Hold sneak while aiming at an opponent to channel corruption. If free aim is enabled, start without a target to send pulses.", "Hold sneak while aiming to fire repeated pulses. Release sneak to stop.");

        refreshStockHelp(config, "Language.Abilities.Water.Corrupt.Description", "Corrupt an entity by converting them into a dark spirit. This ability is very powerful and can only be used on entities that are weakened. The entity will be converted into a dark spirit, during which they will be able to use dark spirit abilities.", "Transform an eligible weakened hostile creature or, if enabled, switch an eligible Light Spirit player to Dark. If no transformation applies, deal damage and slow surviving targets.");
        refreshStockHelp(config, "Language.Abilities.Water.Corrupt.Instructions", "Aim at a target, hold sneak to charge, then release.", "Aim at a target. Hold Sneak until Ready, keep the same slot and target in sight, then release.");
        refreshStockHelp(config, "Language.Abilities.Water.Corrupt.Description", "Transform an eligible weakened hostile creature or, if enabled, switch an eligible Light Spirit player to Dark. If no transformation applies, deal damage and slow surviving targets.",
                "Change a weakened Light Spirit to Dark and equip darkspiritcorrupt until death or logout. The player can use /b spirit keep. Converts eligible mobs. Otherwise, damages and slows the target.");

        refreshStockHelp(config, "Language.Abilities.Water.Purify.Description", "Purify an entity by converting them into a light spirit. This ability is very powerful and can only be used on entities that are weakened. The entity will be converted into a light spirit, during which they will be able to use light spirit abilities.", "Transform an eligible weakened hostile creature or, if enabled, switch an eligible Dark Spirit player to Light. If no transformation applies, grant Regeneration, Haste, and Speed to the target.");
        refreshStockHelp(config, "Language.Abilities.Water.Purify.Instructions", "Aim at a target, hold sneak to charge, then release.", "Aim at a target. Hold Sneak until Ready, keep the same slot and target in sight, then release.");
        refreshStockHelp(config, "Language.Abilities.Water.Purify.Description", "Transform an eligible weakened hostile creature or, if enabled, switch an eligible Dark Spirit player to Light. If no transformation applies, grant Regeneration, Haste, and Speed to the target.",
                "Change a weakened Dark Spirit to Light and equip lightspiritpurify until death or logout. The player can use /b spirit keep. Converts eligible mobs. Otherwise, grants Regeneration, Haste and Speed.");

        refreshStockHelp(config, "Language.Abilities.LightSpirit.Shelter.Description", "A very useful tactic when group battling, a light spirit can temporarily shield a friend or even a foe from incoming enemies. Additionally, they have the options to shield themselves!", "A moving barrier of light pushes and briefly levitates intruders, intercepts approaching arrows, and harms monsters.");
        refreshStockHelp(config, "Language.Abilities.LightSpirit.LightShot.Description", "At the cost of your livelihood. Send out energy to a location, exploding on contact with any being and giving positive effects to anything nearby", "Spend health (8 by default, leaving at least 2) to launch a light orb. On impact or at maximum range, it grants Regeneration, Resistance, and Health Boost to exposed targets in the blast, including you if nearby.");
        refreshStockHelp(config, "Language.Abilities.LightSpirit.LightShot.Instructions", "Aim and left-click to fire.", "Hold Sneak, then punch to fire.");
        refreshStockHelp(config, "Language.Abilities.LightSpirit.Shelter.Instructions", "Left click: Shield others ⏐ Hold shift: Shield yourself.", "Hold Sneak to shield yourself. Punch toward a creature to shield it directly. Punch another target after the retarget delay to move your shield.");

        /*config.addDefault("Language.Abilities.DarkSpirit.DarkBlast.Description", "A basic offensive ability for DarkSpirits. You have the choice of shooting a basic blast for dealing quick damage. Or you can select a target and shoot a slower, powerful, homing blast. The blasts can be dodged and obstructed so be strategic!");
        config.addDefault("Language.Abilities.DarkSpirit.DarkBlast.Instructions", "Left click: Quick blast ⏐ Tap-shift while looking at an entity: Select entity > Hold shift: Move the homing blast.");
*/
        refreshStockHelp(config, "Language.Abilities.DarkSpirit.Shackle.Description", "With this technique a DarkSpirit is able to temporarily trap an anyone dead in their tracks, even if you can't see them! Useful for a quick get away...", "Launch a dark projectile that can pass through cover. It briefly pins a struck target without stopping them from looking or bending.");
        refreshStockHelp(config, "Language.Abilities.DarkSpirit.Shackle.Instructions", "Left click", "Left-click to cast. Aim toward the target, even behind cover.");
        
        config.addDefault("Language.Abilities.DarkSpirit.Combo.Infest.Description", "Leave a dark field. Dark spirits gain strength, speed and protection, monsters gain resistance, and eligible other targets can take damage.");
        refreshStockHelp(config, "Language.Abilities.DarkSpirit.Combo.Infest.Description", "After executing the combo sequence, you will mark the ground with negatively charged spiritual energy for a duration of time. Monsters can come to this location for strength, but any other entities must beware!", "Leave a dark field. Dark spirits gain strength, speed and protection, monsters gain resistance, and eligible other targets can take damage.");
        refreshStockHelp(config, "Language.Abilities.DarkSpirit.Combo.Infest.Instructions", "Intoxicate (Left Click) > Intoxicate (Left Click) > Intoxicate (Sneak)", "");

        config.addDefault("Language.Abilities.DarkSpirit.Strike.Description", "The most basic ability of an aggressive, unbalanced Spirit is to rush towards their enemy and try to bite them in 1 swift motion. When you activate this ability, you'll see your target zone. If your target zone gets in range of another entity, you'll be rushed over to them an deal damage.");
        config.addDefault("Language.Abilities.DarkSpirit.Strike.Instructions", "Left-Click to trigger target spectacle");
        config.addDefault("Language.Errors.ChooseSpirit", "You cannot choose the Spirit element on its own! Please select a Dark or Light Spirit instead!");

        //Ability configuration
        config.addDefault("Abilities.Spirits.Neutral.Agility.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.Agility.Dash.Cooldown", 2000);
        config.addDefault("Abilities.Spirits.Neutral.Agility.Dash.Distance", 2);
        config.addDefault("Abilities.Spirits.Neutral.Agility.Soar.Cooldown", 500);
        config.addDefault("Abilities.Spirits.Neutral.Agility.Soar.Duration", 20000);
        config.addDefault("Abilities.Spirits.Neutral.Agility.Soar.Speed", 0.8);

        config.addDefault("Abilities.Spirits.Neutral.SpiritStruck.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.SpiritStruck.Cooldown", 3900);
        config.addDefault("Abilities.Spirits.Neutral.SpiritStruck.Duration", 1200);
        config.addDefault("Abilities.Spirits.Neutral.SpiritStruck.MobDamage", 12);
        config.addDefault("Abilities.Spirits.Neutral.SpiritStruck.Range", 3.0);
        config.addDefault("Abilities.Spirits.Neutral.SpiritStruck.EffectDurationTicks", 100);
        
        config.addDefault("Abilities.Spirits.Neutral.Calling.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.Calling.Cooldown", 100);
        referenceDefault(config, "Abilities.Spirits.Neutral.Calling.Duration", 8000, 16000, 2);
        config.addDefault("Abilities.Spirits.Neutral.Calling.PortalChargeTicks", 15);
        config.addDefault("Abilities.Spirits.Neutral.Calling.Amount", 3);
        config.addDefault("Abilities.Spirits.Neutral.Calling.SelfDamage", 4);
        config.addDefault("Abilities.Spirits.Neutral.Calling.SpiritDamage", 0);
        config.addDefault("Abilities.Spirits.Neutral.Calling.AttackRadius", 22);
        referenceDefault(config, "Abilities.Spirits.Neutral.Calling.AttackYRadius", 9, 22, 2);
        
        refreshStockHelp(config, "Language.Abilities.Primal.CallingRift2.Description", "Spend health to open a short-lived primal rift. Its terror attacks eligible targets through your bending. A large rift requires at least three quarters of your maximum health.",
        		"Spend health to summon a Wither with a small rift or a Warden with a large rift. They pursue eligible targets and can be defeated. A large rift requires at least three quarters of your maximum health.");
        config.addDefault("Language.Abilities.Primal.CallingRift2.Instructions", "Punch for a small rift. Start sneaking for the large rift. Either cast must leave at least two health.");
        refreshStockHelp(config, "Language.Abilities.Primal.Combo.PrimalLink.Description", "Follow a companion in spirit form and temporarily awaken their permitted basic bending and Avatar moves. You remain vulnerable and cannot attack while linked.",
        		"Follow a companion as a spectator and temporarily awaken their permitted basic bending and Avatar moves. You cannot attack, bend or travel independently while linked.");
        refreshStockHelp(config, "Language.Abilities.Primal.Combo.PrimalLink.Instructions", "Connect SpiritTether, LightTether, and DarkTether to the same nearby companion. Switch away from those binds to follow; sneak to leave.", "Link SpiritTether, LightTether and DarkTether to one player. Switch away to follow immediately or wait out the combo window. Either player can sneak to leave.");
        refreshStockHelp(config, "Language.Abilities.Primal.Combo.PrimalLink.Instructions", "Link SpiritTether, LightTether and DarkTether to one player. Switch away to follow immediately or wait out the combo window. Either player can sneak to leave.",
        		"Charge SpiritTether, LightTether and DarkTether on one nearby player. Follow begins automatically. Either player can sneak to leave.");
        config.addDefault("Language.Abilities.Primal.Combo.PrimalLink2.Description", "Merge as a passenger with a consenting companion. They temporarily gain access to permitted Primal and Avatar moves; you cannot attack or bend.");
        refreshStockHelp(config, "Language.Abilities.Primal.Combo.PrimalLink2.Instructions", "Connect all three tethers to the same companion, then punch on SpiritTether, LightTether, and DarkTether in order. The companion right-clicks you to accept. Either can sneak to leave.", "Link all three tethers to one player within four blocks. Punch on SpiritTether, LightTether, then DarkTether before automatic follow begins. Both release sneak. The companion right-clicks you to accept. Either can sneak to leave.");
        config.addDefault("Abilities.Spirits.Primal.PrimalLink.Enabled", true);
        config.addDefault("Abilities.Spirits.Primal.PrimalLink.DurationTicks", 18000);
        config.addDefault("Abilities.Spirits.Primal.PrimalLink2.Enabled", true);
        config.addDefault("Abilities.Spirits.Primal.PrimalLink2.DurationTicks", 18000);
        config.addDefault("Abilities.Spirits.Primal.PrimalLink2.Cooldown", 5000);
        config.addDefault("Abilities.Spirits.Primal.PrimalLink2.ConsentTicks", 200);
        config.addDefault("Abilities.Spirits.Primal.CallingRift2.Enabled", true);
        config.addDefault("Abilities.Spirits.Primal.CallingRift2.Cooldown", 100);
        config.addDefault("Abilities.Spirits.Primal.CallingRift2.DurationTicks", 320);
        config.addDefault("Abilities.Spirits.Primal.CallingRift2.PortalChargeTicks", 0);
        config.addDefault("Abilities.Spirits.Primal.CallingRift2.Range", 22.0);
        config.addDefault("Abilities.Spirits.Primal.CallingRift2.HealthCost", 10.0);
        // -1 follows the approved Wither hit. After this one-time migration, 4 means exactly four.
        referenceDefault(config, "Abilities.Spirits.Primal.CallingRift2.SmallDamage", 4.0, -1.0, 3);
        config.addDefault("Abilities.Spirits.Primal.CallingRift2.LargeDamage", 8.0);
        config.addDefault("Abilities.Spirits.Primal.CallingRift.Enabled", true);
        config.addDefault("Abilities.Spirits.Primal.CallingRift.Cooldown", 100);
        config.addDefault("Abilities.Spirits.Primal.CallingRift.Duration", 16000);
        config.addDefault("Abilities.Spirits.Primal.CallingRift.Amount", 1);
        config.addDefault("Abilities.Spirits.Primal.CallingRift.SpiritDamage", 0);
        config.addDefault("Abilities.Spirits.Primal.CallingRift.SelfDamage", 10);
        config.addDefault("Abilities.Spirits.Primal.CallingRift.AttackRadius", 22);
        config.addDefault("Abilities.Spirits.Primal.CallingRift.AttackYRadius", 9);

        config.addDefault("Abilities.Spirits.DarkSpirit.PredatorStance.Enabled", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.PredatorStance.Cooldown", 2000);
        config.addDefault("Abilities.Spirits.DarkSpirit.PredatorStance.FeedIntervalTicks", 20);
        config.addDefault("Abilities.Spirits.DarkSpirit.PredatorStance.Hunger", 1);
        config.addDefault("Abilities.Spirits.DarkSpirit.HuntStance.Enabled", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.HuntStance.Cooldown", 2000);
        config.addDefault("Abilities.Spirits.DarkSpirit.HuntStance.PhysicalMultiplier", 1.4);
        config.addDefault("Abilities.Spirits.DarkSpirit.HuntStance.StaminaCostMultiplier", 3.0);
        config.addDefault("Abilities.Spirits.DarkSpirit.HuntStance.StaminaRegenerationMultiplier", 0.0);
        config.addDefault("Language.Abilities.LightSpirit.LightForm.Description", "Four fragments of light orbit your spirit. Assign them to heal, protect, hinder, float, or launch a traveling gift of light. Returning fragments cannot be reassigned yet.");
        config.addDefault("Language.Abilities.LightSpirit.LightForm.Instructions", "Punch to enter. Slots: 1 Shower, 2 Armor, 3 Attack, 4 Hover, 5 Float, 6 Shoot, 7 Exit. Punch to toggle the selected mode or launch one shot.");
        config.addDefault("Abilities.Spirits.LightSpirit.LightForm.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.LightForm.Cooldown", 2000);
        config.addDefault("Abilities.Spirits.LightSpirit.LightForm.ReturnTicks", 50);
        config.addDefault("Abilities.Spirits.LightSpirit.LightForm.ShowerRadius", 4.0);
        config.addDefault("Abilities.Spirits.LightSpirit.LightForm.AttackRange", 8.0);
        config.addDefault("Abilities.Spirits.LightSpirit.LightForm.AttackRecoveryTicks", 100);
        config.addDefault("Abilities.Spirits.LightSpirit.LightForm.ShotRange", 16.0);
        config.addDefault("Abilities.Spirits.LightSpirit.LightForm.ShotSpeed", 0.55);
        config.addDefault("Abilities.Spirits.LightSpirit.LightForm.FloatHeight", 16.0);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.ChargeTicks", 40);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.ShareRadius", 1.5);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.DurationTicks", 280);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.Cooldown", 21000);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.DarkField", true);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.EffectLevel", 3);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.ResistanceLevel", 2);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.CompanionLevelCap", 3);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.DamageMultiplier", 1.25);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.CompanionDamageStep", 0.15);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.CompanionDamageCap", 0.75);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.FieldRadius", 4.0);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.Repel", 0.3);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.Damage", 3.0);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Overtake.Enabled", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Overtake.Range", 16.0);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Overtake.SelectionRange", 12.0);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Overtake.TargetRange", 16.0);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Overtake.Duration", 0);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Overtake.Cooldown", 5000);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.Cooldown", 10000);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.ChargeTime", 1500);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.WaitDuration", 6000);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.AbsorptionHealthRatio", 0.325);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.HealthBoostDuration", 600);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.HealthBoostPower", 9);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.RegenerationDuration", 50);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.RegenerationPower", 5);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.WishDuration", 600);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.Healing", 4.0);
        config.addDefault("Abilities.Spirits.Neutral.EnergyScreech.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.EnergyScreech.Range", 8.0);
        config.addDefault("Abilities.Spirits.Neutral.EnergyScreech.ConeAngle", 30.0);
        config.addDefault("Abilities.Spirits.Neutral.EnergyScreech.Damage", 1.0);
        config.addDefault("Abilities.Spirits.Neutral.EnergyScreech.Experience", 1);
        config.addDefault("Abilities.Spirits.Neutral.EnergyScreech.PulseTicks", 20);
        config.addDefault("Abilities.Spirits.Neutral.EnergyScreech.Cooldown", 2000);
        config.addDefault("Abilities.Spirits.LightSpirit.Lumen.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Lumen.Cooldown", 2500);
        config.addDefault("Abilities.Spirits.LightSpirit.Lumen.Range", 3.0);
        config.addDefault("Abilities.Spirits.LightSpirit.Lumen.MobDamage", 10.0);
        config.addDefault("Abilities.Spirits.LightSpirit.Lumen.PlayerDamage", 3.0);
        config.addDefault("Abilities.Spirits.LightSpirit.Lumen.SaturationMultiplier", 0.5);
        config.addDefault("Abilities.Spirits.Neutral.MomentumExchange.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.MomentumExchange.Range", 10.0);
        config.addDefault("Abilities.Spirits.Neutral.MomentumExchange.MaximumSpeed", 0.9);
        config.addDefault("Abilities.Spirits.Neutral.MomentumExchange.MaximumVertical", 0.5);
        config.addDefault("Abilities.Spirits.Neutral.MomentumExchange.SelectionTimeoutTicks", 160);
        config.addDefault("Abilities.Spirits.Neutral.MomentumExchange.Cooldown", 6000);
        config.addDefault("Abilities.Spirits.Neutral.Scale.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.Scale.Cooldown", 250);
        config.addDefault("Abilities.Spirits.Neutral.Scale.Range", 8);
        config.addDefault("Abilities.Spirits.Neutral.Scale.Step", .1);
        config.addDefault("Abilities.Spirits.Neutral.Scale.HealthCost", 1);
        config.addDefault("Abilities.Spirits.Neutral.Scale.FoodCost", 1);
        config.addDefault("Language.Abilities.Spirit.Scale.Description", "Permanently grow or shrink ordinary mobs between half and double size. Each step costs one health and one food point by default.");
        config.addDefault("Language.Abilities.Spirit.Scale.Instructions", "Punch an ordinary mob to grow it. Hold Sneak and punch to shrink it. Players, bosses and NPCs cannot be resized.");
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.GrowthTicks", 120);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.ShrinkTicks", 60);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.JumpVelocity", 1.6);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.JumpCooldown", 8000);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.ImpactRadius", 4);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.ImpactDamage", 5);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.BreakWindupTicks", 12);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.BreakRange", 6);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.BreakDamage", 6);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.BreakCooldown", 6000);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.BeamChargeTicks", 20);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.BeamDurationTicks", 40);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.BeamRange", 20);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.BeamDamage", 1);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.BeamCooldown", 120000);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.Cooldown", 2000);
        config.addDefault("Language.Abilities.Spirit.SelfScale.Description", "Become a giant or a tiny, harmless wanderer. At full size use Jump, Break or Synergize; stored growth powers EnergyRelease.");
        config.addDefault("Language.Abilities.Spirit.SelfScale.Instructions", "Punch to enter. Slots: 1 Huge, 2 Jump, 3 Break, 4 Synergize, 5 EnergyRelease, 6 Tiny, 7 Exit. Huge and Tiny act on selection. Hold Sneak for EnergyRelease; punch to use Jump, Break, Synergize or Exit.");
        config.addDefault("Abilities.Spirits.Neutral.Agility2.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.Agility2.SoarDurationTicks", 400);
        config.addDefault("Abilities.Spirits.Neutral.Agility2.DashSpeed", 2);
        config.addDefault("Abilities.Spirits.Neutral.Agility2.SoarSpeed", .8);
        config.addDefault("Abilities.Spirits.Neutral.Agility2.DashCooldown", 2000);
        config.addDefault("Abilities.Spirits.Neutral.Agility2.SoarCooldown", 500);
        config.addDefault("Language.Abilities.Spirit.Agility2.Description", "Dash along your aim or steer a sustained flight. Dash and flight recover separately.");
        config.addDefault("Language.Abilities.Spirit.Agility2.Instructions", "Left-click to dash. Hold sneak to soar and release sneak to stop.");
        config.addDefault("Abilities.Spirits.Neutral.Float2.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.Float2.DurationTicks", 90);
        config.addDefault("Abilities.Spirits.Neutral.Float2.Amplifier", 1);
        config.addDefault("Abilities.Spirits.Neutral.Float2.Cooldown", 500);
        config.addDefault("Abilities.Spirits.DarkSpirit.MaliceStance.Enabled", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.MaliceStance.Range", 16.0);
        config.addDefault("Abilities.Spirits.DarkSpirit.MaliceStance.Cooldown", 0);
        config.addDefault("Abilities.Spirits.DarkSpirit.Echoes.Enabled", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.Echoes.ChargeTime", 3000);
        config.addDefault("Abilities.Spirits.DarkSpirit.Echoes.Cooldown", 8000);
        config.addDefault("Abilities.Spirits.DarkSpirit.Echoes.Range", 10.0);
        config.addDefault("Abilities.Spirits.DarkSpirit.Echoes.DarknessTicks", 200);
        config.addDefault("Abilities.Spirits.DarkSpirit.Sap.Enabled", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.Sap.Radius", 3.0);
        config.addDefault("Abilities.Spirits.DarkSpirit.Sap.GrowthTicks", 80);
        config.addDefault("Abilities.Spirits.DarkSpirit.Sap.DamagePerSecond", 2.0);
        config.addDefault("Abilities.Spirits.DarkSpirit.Sap.HungerIntervalTicks", 40);
        config.addDefault("Abilities.Spirits.DarkSpirit.Sap.Cooldown", 3000);
        config.addDefault("Abilities.Spirits.LightSpirit.LightDome.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.LightDome.Radius", 9.0);
        config.addDefault("Abilities.Spirits.LightSpirit.LightDome.GrowthTicks", 60);
        config.addDefault("Abilities.Spirits.LightSpirit.LightDome.Cooldown", 4000);
        config.addDefault("Language.Abilities.LightSpirit.EnergyTransfer.Description", "Donate stamina to a player in sight. The transfer loses some energy and leaves you a reserve.");
        config.addDefault("Language.Abilities.LightSpirit.EnergyTransfer.Instructions", "Aim at a player and hold sneak. Release sneak, change slots or break line of sight to stop.");
        config.addDefault("Abilities.Spirits.LightSpirit.EnergyTransfer.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.EnergyTransfer.Range", 8.0);
        config.addDefault("Abilities.Spirits.LightSpirit.EnergyTransfer.TransferPerSecond", 80.0);
        config.addDefault("Abilities.Spirits.LightSpirit.EnergyTransfer.Efficiency", 0.8);
        config.addDefault("Abilities.Spirits.LightSpirit.EnergyTransfer.Reserve", 50.0);
        config.addDefault("Abilities.Spirits.LightSpirit.EnergyTransfer.MaximumDonation", 200.0);
        config.addDefault("Abilities.Spirits.LightSpirit.EnergyTransfer.Cooldown", 5000);
        config.addDefault("Abilities.Spirits.Neutral.SpiritTether.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.SpiritTether.Range", config.getDouble("Abilities.Spirits.Spirit.SpiritTether.Range", 16.0));
        config.addDefault("Abilities.Spirits.Neutral.SpiritTether.ChargeTime", 1500);
        config.addDefault("Abilities.Spirits.Neutral.SpiritTether.Cooldown", 500);
        config.addDefault("Abilities.Spirits.LightSpirit.LightTether.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.LightTether.Range", 16.0);
        config.addDefault("Abilities.Spirits.LightSpirit.LightTether.ChargeTime", 1500);
        config.addDefault("Abilities.Spirits.LightSpirit.LightTether.Cooldown", 500);
        config.addDefault("Abilities.Spirits.LightSpirit.LightTether.Effects", java.util.List.of("regeneration1"));
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkTether.Enabled", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkTether.Range", 16.0);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkTether.ChargeTime", 1500);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkTether.Cooldown", 500);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkTether.Effects", java.util.List.of("resistance1"));
        config.addDefault("Abilities.Spirits.Primal.PrimalLightTether.Enabled", true);
        config.addDefault("Abilities.Spirits.Primal.PrimalLightTether.Range", 16.0);
        config.addDefault("Abilities.Spirits.Primal.PrimalLightTether.ChargeTime", 1500);
        config.addDefault("Abilities.Spirits.Primal.PrimalLightTether.Cooldown", 500);
        config.addDefault("Abilities.Spirits.Primal.PrimalLightTether.SelectionRange", 12.0);
        config.addDefault("Abilities.Spirits.Primal.PrimalLightTether.Effects", java.util.List.of("regeneration1"));
        config.addDefault("Abilities.Spirits.Primal.PrimalDarkTether.Enabled", true);
        config.addDefault("Abilities.Spirits.Primal.PrimalDarkTether.Range", 16.0);
        config.addDefault("Abilities.Spirits.Primal.PrimalDarkTether.ChargeTime", 1500);
        config.addDefault("Abilities.Spirits.Primal.PrimalDarkTether.Cooldown", 500);
        config.addDefault("Abilities.Spirits.Primal.PrimalDarkTether.SelectionRange", 12.0);
        config.addDefault("Abilities.Spirits.Primal.PrimalDarkTether.Effects", java.util.List.of("wither1"));

        config.addDefault("Abilities.Spirits.Primal.Exchange.Enabled", true);
        config.addDefault("Abilities.Spirits.Primal.Exchange.Cooldown", 1000);

        config.addDefault("Abilities.Spirits.LightSpirit.LightAgility.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.LightAgility.LightDash.Cooldown", 2000);
        config.addDefault("Abilities.Spirits.LightSpirit.LightAgility.LightDash.Distance", 1);
        config.addDefault("Abilities.Spirits.LightSpirit.LightAgility.LightSoar.Cooldown", 500);
        config.addDefault("Abilities.Spirits.LightSpirit.LightAgility.LightSoar.Duration", 2000);
        config.addDefault("Abilities.Spirits.LightSpirit.LightAgility.LightSoar.Speed", 0.4);

        config.addDefault("Abilities.Spirits.DarkSpirit.DarkAgility.Enabled", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkAgility.DarkDash.Cooldown", 1500);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkAgility.DarkDash.Distance", 1);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkAgility.DarkSoar.Cooldown", 1500);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkAgility.DarkSoar.Duration", 300);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkAgility.DarkSoar.Speed", 1.0);
        
        config.addDefault("Abilities.Spirits.DarkSpirit.Berserker.Enabled", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.Berserker.Cooldown", 1000);
        config.addDefault("Abilities.Spirits.DarkSpirit.Berserker.DurationTicks", 200);
        config.addDefault("Abilities.Spirits.DarkSpirit.Berserker.Distance", 0);

        config.addDefault("Abilities.Spirits.Neutral.Possess.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.Possess.Cooldown", 6200);
        config.addDefault("Abilities.Spirits.Neutral.Possess.Range", 14);
        config.addDefault("Abilities.Spirits.Neutral.Possess.MinDamage", 4);
        config.addDefault("Abilities.Spirits.Neutral.Possess.MaxDamage", 7);
        config.addDefault("Abilities.Spirits.Neutral.Possess.FailureSelfDamage", 2);
        referenceDefault(config, "Abilities.Spirits.Neutral.Possess.Duration", 2000, 60000);
        config.addDefault("Abilities.Spirits.Neutral.Possess.Speed", 1);
        config.addDefault("Abilities.Spirits.Neutral.Possess.Durability", 30);
        config.addDefault("Abilities.Spirits.Neutral.Possess.ChargeTime", 0);

        /*config.addDefault("Abilities.Spirits.Neutral.SpiritBlast.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.SpiritBlast.Cooldown", 9000);
        config.addDefault("Abilities.Spirits.Neutral.SpiritBlast.Range", 50);
        config.addDefault("Abilities.Spirits.Neutral.SpiritBlast.Damage", 2);
        config.addDefault("Abilities.Spirits.Neutral.SpiritBlast.MaxBlasts", 3);
        config.addDefault("Abilities.Spirits.Neutral.SpiritBlast.Duration", 3000);
        config.addDefault("Abilities.Spirits.Neutral.SpiritBlast.Speed", 1.2D);
        config.addDefault("Abilities.Spirits.Neutral.SpiritBlast.Radius", 0.3D);
        config.addDefault("Abilities.Spirits.Neutral.SpiritBlast.CanRedirect", true);
        config.addDefault("Abilities.Spirits.Neutral.SpiritBlast.CanAlwaysRedirect", false);
        */
        
        config.addDefault("Abilities.Spirits.Neutral.Passive.SpiritualBody.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.Passive.SpiritualBody.FallDamageModifier", 0.0);
        
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.EtherealBody.Enabled", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.EtherealBody.FallDamageModifier", 0.5);
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.EtherealBody.AttackDamageModifier", 0.5);
        
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.EphemeralBody.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.EphemeralBody.FallDamageModifier", 0.7);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.EphemeralBody.MagicDamageModifier", 0.7);
        
        config.addDefault("Abilities.Spirits.Neutral.Passive.EnergyVeil.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.Passive.EnergyVeil.experienceMultiplier", 1.0);
        config.addDefault("Abilities.Spirits.Neutral.Passive.EnergyVeil.healthDivider", 1.0);
        config.addDefault("Abilities.Spirits.Neutral.Passive.EnergyVeil.maxHPBonus", 1.0);
        
        config.addDefault("Abilities.Spirits.Neutral.Vanish.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.Vanish.Cooldown", 2800);
        config.addDefault("Abilities.Spirits.Neutral.Vanish.Duration", 1000);
        referenceDefault(config, "Abilities.Spirits.Neutral.Vanish.ChargeTime", 1, 50);
        config.addDefault("Abilities.Spirits.Neutral.Vanish.Range", 16);
        config.addDefault("Abilities.Spirits.Neutral.Vanish.Radius", 6);
        config.addDefault("Abilities.Spirits.Neutral.Vanish.ParticleFrequency", 5);
        config.addDefault("Abilities.Spirits.Neutral.Vanish.RemoveFire", true);
        config.addDefault("Abilities.Spirits.Neutral.Vanish.DivideRange.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.Vanish.DivideRange.HealthRequired", 20);
        config.addDefault("Abilities.Spirits.Neutral.Vanish.DivideRange.DivideFactor", 2);

        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.StrengthEnabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Others.Cooldown", 3000);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Others.Range", 5);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Others.PotionInterval", 2000);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Others.HealInterval", 5000);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Others.SelfDamage", 1);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Others.Healing", 1.0);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Others.ChannelTicks", 120);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Self.ChannelTicks", 120);
        if (config.getInt("ConfigVersion.WildsAlleviate", 0) < 1) {
            java.util.Map<String, int[]> migrations = java.util.Map.of(
                    "Others.Cooldown", new int[]{1000, 3000}, "Others.PotionDuration", new int[]{300, 120},
                    "Others.PotionLevel", new int[]{1, 0}, "Self.PotionDuration", new int[]{300, 120},
                    "Self.PotionLevel", new int[]{1, 0});
            migrations.forEach((suffix, values) -> {
                String key = "Abilities.Spirits.LightSpirit.Alleviate." + suffix;
                if (config.contains(key, true) && config.get(key) instanceof Number saved
                        && Double.compare(saved.doubleValue(), values[0]) == 0) config.set(key, values[1]);
            });
            config.set("ConfigVersion.WildsAlleviate", 1);
        }
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Others.PotionDuration", 120);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Others.PotionLevel", 0);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Self.Cooldown", 3000);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Self.ChargeTime", 500);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Self.HealDuration", 6);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Self.NightVisionDuration", 12);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Self.RemoveNegativePotionEffects", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Self.PotionDuration", 120);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Self.PotionLevel", 0);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.ParticleColor.Red", 255);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.ParticleColor.Green", 255);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.ParticleColor.Blue", 255);


        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.Enabled", false);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.Cooldown", 0);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.Controllable", false);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.Damage", 2);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.Range", 10);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.SelectionDuration", 2000);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.PotionDuration", 10);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.PotionPower", 1);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.FirstBlastSpeed", 1);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.SecondBlastSpeed", 0.2);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.BlastRadius", 2);

        config.addDefault("Abilities.Spirits.LightSpirit.Orb.GraceTime", 3000);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.Cooldown", 4500);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.ChargeTime", 2000);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.Duration", 2500);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.WarmUpTime", 500);
        if (config.getInt("ConfigVersion.WildsOrb", 0) < 1) {
            String warmUp = "Abilities.Spirits.LightSpirit.Orb.WarmUpTime";
            if (config.contains(warmUp, true) && config.get(warmUp) instanceof Number oldWarmUp
                    && (oldWarmUp.doubleValue() == 10.0 || oldWarmUp.doubleValue() == 50.0)) {
                config.set(warmUp, 500);
            }
            config.set("ConfigVersion.WildsOrb", 1);
        }
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.ExpansionTicks", 8);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.Damage", 4);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.PlaceRange", 16);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.DetonateRange", 2);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.EffectRange", 3);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.BlindnessDuration", 60);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.NauseaDuration", 220);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.PotionPower", 2);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.RequireGround", false);

        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.RemoveOnDamage", false);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Duration", 3000);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.DarkSpiritDamage", 0);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.HostileMobDamage", 1);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.DamageAll", 0);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Others.ClickDelay", 2000);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Others.Cooldown", 10000);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Self.Cooldown", 5200);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Others.Radius", 3);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Self.Radius", 3);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Others.KnockbackPower", 1);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Self.KnockbackPower", 1);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Others.Range", 5);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.RemoveIfFarAway.Enabled", false);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.RemoveIfFarAway.Range", 5);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Self.BlockArrows", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Others.BlockArrows", true);

        config.addDefault("Abilities.Spirits.LightSpirit.LightShot.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.LightShot.BlockDisplays", true);
        config.addDefault("Abilities.Spirits.LightSpirit.LightShot.Cooldown", 4000);
        config.addDefault("Abilities.Spirits.LightSpirit.LightShot.Range", 28);
        config.addDefault("Abilities.Spirits.LightSpirit.LightShot.Radius", 1);
        config.addDefault("Abilities.Spirits.LightSpirit.LightShot.AoeRadius", 6);
        config.addDefault("Abilities.Spirits.LightSpirit.LightShot.PotionDuration", 200);
        config.addDefault("Abilities.Spirits.LightSpirit.LightShot.SelfDamage", 8);
        

        config.addDefault("Abilities.Spirits.Water.Purify.MaximumHealthRatio", 1);
        config.addDefault("Abilities.Spirits.Water.Purify.PlayerPotionDuration", 300);
        config.addDefault("Abilities.Spirits.Water.Purify.PlayerPotionLevel", 2);
        config.addDefault("Abilities.Spirits.Water.Purify.Enabled", true);
        config.addDefault("Abilities.Spirits.Water.Purify.Cooldown", 2000);
        config.addDefault("Abilities.Spirits.Water.Purify.Duration", 12000);
        config.addDefault("Abilities.Spirits.Water.Purify.Range", 10);
        config.addDefault("Abilities.Spirits.Water.Purify.PotionDuration", 200);
        config.addDefault("Abilities.Spirits.Water.Purify.PotionLevel", 1);
        config.addDefault("Abilities.Spirits.Water.Purify.SetElement", true);

        config.addDefault("Abilities.Spirits.Water.Corrupt.Damage", 4);
        config.addDefault("Abilities.Spirits.Water.Corrupt.MaximumHealthRatio", 1);
        config.addDefault("Abilities.Spirits.Water.Corrupt.PlayerPotionDuration", 300);
        config.addDefault("Abilities.Spirits.Water.Corrupt.PlayerPotionLevel", 2);
        config.addDefault("Abilities.Spirits.Water.Corrupt.PlayerDamage", 7);
        config.addDefault("Abilities.Spirits.Water.Corrupt.Enabled", true);
        config.addDefault("Abilities.Spirits.Water.Corrupt.Cooldown", 2000);
        config.addDefault("Abilities.Spirits.Water.Corrupt.Duration", 12000);
        config.addDefault("Abilities.Spirits.Water.Corrupt.Range", 10);
        config.addDefault("Abilities.Spirits.Water.Corrupt.PotionDuration", 200);
        config.addDefault("Abilities.Spirits.Water.Corrupt.PotionLevel", 1);
        config.addDefault("Abilities.Spirits.Water.Corrupt.SetElement", true);
        
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.AllowFreeAim", false);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Enabled", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Cooldown", 2000);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Range", 9);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.PotionInterval", 1000);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.HarmInterval", 1200);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.SelfDamage", 6);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.BlastSpeed", 0.5);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.PulseIntervalTicks", 24);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.WitherTicks", 100);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.HungerTicks", 1000);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.NauseaTicks", 300);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.ParticleColor.Red", 255);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.ParticleColor.Green", 0);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.ParticleColor.Blue", 0);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.WitherDuration", 5);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.WitherPower", 1);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.HungerDuration", 50);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.HungerPower", 1);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.ConfusionDuration", 15);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.ConfusionPower", 1);

        config.addDefault("Abilities.Spirits.DarkSpirit.Shackle.Enabled", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.Shackle.Cooldown", 3500);
        config.addDefault("Abilities.Spirits.DarkSpirit.Shackle.Duration", 1800);
        config.addDefault("Abilities.Spirits.DarkSpirit.Shackle.Range", 16);
        config.addDefault("Abilities.Spirits.DarkSpirit.Shackle.Radius", 2);

        config.addDefault("Abilities.Spirits.Neutral.Swap.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.Swap.Cooldown", 3000);
        config.addDefault("Abilities.Spirits.Neutral.Swap.Range", 32);
        config.addDefault("Abilities.Spirits.Neutral.Swap.Radius", 2);
        config.addDefault("Abilities.Spirits.Neutral.Swap.Speed", 1.0);   
        
        config.addDefault("Abilities.Spirits.Neutral.Paint.DrawInterval", 1);
        config.addDefault("Abilities.Spirits.Neutral.Paint.RenderInterval", 1);
        config.addDefault("Abilities.Spirits.Neutral.Paint.Range", 3);
        config.addDefault("Abilities.Spirits.Neutral.Paint.DustSize", 1);
        config.addDefault("Abilities.Spirits.Neutral.Paint.Enabled", true);
        referenceDefault(config, "Abilities.Spirits.Neutral.Paint.Cooldown", 50, 0);
        config.addDefault("Abilities.Spirits.Neutral.Paint.Duration", 30000);
        
        config.addDefault("Abilities.Spirits.Neutral.Vortex.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.Vortex.Cooldown", 8500);
        config.addDefault("Abilities.Spirits.Neutral.Vortex.Duration", 3600);
        config.addDefault("Abilities.Spirits.Neutral.Vortex.Radius", 16);
        config.addDefault("Abilities.Spirits.Neutral.Vortex.Pull", 14);
        config.addDefault("Abilities.Spirits.Neutral.Vortex.EffectAmplifier", 1);
        config.addDefault("Abilities.Spirits.Neutral.Vortex.EffectDuration", 1);
        
        config.addDefault("Abilities.Spirits.DarkSpirit.Strike.Enabled", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.Strike.Cooldown", 800);
        config.addDefault("Abilities.Spirits.DarkSpirit.Strike.Range", 12);
        config.addDefault("Abilities.Spirits.DarkSpirit.Strike.Damage", 4);
        config.addDefault("Abilities.Spirits.DarkSpirit.Strike.Radius", 1);
        config.addDefault("Abilities.Spirits.DarkSpirit.Strike.Speed", 0.9);

        //COMBOS

        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Cooldown", 4600);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Duration", 2500);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Radius", 4);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Damage", 1);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.RegenDuration", 129);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.RegenPower", 0);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.EffectInterval", 15);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.HurtDarkSpirits", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.HurtMonsters", true);

        config.addDefault("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.Cooldown", 12600);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.Duration", 7500);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.Radius", 2);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.EffectInterval", 15);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.HurtDarkSpirits", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.HurtMonsters", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.playerDamage", 0);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.radiantcorruptionMobDamage", 1);

        refreshStockHelp(config, "Language.Abilities.Spirit.Combo.TrueConnections.Description", "A companion with both a charged LightTether and DarkTether can use permitted basic air, water, earth and fire abilities while both links remain active.", "A companion linked by both LightTether and DarkTether can borrow enabled basic elements while both links hold. Normal ability permissions still apply. Up to 128 companions can connect at once.");
        config.addDefault("Language.Abilities.Spirit.Combo.TrueConnections.Instructions", "Connect LightTether and DarkTether to the same companion. This activates automatically; no extra input is needed.");
        config.addDefault("Abilities.Spirits.Neutral.Combo.TrueConnections.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.Combo.TrueConnections.Lend.Air", true);
        config.addDefault("Abilities.Spirits.Neutral.Combo.TrueConnections.Lend.Water", true);
        config.addDefault("Abilities.Spirits.Neutral.Combo.TrueConnections.Lend.Earth", true);
        config.addDefault("Abilities.Spirits.Neutral.Combo.TrueConnections.Lend.Fire", true);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.Cooldown", 5000);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.Duration", 4000);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.Range", 10);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.FlightSpeed", 0.1);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.AllowedHealthLoss", 10);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Agility.Enabled", false);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Agility.Multiplier", 2);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Phase.Enabled", false);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Phase.Multiplier", 4);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Levitation.Enabled", false);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Levitation.Multiplier", 3);

        config.addDefault("Abilities.Spirits.Neutral.Combo.Phase.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Phase.CooldownMultiplier", 4);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Phase.Duration", 1500);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Phase.Range", 8);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Phase.MinHealth", 0);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Phase.Vanish.ApplyCooldown", false);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Phase.Vanish.CooldownMultiplier", 4);

        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.Enabled", false);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.BlockDisplays", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.Cooldown", 0);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.Controllable", false);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.Damage", 4);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.Range", 10);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.DurationOfSelection", 2000);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.PotionDuration", 5);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.PotionPower", 1);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.FirstBlastSpeed", 1);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.SecondBlastSpeed", 0.2);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.BlastRadius", 2);

        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.Enabled", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.Cooldown", 4500);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.Duration", 3000);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.Radius", 9);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.EffectInterval", 15);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.Damage", 1);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.DamageEntities", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.HealDarkSpirits", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.ResistanceDuration", 60);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.ResistancePower", 0);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.OffenseDuration", 60);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.OffensePower", 1);
        //Neutral - Float
        config.addDefault("Abilities.Spirits.Neutral.Float.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.Float.Cooldown", 500);
        config.addDefault("Abilities.Spirits.Neutral.Float.FloatDuration", 4500);
        config.addDefault("Abilities.Spirits.Neutral.Float.FloatPower", 1);
        config.addDefault("Language.Abilities.Spirit.MomentumExchange.Description", "Exchange the current momentum of two selected creatures, without changing their positions.");
        config.addDefault("Language.Abilities.Spirit.MomentumExchange.Instructions", "Left-click while aiming at the first creature, then left-click at a different creature. Press sneak or switch slots to cancel.");
        config.addDefault("Language.Abilities.Spirit.Float2.Description", "Levitate briefly in a separately bindable version of Float.");
        refreshStockHelp(config, "Language.Abilities.Spirit.Float2.Instructions", "Left-click to start. Left-click again or press sneak with Float2 selected to stop.", "Left-click to start. Left-click again or sneak with Float2 selected to stop. The last pulse fades within three ticks.");
        config.addDefault("Language.Abilities.Spirit.EnergyScreech.Description", "Send repeated spirit pulses through a short cone. Landed hits also drain a little experience from player targets.");
        config.addDefault("Language.Abilities.Spirit.EnergyScreech.Instructions", "Hold sneak while looking at your targets. Release sneak or switch slots to stop.");
        config.addDefault("Language.Abilities.DarkSpirit.MaliceStance.Description", "Surround yourself with dark shards that deter nearby mobs already targeting you.");
        config.addDefault("Language.Abilities.DarkSpirit.MaliceStance.Instructions", "Left-click to toggle the stance. Activating it replaces your current stance.");
        config.addDefault("Language.Abilities.DarkSpirit.Echoes.Description", "Two rings of dark shards spread up to 10 blocks from you. Enemies caught by either ring suffer Darkness for 10 seconds.");
        config.addDefault("Language.Abilities.DarkSpirit.Echoes.Instructions", "Hold sneak for 3 seconds, then release to send out the rings. Release early to cancel.");
        config.addDefault("Language.Abilities.DarkSpirit.PredatorStance.Description", "An active spirit stance that periodically feeds on eligible nearby mobs in combat.");
        config.addDefault("Language.Abilities.DarkSpirit.PredatorStance.Instructions", "Left-click to toggle the stance. Activating it replaces your current stance.");
        config.addDefault("Language.Abilities.DarkSpirit.HuntStance.Description", "Empower physical attacks while boosting stamina costs and suppressing natural stamina regeneration.");
        config.addDefault("Language.Abilities.DarkSpirit.HuntStance.Instructions", "Left-click to toggle the stance. Activating it replaces your current stance.");
        config.addDefault("Language.Abilities.DarkSpirit.Sap.Description", "Sustain a growing dark cloud that drains hunger, damages enemies, and heals you from damage dealt.");
        config.addDefault("Language.Abilities.DarkSpirit.Sap.Instructions", "Hold sneak to channel. Release sneak, change slots, or run out of supplies to stop.");
        config.addDefault("Language.Abilities.DarkSpirit.Overtake.Description", "Temporarily redirect eligible nearby mobs against a target.");
        config.addDefault("Language.Abilities.DarkSpirit.Overtake.Instructions", "Follow the combo recipe. Repeating the combo releases controlled mobs.");
        refreshStockHelp(config, "Language.Abilities.Spirit.Float.Description", "Some spirits are able to levitate and even fly through the air! The physiology of these spirits allow them to float for a while.", "Levitate briefly. An existing levitation effect takes priority.");
        refreshStockHelp(config, "Language.Abilities.Spirit.Float.Instructions", "To use this ability, left click and you are able to float.", "Left-click once to rise. You can switch slots while floating.");

        //Dark
        //Corruption
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.Enabled", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.Cooldown", 6000);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.Radius", 5);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.Duration", 15);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.EffectDuration", 2);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.EffectAmplifier", 1);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.AttackRadius", 22);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.AttackYRadius", 9);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.SpiderTotal", 6);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.VisualRadiusMultiplier", 1.5);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.MaxDisplays", 96);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.LingerTicks", 80);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.FadeTicks", 80);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.SpawnChance", .45);
        config.addDefault("Language.Abilities.DarkSpirit.Corruption.Description", "Dark spirits are entities filled with rage and malevolence. "
                + "They are able to infect and influence the area around them and imbue their negative "
                + "energies to it. They could also summon more dark spirits within this area in order to spread their corruption. "
                + "Mobs and land are also affected in this area of influence.");
        config.addDefault("Language.Abilities.DarkSpirit.Corruption.Instructions", "To use, hold sneak.");

        //DarkBeam
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBeam.Width", 0.65);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBeam.Enabled", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBeam.Cooldown", 5000);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBeam.ChargeTime", 2000);
        referenceDefault(config, "Abilities.Spirits.DarkSpirit.DarkBeam.Duration", 1300, 1150);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBeam.Damage", 3);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBeam.Range", 30);
        refreshStockHelp(config, "Language.Abilities.DarkSpirit.DarkBeam.Description", "By channeling all the stored energy within the bodies of "
                + "Dark spirits, they are able to release it in the form of a deadly beam!",
                "Bend a violet beam around cover. Hits follow the visible curve until the beam meets a wall.");
        refreshStockHelp(config, "Language.Abilities.DarkSpirit.DarkBeam.Instructions", "To use, hold sneak until purple spell particles appear and left click.", "Hold sneak until purple spell particles appear, then left-click while still sneaking. Release sneak to stop. The charge expires after 10 seconds at normal tick speed by default.");
        refreshStockHelp(config, "Language.Abilities.DarkSpirit.DarkBeam.Instructions",
                "Hold sneak until purple spell particles appear, then left-click while still sneaking. Release sneak to stop. The charge expires after 10 seconds at normal tick speed by default.",
                "Hold sneak until purple spell particles appear, then left-click while still sneaking. Turn to bend the beam around an edge. Your hand leads and the tip follows. Release sneak to stop. The charge expires after 10 seconds by default.");

        //Onslaught
        config.addDefault("Abilities.Spirits.DarkSpirit.Onslaught.Enabled", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.Onslaught.Cooldown", 700);
        config.addDefault("Abilities.Spirits.DarkSpirit.Onslaught.Radius", 2);
        config.addDefault("Abilities.Spirits.DarkSpirit.Onslaught.Speed", 0.43);
        config.addDefault("Abilities.Spirits.DarkSpirit.Onslaught.EffectAmplifier", 1);
        referenceDefault(config, "Abilities.Spirits.DarkSpirit.Onslaught.EffectDuration", 1.5, 1);
        config.addDefault("Abilities.Spirits.DarkSpirit.Onslaught.Duration", 0.5);
        config.addDefault("Abilities.Spirits.DarkSpirit.Onslaught.Damage", 1);
        config.addDefault("Language.Abilities.DarkSpirit.Onslaught.Description", "Dark spirits are able to charge and assault their "
                + "victims, oftentimes badly deforming and corrupting them!");
        config.addDefault("Language.Abilities.DarkSpirit.Onslaught.Instructions", "To use, hold sneak and left click.");

        //Shadow
        config.addDefault("Abilities.Spirits.DarkSpirit.Shadow.Enabled", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.Shadow.Cooldown", 6000);
        config.addDefault("Abilities.Spirits.DarkSpirit.Shadow.Duration", 1000);
        config.addDefault("Abilities.Spirits.DarkSpirit.Shadow.CollisionRadius", 2);
        config.addDefault("Abilities.Spirits.DarkSpirit.Shadow.TeleportRange", 3);
        config.addDefault("Language.Abilities.DarkSpirit.Shadow.Description", "Dark spirits are able to travel quickly in the darkness and render themselves "
                + "permeable for a split second to any attack by transforming into the night! When in shadow mode however, spirits are unable "
                + "to see due to transforming into pure darkness.");
        config.addDefault("Language.Abilities.DarkSpirit.Shadow.Instructions", "To use, hold sneak. While holding sneak and in shadow mode temporarily, release to teleport. "
                + "(Note: This is quick use ability, all effects are to be used within that split second of shadow mode)");

        //Light Abilities
        //Enlightenment
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.Cooldown", 21000);
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.ChargeTime", 2);
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.EnlightenRadius", 1.5);
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.EffectAmplifier", 3);
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.EffectDuration", 14);
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.AbsorptionHealth", 0);
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.Forcefield.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.Forcefield.ShieldRadius", 4);
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.Forcefield.Damage", 3);
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.Forcefield.Repel", 0.3);
        config.addDefault("Abilities.LightSpirit.Enlightenment.DeathMessage", "{victim} was repelled by {attacker}'s {ability} shield!");
        config.addDefault("Language.Abilities.LightSpirit.Enlightenment.Description", "Enlightenment allows the user to gain buffs and positive effects "
                + "through the use of spiritual knowledge! With the help of other spirits and light spirits, buffs are "
                + "more stronger and effective and you are able to share your enlightenment! After gaining enlightenment, your light "
                + "attacks become stronger and you produce a temporary forcefield to ward out dark spirits.");
        config.addDefault("Language.Abilities.LightSpirit.Enlightenment.Instructions", "To use, hold sneak until a certain time and release. If close to other spirits or light spirits, "
                + "your buffs increase and you are able to enlighten them as well.");

        //LightBeam
        config.addDefault("Abilities.Spirits.LightSpirit.LightBeam.Width", 0.65);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBeam.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBeam.Cooldown", 1500);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBeam.ChargeTime", 1000);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBeam.Duration", 3000);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBeam.Damage", 2);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBeam.Range", 8);
        refreshStockHelp(config, "Language.Abilities.LightSpirit.LightBeam.Description", "By channeling all the stored energy within the bodies of "
                + "Light spirits, they are able to release it in the form of a bright beam!",
                "Bend a golden beam around cover. Hits follow the visible curve until the beam meets a wall.");
        refreshStockHelp(config, "Language.Abilities.LightSpirit.LightBeam.Instructions", "To use, hold sneak until white spell particles appear and left click.", "Hold sneak until white spell particles appear, then left-click while still sneaking. Release sneak to stop. The charge expires after 10 seconds at normal tick speed by default.");
        refreshStockHelp(config, "Language.Abilities.LightSpirit.LightBeam.Instructions",
                "Hold sneak until white spell particles appear, then left-click while still sneaking. Release sneak to stop. The charge expires after 10 seconds at normal tick speed by default.",
                "Hold sneak until white spell particles appear, then left-click while still sneaking. Turn to bend the beam around an edge. Your hand leads and the tip follows. Release sneak to stop. The charge expires after 10 seconds by default.");

        //Safeguard
        config.addDefault("Abilities.Spirits.LightSpirit.Safeguard.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Safeguard.Cooldown", 8000);
        config.addDefault("Abilities.Spirits.LightSpirit.Safeguard.Duration", 7500);
        config.addDefault("Language.Abilities.LightSpirit.Safeguard.Description", "By creating a shield of positive light energy around themselves, "
                + "Light spirits are able to protect themselves from negative status effects with positive status effects. Clears all negative effects and grants buffs for a duration.");
        config.addDefault("Language.Abilities.LightSpirit.Safeguard.Instructions", "To use, tap sneak.");

        //Wish
        config.addDefault("Abilities.Spirits.LightSpirit.Wish.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish.Cooldown", 10000);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish.ChargeTime", 1500);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish.WaitDuration", 6000);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish.WishDuration", 600);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish.AbsorptionHealthRatio", 0.325);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish.HealthBoostDuration", 600);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish.HealthBoostPower", 9);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish.RegenerationDuration", 50);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish.RegenerationPower", 5);
        config.addDefault("Language.Abilities.LightSpirit.Wish.Description", "By wishing and having a great mind, "
                + "light spirits are able to harness and channel their inner energies and gain energy from the Spirit World after a time.");
        config.addDefault("Language.Abilities.LightSpirit.Wish.Instructions", "To use, hold sneak until white spell particles appear and release");

        //Passives
        //AfterGlow (light)
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.Afterglow.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.Afterglow.Cooldown", 2000);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.Afterglow.HealAmount", 6);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.Afterglow.Damage", 4);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.Afterglow.Duration", 20000);
        config.addDefault("Language.Abilities.LightSpirit.Passive.Afterglow.Description", "When Light spirits perish, they leave behind a piece of residual energy containing "
                        + "light. Any fellow Light spirits touching and absorbing this afterglow will gain back health and energy while "
                        + "any Dark spirit or creature will be hurt.");

        //WishfulThinking
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.WishfulThinking.MinimumHit", 1);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.WishfulThinking.ProcIntervalTicks", 0);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.WishfulThinking.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.WishfulThinking.EffectDuration", 8);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.WishfulThinking.EffectAmplifier", 0);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.WishfulThinking.Chance", 33);
        config.addDefault("Language.Abilities.LightSpirit.Passive.WishfulThinking.Description", "Light spirits are the embodiment of positive energy! "
                + "With the mentality of hopeful and positive thinking, they gain positive effects! "
                + "Everytime you get hit, there is a small chance of getting regeneration.");

        //DarkAlliance
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.DarkAlliance.Enabled", false);
        config.addDefault("Language.Abilities.DarkSpirit.Passive.DarkAlliance.Description", "Dark spirits and mobs alike are mutual with one another! "
                + "Their alliance compels monsters to not target the dark spirits.");

        //SinisterAura
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.SinisterAura.ExpansionSpeed", 0.5);
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.SinisterAura.MinimumHit", 1);
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.SinisterAura.Enabled", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.SinisterAura.Cooldown", 500);
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.SinisterAura.Range", 3);
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.SinisterAura.EffectAmplifier", 1);
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.SinisterAura.EffectDuration", 3);
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.SinisterAura.Chance", 33);
        config.addDefault("Language.Abilities.DarkSpirit.Passive.SinisterAura.Description", "Dark spirits are full of negative energy that can influence their targets. "
                + "Dark spirits are able to release this energy and conjure an aura that gives negative effects to any nearby entity. "
                + "Everytime you get hit, there is a small chance of releasing an aura wave.");

        //Combos
        //Awakening
        referenceDefault(config, "Abilities.Spirits.LightSpirit.Combo.Awakening.AttackInterval", 5, 20, 2);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Awakening.SpawnChance", 0.15);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Awakening.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Awakening.Cooldown", 21000);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Awakening.Duration", 10000);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Awakening.Damage", 1);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Awakening.Radius", 6);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Awakening.MaxSummons", 16);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Awakening.HealAmount", 0.5);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Awakening.AttackChance", 0.01);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Awakening.EnableParticles", true);
        config.addDefault("Language.Abilities.LightSpirit.Combo.Awakening.Description", "Light spirits like dark spirits are able to summon aid from "
                + "the other worlds. Your aid will attack anything nearby except you with a "
                + "powerful beam of light! By intercepting these beams as a light spirit, you are able to gain health!");
        refreshStockHelp(config, "Language.Abilities.LightSpirit.Combo.Awakening.Instructions", "Alleviate (Tap sneak) > Alleviate (Tap Sneak) > Alleviate (Left click)", "");

        //Nightmare
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Nightmare.CurseDuration", 3000);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Nightmare.Enabled", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Nightmare.Cooldown", 6000);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Nightmare.Radius", 5);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Nightmare.Damage", 2);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Nightmare.EffectAmplifier", 5);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Nightmare.EffectDuration", 3000);
        config.addDefault("Language.Abilities.DarkSpirit.Combo.Nightmare.Description", "Dark spirits are able to infect their targets with dark energy and spread "
                + "their negative energies towards their mind. By doing so, they can cause absolute chaos towards the strengths of "
                + "all creatures with every worst status effect.");
        refreshStockHelp(config, "Language.Abilities.DarkSpirit.Combo.Nightmare.Instructions", "Intoxicate (Hold sneak) > Onslaught (Release sneak) > Onslaught (Left click) > Shackle (Hold sneak)", "");

        //Pandemonium
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Pandemonium.Enabled", true);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Pandemonium.Cooldown", 6000);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Pandemonium.Duration", 5000);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Pandemonium.Radius", 10);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Pandemonium.Pull", 0.02);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Pandemonium.EffectAmplifier", 0);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Pandemonium.EffectDuration", 3);
        config.addDefault("Language.Abilities.DarkSpirit.Combo.Pandemonium.Description", "Dark spirits are able to use their dark influence on other creatures nearby, "
                + "slowly corrupting them by penetrating their free will and their ability to move and pulling them towards the darkness.");
        refreshStockHelp(config, "Language.Abilities.DarkSpirit.Combo.Pandemonium.Instructions", "Intoxicate (Tap sneak) > Intoxicate (Hold sneak) > Shackle (Release sneak)", "");

        //Sanctuary
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Sanctuary.Enabled", true);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Sanctuary.Cooldown", 4500);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Sanctuary.Duration", 1400);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Sanctuary.Radius", 8);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Sanctuary.Repel", 0.3);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Sanctuary.Damage", 2);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Sanctuary.EffectDuration", 2.5);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Sanctuary.EffectAmplifier", 1);
        config.addDefault("Language.Abilities.LightSpirit.Combo.Sanctuary.Description", "Light spirits are able to generate a protective " +
                "barrier that expands from their location and repel Dark Spirits and Mobs away while boosting their " +
                "light spirit allies with damage protection and removing negative effects!");
        refreshStockHelp(config, "Language.Abilities.LightSpirit.Combo.Sanctuary.Instructions", "Alleviate (Tap sneak) > Alleviate (Hold sneak) > Shelter (Release sneak)", "");

        //Skyrocket
        config.addDefault("Abilities.Spirits.Neutral.Combo.Skyrocket.Enabled", true);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Skyrocket.Cooldown", 3000);
        referenceDefault(config, "Abilities.Spirits.Neutral.Combo.Skyrocket.RegenTime", 5000, 120000, 4);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Skyrocket.Speed", 1.5);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Skyrocket.Damage", 5);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Skyrocket.Radius", 3);
        refreshStockHelp(config, "Language.Abilities.Spirit.Combo.Skyrocket.Description", "Spirits are able to launch themselves in the air with such high speeds and acceleration that they are able to "
                + "aggressively slam themselves on the ground to cause ruptures.", "Launch upward and dive into a damaging ground rupture. Dislodged earth restores afterward. Punch or sneak in the air to dive early.");
        refreshStockHelp(config, "Language.Abilities.Spirit.Combo.Skyrocket.Instructions", "Agility (Tap sneak) > Agility (Tap sneak) > Agility (Left click)", "");

        ConfigManager.languageConfig.save();
        if (config.getInt(DEFAULTS_VERSION, 0) < 4) config.set(DEFAULTS_VERSION, 4);
        config.options().copyDefaults(true);
        if (save) SpiritModule.saveConfig();
    }

    private static void referenceDefault(FileConfiguration config, String path, Number oldStock, Number current) {
        referenceDefault(config, path, oldStock, current, 1);
    }

    private static void referenceDefault(FileConfiguration config, String path, Number oldStock, Number current, int version) {
        config.addDefault(path, current);
        if (config.getInt(DEFAULTS_VERSION, 0) < version && config.contains(path, true)
                && config.get(path) instanceof Number saved
                && Double.compare(saved.doubleValue(), oldStock.doubleValue()) == 0) {
            config.set(path, current);
        }
    }
    // Refresh generated v1.0 help without overwriting server-owner edits or translations.
    private static void refreshStockHelp(FileConfiguration config, String path, String oldDefault, String newDefault) {
        if (config.contains(path, true) && oldDefault.equals(config.get(path))) {
            config.set(path, newDefault);
        }
        config.addDefault(path, newDefault);
    }

}
