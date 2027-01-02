package com.projectsevenhavens.spirit.config;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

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

        refreshStockHelp(config, "Language.Abilities.DarkSpirit.Strike.Description", "The most basic ability of an aggressive, unbalanced Spirit is to rush towards their enemy and try to bite them in 1 swift motion. When you activate this ability, you'll see your target zone. If your target zone gets in range of another entity, you'll be rushed over to them an deal damage.",
                "Send out a dark tendril that catches the first enemy it touches. You rush in to bite in the open. Through up to two blocks of cover, the tendril bites for you.");
        refreshStockHelp(config, "Language.Abilities.DarkSpirit.Strike.Instructions", "Left-Click to trigger target spectacle",
                "Punch and steer the growing tendril with your aim. Keep Strike selected until the bite lands.");
        config.addDefault("Language.Errors.ChooseSpirit", "You cannot choose the Spirit element on its own! Please select a Dark or Light Spirit instead!");

        //Ability configuration
        config.addDefault("Abilities.Spirits.Neutral.Agility.Enabled", BloodTuning.Base_Spirits_Neutral_Agility_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.Agility.Dash.Cooldown", BloodTuning.Base_Spirits_Neutral_Agility_Dash_Cooldown);
        config.addDefault("Abilities.Spirits.Neutral.Agility.Dash.Distance", BloodTuning.Base_Spirits_Neutral_Agility_Dash_Distance);
        config.addDefault("Abilities.Spirits.Neutral.Agility.Soar.Cooldown", BloodTuning.Base_Spirits_Neutral_Agility_Soar_Cooldown);
        config.addDefault("Abilities.Spirits.Neutral.Agility.Soar.Duration", BloodTuning.Base_Spirits_Neutral_Agility_Soar_Duration);
        config.addDefault("Abilities.Spirits.Neutral.Agility.Soar.Speed", BloodTuning.Base_Spirits_Neutral_Agility_Soar_Speed);

        config.addDefault("Abilities.Spirits.Neutral.SpiritStruck.Enabled", BloodTuning.Base_Spirits_Neutral_SpiritStruck_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.SpiritStruck.Cooldown", BloodTuning.Base_Spirits_Neutral_SpiritStruck_Cooldown);
        config.addDefault("Abilities.Spirits.Neutral.SpiritStruck.Duration", BloodTuning.Base_Spirits_Neutral_SpiritStruck_Duration);
        config.addDefault("Abilities.Spirits.Neutral.SpiritStruck.MobDamage", BloodTuning.Base_Spirits_Neutral_SpiritStruck_MobDamage);
        config.addDefault("Abilities.Spirits.Neutral.SpiritStruck.Range", BloodTuning.Base_Spirits_Neutral_SpiritStruck_Range);
        config.addDefault("Abilities.Spirits.Neutral.SpiritStruck.EffectDurationTicks", BloodTuning.Base_Spirits_Neutral_SpiritStruck_EffectDurationTicks);
        
        config.addDefault("Abilities.Spirits.Neutral.Calling.Enabled", BloodTuning.Base_Spirits_Neutral_Calling_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.Calling.Cooldown", BloodTuning.Base_Spirits_Neutral_Calling_Cooldown);
        referenceDefault(config, "Abilities.Spirits.Neutral.Calling.Duration", 8000, 16000, 2);
        config.addDefault("Abilities.Spirits.Neutral.Calling.PortalChargeTicks", BloodTuning.Base_Spirits_Neutral_Calling_PortalChargeTicks);
        config.addDefault("Abilities.Spirits.Neutral.Calling.Amount", BloodTuning.Base_Spirits_Neutral_Calling_Amount);
        config.addDefault("Abilities.Spirits.Neutral.Calling.SelfDamage", BloodTuning.Base_Spirits_Neutral_Calling_SelfDamage);
        config.addDefault("Abilities.Spirits.Neutral.Calling.SpiritDamage", BloodTuning.Base_Spirits_Neutral_Calling_SpiritDamage);
        config.addDefault("Abilities.Spirits.Neutral.Calling.AttackRadius", BloodTuning.Base_Spirits_Neutral_Calling_AttackRadius);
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
        config.addDefault("Abilities.Spirits.Primal.PrimalLink.Enabled", BloodTuning.Base_Spirits_Primal_PrimalLink_Enabled);
        config.addDefault("Abilities.Spirits.Primal.PrimalLink.DurationTicks", BloodTuning.Base_Spirits_Primal_PrimalLink_DurationTicks);
        config.addDefault("Abilities.Spirits.Primal.PrimalLink2.Enabled", BloodTuning.Base_Spirits_Primal_PrimalLink2_Enabled);
        config.addDefault("Abilities.Spirits.Primal.PrimalLink2.DurationTicks", BloodTuning.Base_Spirits_Primal_PrimalLink2_DurationTicks);
        config.addDefault("Abilities.Spirits.Primal.PrimalLink2.Cooldown", BloodTuning.Base_Spirits_Primal_PrimalLink2_Cooldown);
        config.addDefault("Abilities.Spirits.Primal.PrimalLink2.ConsentTicks", BloodTuning.Base_Spirits_Primal_PrimalLink2_ConsentTicks);
        config.addDefault("Abilities.Spirits.Primal.CallingRift2.Enabled", BloodTuning.Base_Spirits_Primal_CallingRift2_Enabled);
        config.addDefault("Abilities.Spirits.Primal.CallingRift2.Cooldown", BloodTuning.Base_Spirits_Primal_CallingRift2_Cooldown);
        config.addDefault("Abilities.Spirits.Primal.CallingRift2.DurationTicks", BloodTuning.Base_Spirits_Primal_CallingRift2_DurationTicks);
        config.addDefault("Abilities.Spirits.Primal.CallingRift2.PortalChargeTicks", BloodTuning.Base_Spirits_Primal_CallingRift2_PortalChargeTicks);
        config.addDefault("Abilities.Spirits.Primal.CallingRift2.Range", BloodTuning.Base_Spirits_Primal_CallingRift2_Range);
        config.addDefault("Abilities.Spirits.Primal.CallingRift2.HealthCost", BloodTuning.Base_Spirits_Primal_CallingRift2_HealthCost);
        // -1 follows the approved Wither hit. After this one-time migration, 4 means exactly four.
        referenceDefault(config, "Abilities.Spirits.Primal.CallingRift2.SmallDamage", 4.0, -1.0, 3);
        config.addDefault("Abilities.Spirits.Primal.CallingRift2.LargeDamage", BloodTuning.Base_Spirits_Primal_CallingRift2_LargeDamage);
        config.addDefault("Abilities.Spirits.Primal.CallingRift.Enabled", BloodTuning.Base_Spirits_Primal_CallingRift_Enabled);
        config.addDefault("Abilities.Spirits.Primal.CallingRift.Cooldown", BloodTuning.Base_Spirits_Primal_CallingRift_Cooldown);
        config.addDefault("Abilities.Spirits.Primal.CallingRift.Duration", BloodTuning.Base_Spirits_Primal_CallingRift_Duration);
        config.addDefault("Abilities.Spirits.Primal.CallingRift.Amount", BloodTuning.Base_Spirits_Primal_CallingRift_Amount);
        config.addDefault("Abilities.Spirits.Primal.CallingRift.SpiritDamage", BloodTuning.Base_Spirits_Primal_CallingRift_SpiritDamage);
        config.addDefault("Abilities.Spirits.Primal.CallingRift.SelfDamage", BloodTuning.Base_Spirits_Primal_CallingRift_SelfDamage);
        config.addDefault("Abilities.Spirits.Primal.CallingRift.AttackRadius", BloodTuning.Base_Spirits_Primal_CallingRift_AttackRadius);
        config.addDefault("Abilities.Spirits.Primal.CallingRift.AttackYRadius", BloodTuning.Base_Spirits_Primal_CallingRift_AttackYRadius);

        config.addDefault("Abilities.Spirits.DarkSpirit.PredatorStance.Enabled", BloodTuning.Base_Spirits_DarkSpirit_PredatorStance_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.PredatorStance.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_PredatorStance_Cooldown);
        config.addDefault("Abilities.Spirits.DarkSpirit.PredatorStance.FeedIntervalTicks", BloodTuning.Base_Spirits_DarkSpirit_PredatorStance_FeedIntervalTicks);
        config.addDefault("Abilities.Spirits.DarkSpirit.PredatorStance.Hunger", BloodTuning.Base_Spirits_DarkSpirit_PredatorStance_Hunger);
        config.addDefault("Abilities.Spirits.DarkSpirit.HuntStance.Enabled", BloodTuning.Base_Spirits_DarkSpirit_HuntStance_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.HuntStance.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_HuntStance_Cooldown);
        config.addDefault("Abilities.Spirits.DarkSpirit.HuntStance.PhysicalMultiplier", BloodTuning.Base_Spirits_DarkSpirit_HuntStance_PhysicalMultiplier);
        config.addDefault("Abilities.Spirits.DarkSpirit.HuntStance.StaminaCostMultiplier", BloodTuning.Base_Spirits_DarkSpirit_HuntStance_StaminaCostMultiplier);
        config.addDefault("Abilities.Spirits.DarkSpirit.HuntStance.StaminaRegenerationMultiplier", BloodTuning.Base_Spirits_DarkSpirit_HuntStance_StaminaRegenerationMultiplier);
        config.addDefault("Language.Abilities.LightSpirit.LightForm.Description", "Four fragments of light orbit your spirit. Assign them to heal, protect, hinder, float, or launch a traveling gift of light. Returning fragments cannot be reassigned yet.");
        config.addDefault("Language.Abilities.LightSpirit.LightForm.Instructions", "Punch to enter. Slots: 1 Shower, 2 Armor, 3 Attack, 4 Hover, 5 Float, 6 Shoot, 7 Exit. Punch to toggle the selected mode or launch one shot.");
        config.addDefault("Abilities.Spirits.LightSpirit.LightForm.Enabled", BloodTuning.Base_Spirits_LightSpirit_LightForm_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.LightForm.Cooldown", BloodTuning.Base_Spirits_LightSpirit_LightForm_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.LightForm.ReturnTicks", BloodTuning.Base_Spirits_LightSpirit_LightForm_ReturnTicks);
        config.addDefault("Abilities.Spirits.LightSpirit.LightForm.ShowerRadius", BloodTuning.Base_Spirits_LightSpirit_LightForm_ShowerRadius);
        config.addDefault("Abilities.Spirits.LightSpirit.LightForm.AttackRange", BloodTuning.Base_Spirits_LightSpirit_LightForm_AttackRange);
        config.addDefault("Abilities.Spirits.LightSpirit.LightForm.AttackRecoveryTicks", BloodTuning.Base_Spirits_LightSpirit_LightForm_AttackRecoveryTicks);
        config.addDefault("Abilities.Spirits.LightSpirit.LightForm.ShotRange", BloodTuning.Base_Spirits_LightSpirit_LightForm_ShotRange);
        config.addDefault("Abilities.Spirits.LightSpirit.LightForm.ShotSpeed", BloodTuning.Base_Spirits_LightSpirit_LightForm_ShotSpeed);
        config.addDefault("Abilities.Spirits.LightSpirit.LightForm.FloatHeight", BloodTuning.Base_Spirits_LightSpirit_LightForm_FloatHeight);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.Enabled", BloodTuning.Base_Spirits_LightSpirit_LightBarrier_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.ChargeTicks", BloodTuning.Base_Spirits_LightSpirit_LightBarrier_ChargeTicks);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.ShareRadius", BloodTuning.Base_Spirits_LightSpirit_LightBarrier_ShareRadius);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.DurationTicks", BloodTuning.Base_Spirits_LightSpirit_LightBarrier_DurationTicks);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.Cooldown", BloodTuning.Base_Spirits_LightSpirit_LightBarrier_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.DarkField", BloodTuning.Base_Spirits_LightSpirit_LightBarrier_DarkField);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.EffectLevel", BloodTuning.Base_Spirits_LightSpirit_LightBarrier_EffectLevel);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.ResistanceLevel", BloodTuning.Base_Spirits_LightSpirit_LightBarrier_ResistanceLevel);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.CompanionLevelCap", BloodTuning.Base_Spirits_LightSpirit_LightBarrier_CompanionLevelCap);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.DamageMultiplier", BloodTuning.Base_Spirits_LightSpirit_LightBarrier_DamageMultiplier);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.CompanionDamageStep", BloodTuning.Base_Spirits_LightSpirit_LightBarrier_CompanionDamageStep);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.CompanionDamageCap", BloodTuning.Base_Spirits_LightSpirit_LightBarrier_CompanionDamageCap);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.FieldRadius", BloodTuning.Base_Spirits_LightSpirit_LightBarrier_FieldRadius);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.Repel", BloodTuning.Base_Spirits_LightSpirit_LightBarrier_Repel);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBarrier.Damage", BloodTuning.Base_Spirits_LightSpirit_LightBarrier_Damage);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Overtake.Enabled", BloodTuning.Base_Spirits_DarkSpirit_Combo_Overtake_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Overtake.Range", BloodTuning.Base_Spirits_DarkSpirit_Combo_Overtake_Range);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Overtake.SelectionRange", BloodTuning.Base_Spirits_DarkSpirit_Combo_Overtake_SelectionRange);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Overtake.TargetRange", BloodTuning.Base_Spirits_DarkSpirit_Combo_Overtake_TargetRange);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Overtake.Duration", BloodTuning.Base_Spirits_DarkSpirit_Combo_Overtake_Duration);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Overtake.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_Combo_Overtake_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.Enabled", BloodTuning.Base_Spirits_LightSpirit_Wish2_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.Cooldown", BloodTuning.Base_Spirits_LightSpirit_Wish2_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.ChargeTime", BloodTuning.Base_Spirits_LightSpirit_Wish2_ChargeTime);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.WaitDuration", BloodTuning.Base_Spirits_LightSpirit_Wish2_WaitDuration);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.AbsorptionHealthRatio", BloodTuning.Base_Spirits_LightSpirit_Wish2_AbsorptionHealthRatio);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.HealthBoostDuration", BloodTuning.Base_Spirits_LightSpirit_Wish2_HealthBoostDuration);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.HealthBoostPower", BloodTuning.Base_Spirits_LightSpirit_Wish2_HealthBoostPower);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.RegenerationDuration", BloodTuning.Base_Spirits_LightSpirit_Wish2_RegenerationDuration);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.RegenerationPower", BloodTuning.Base_Spirits_LightSpirit_Wish2_RegenerationPower);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.WishDuration", BloodTuning.Base_Spirits_LightSpirit_Wish2_WishDuration);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish2.Healing", BloodTuning.Base_Spirits_LightSpirit_Wish2_Healing);
        config.addDefault("Abilities.Spirits.Neutral.EnergyScreech.Enabled", BloodTuning.Base_Spirits_Neutral_EnergyScreech_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.EnergyScreech.Range", BloodTuning.Base_Spirits_Neutral_EnergyScreech_Range);
        config.addDefault("Abilities.Spirits.Neutral.EnergyScreech.ConeAngle", BloodTuning.Base_Spirits_Neutral_EnergyScreech_ConeAngle);
        config.addDefault("Abilities.Spirits.Neutral.EnergyScreech.Damage", BloodTuning.Base_Spirits_Neutral_EnergyScreech_Damage);
        config.addDefault("Abilities.Spirits.Neutral.EnergyScreech.Experience", BloodTuning.Base_Spirits_Neutral_EnergyScreech_Experience);
        config.addDefault("Abilities.Spirits.Neutral.EnergyScreech.PulseTicks", BloodTuning.Base_Spirits_Neutral_EnergyScreech_PulseTicks);
        config.addDefault("Abilities.Spirits.Neutral.EnergyScreech.Cooldown", BloodTuning.Base_Spirits_Neutral_EnergyScreech_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.Lumen.Enabled", BloodTuning.Base_Spirits_LightSpirit_Lumen_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.Lumen.Cooldown", BloodTuning.Base_Spirits_LightSpirit_Lumen_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.Lumen.Range", BloodTuning.Base_Spirits_LightSpirit_Lumen_Range);
        config.addDefault("Abilities.Spirits.LightSpirit.Lumen.MobDamage", BloodTuning.Base_Spirits_LightSpirit_Lumen_MobDamage);
        config.addDefault("Abilities.Spirits.LightSpirit.Lumen.PlayerDamage", BloodTuning.Base_Spirits_LightSpirit_Lumen_PlayerDamage);
        config.addDefault("Abilities.Spirits.LightSpirit.Lumen.SaturationMultiplier", BloodTuning.Base_Spirits_LightSpirit_Lumen_SaturationMultiplier);
        config.addDefault("Abilities.Spirits.Neutral.MomentumExchange.Enabled", BloodTuning.Base_Spirits_Neutral_MomentumExchange_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.MomentumExchange.Range", BloodTuning.Base_Spirits_Neutral_MomentumExchange_Range);
        config.addDefault("Abilities.Spirits.Neutral.MomentumExchange.MaximumSpeed", BloodTuning.Base_Spirits_Neutral_MomentumExchange_MaximumSpeed);
        config.addDefault("Abilities.Spirits.Neutral.MomentumExchange.MaximumVertical", BloodTuning.Base_Spirits_Neutral_MomentumExchange_MaximumVertical);
        config.addDefault("Abilities.Spirits.Neutral.MomentumExchange.SelectionTimeoutTicks", BloodTuning.Base_Spirits_Neutral_MomentumExchange_SelectionTimeoutTicks);
        config.addDefault("Abilities.Spirits.Neutral.MomentumExchange.Cooldown", BloodTuning.Base_Spirits_Neutral_MomentumExchange_Cooldown);
        config.addDefault("Abilities.Spirits.Neutral.Scale.Enabled", BloodTuning.Base_Spirits_Neutral_Scale_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.Scale.Cooldown", BloodTuning.Base_Spirits_Neutral_Scale_Cooldown);
        config.addDefault("Abilities.Spirits.Neutral.Scale.Range", BloodTuning.Base_Spirits_Neutral_Scale_Range);
        config.addDefault("Abilities.Spirits.Neutral.Scale.Step", BloodTuning.Base_Spirits_Neutral_Scale_Step);
        config.addDefault("Abilities.Spirits.Neutral.Scale.HealthCost", BloodTuning.Base_Spirits_Neutral_Scale_HealthCost);
        config.addDefault("Abilities.Spirits.Neutral.Scale.FoodCost", BloodTuning.Base_Spirits_Neutral_Scale_FoodCost);
        config.addDefault("Language.Abilities.Spirit.Scale.Description", "Permanently grow or shrink ordinary mobs between half and double size. Each step costs one health and one food point by default.");
        config.addDefault("Language.Abilities.Spirit.Scale.Instructions", "Punch an ordinary mob to grow it. Hold Sneak and punch to shrink it. Players, bosses and NPCs cannot be resized.");
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.Enabled", BloodTuning.Base_Spirits_Neutral_SelfScale_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.GrowthTicks", BloodTuning.Base_Spirits_Neutral_SelfScale_GrowthTicks);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.ShrinkTicks", BloodTuning.Base_Spirits_Neutral_SelfScale_ShrinkTicks);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.JumpVelocity", BloodTuning.Base_Spirits_Neutral_SelfScale_JumpVelocity);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.JumpCooldown", BloodTuning.Base_Spirits_Neutral_SelfScale_JumpCooldown);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.ImpactRadius", BloodTuning.Base_Spirits_Neutral_SelfScale_ImpactRadius);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.ImpactDamage", BloodTuning.Base_Spirits_Neutral_SelfScale_ImpactDamage);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.BreakWindupTicks", BloodTuning.Base_Spirits_Neutral_SelfScale_BreakWindupTicks);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.BreakRange", BloodTuning.Base_Spirits_Neutral_SelfScale_BreakRange);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.BreakDamage", BloodTuning.Base_Spirits_Neutral_SelfScale_BreakDamage);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.BreakCooldown", BloodTuning.Base_Spirits_Neutral_SelfScale_BreakCooldown);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.BeamChargeTicks", BloodTuning.Base_Spirits_Neutral_SelfScale_BeamChargeTicks);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.BeamDurationTicks", BloodTuning.Base_Spirits_Neutral_SelfScale_BeamDurationTicks);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.BeamRange", BloodTuning.Base_Spirits_Neutral_SelfScale_BeamRange);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.BeamDamage", BloodTuning.Base_Spirits_Neutral_SelfScale_BeamDamage);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.BeamCooldown", BloodTuning.Base_Spirits_Neutral_SelfScale_BeamCooldown);
        config.addDefault("Abilities.Spirits.Neutral.SelfScale.Cooldown", BloodTuning.Base_Spirits_Neutral_SelfScale_Cooldown);
        config.addDefault("Language.Abilities.Spirit.SelfScale.Description", "Become a giant or a tiny, harmless wanderer. At full size use Jump, Break or Synergize; stored growth powers EnergyRelease.");
        config.addDefault("Language.Abilities.Spirit.SelfScale.Instructions", "Punch to enter. Slots: 1 Huge, 2 Jump, 3 Break, 4 Synergize, 5 EnergyRelease, 6 Tiny, 7 Exit. Huge and Tiny act on selection. Hold Sneak for EnergyRelease; punch to use Jump, Break, Synergize or Exit.");
        config.addDefault("Abilities.Spirits.Neutral.Agility2.Enabled", BloodTuning.Base_Spirits_Neutral_Agility2_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.Agility2.SoarDurationTicks", BloodTuning.Base_Spirits_Neutral_Agility2_SoarDurationTicks);
        config.addDefault("Abilities.Spirits.Neutral.Agility2.DashSpeed", BloodTuning.Base_Spirits_Neutral_Agility2_DashSpeed);
        config.addDefault("Abilities.Spirits.Neutral.Agility2.SoarSpeed", BloodTuning.Base_Spirits_Neutral_Agility2_SoarSpeed);
        config.addDefault("Abilities.Spirits.Neutral.Agility2.DashCooldown", BloodTuning.Base_Spirits_Neutral_Agility2_DashCooldown);
        config.addDefault("Abilities.Spirits.Neutral.Agility2.SoarCooldown", BloodTuning.Base_Spirits_Neutral_Agility2_SoarCooldown);
        config.addDefault("Language.Abilities.Spirit.Agility2.Description", "Dash along your aim or steer a sustained flight. Dash and flight recover separately.");
        config.addDefault("Language.Abilities.Spirit.Agility2.Instructions", "Left-click to dash. Hold sneak to soar and release sneak to stop.");
        config.addDefault("Abilities.Spirits.Neutral.Float2.Enabled", BloodTuning.Base_Spirits_Neutral_Float2_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.Float2.DurationTicks", BloodTuning.Base_Spirits_Neutral_Float2_DurationTicks);
        config.addDefault("Abilities.Spirits.Neutral.Float2.Amplifier", BloodTuning.Base_Spirits_Neutral_Float2_Amplifier);
        config.addDefault("Abilities.Spirits.Neutral.Float2.Cooldown", BloodTuning.Base_Spirits_Neutral_Float2_Cooldown);
        config.addDefault("Abilities.Spirits.DarkSpirit.MaliceStance.Enabled", BloodTuning.Base_Spirits_DarkSpirit_MaliceStance_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.MaliceStance.Range", BloodTuning.Base_Spirits_DarkSpirit_MaliceStance_Range);
        config.addDefault("Abilities.Spirits.DarkSpirit.MaliceStance.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_MaliceStance_Cooldown);
        config.addDefault("Abilities.Spirits.DarkSpirit.Echoes.Enabled", BloodTuning.Base_Spirits_DarkSpirit_Echoes_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.Echoes.ChargeTime", BloodTuning.Base_Spirits_DarkSpirit_Echoes_ChargeTime);
        config.addDefault("Abilities.Spirits.DarkSpirit.Echoes.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_Echoes_Cooldown);
        config.addDefault("Abilities.Spirits.DarkSpirit.Echoes.Range", BloodTuning.Base_Spirits_DarkSpirit_Echoes_Range);
        config.addDefault("Abilities.Spirits.DarkSpirit.Echoes.DarknessTicks", BloodTuning.Base_Spirits_DarkSpirit_Echoes_DarknessTicks);
        config.addDefault("Abilities.Spirits.DarkSpirit.Sap.Enabled", BloodTuning.Base_Spirits_DarkSpirit_Sap_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.Sap.Radius", BloodTuning.Base_Spirits_DarkSpirit_Sap_Radius);
        config.addDefault("Abilities.Spirits.DarkSpirit.Sap.GrowthTicks", BloodTuning.Base_Spirits_DarkSpirit_Sap_GrowthTicks);
        config.addDefault("Abilities.Spirits.DarkSpirit.Sap.DamagePerSecond", BloodTuning.Base_Spirits_DarkSpirit_Sap_DamagePerSecond);
        config.addDefault("Abilities.Spirits.DarkSpirit.Sap.HungerIntervalTicks", BloodTuning.Base_Spirits_DarkSpirit_Sap_HungerIntervalTicks);
        config.addDefault("Abilities.Spirits.DarkSpirit.Sap.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_Sap_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.LightDome.Enabled", BloodTuning.Base_Spirits_LightSpirit_LightDome_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.LightDome.Radius", BloodTuning.Base_Spirits_LightSpirit_LightDome_Radius);
        config.addDefault("Abilities.Spirits.LightSpirit.LightDome.GrowthTicks", BloodTuning.Base_Spirits_LightSpirit_LightDome_GrowthTicks);
        config.addDefault("Abilities.Spirits.LightSpirit.LightDome.Cooldown", BloodTuning.Base_Spirits_LightSpirit_LightDome_Cooldown);
        config.addDefault("Language.Abilities.LightSpirit.EnergyTransfer.Description", "Donate stamina to a player in sight. The transfer loses some energy and leaves you a reserve.");
        config.addDefault("Language.Abilities.LightSpirit.EnergyTransfer.Instructions", "Aim at a player and hold sneak. Release sneak, change slots or break line of sight to stop.");
        config.addDefault("Abilities.Spirits.LightSpirit.EnergyTransfer.Enabled", BloodTuning.Base_Spirits_LightSpirit_EnergyTransfer_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.EnergyTransfer.Range", BloodTuning.Base_Spirits_LightSpirit_EnergyTransfer_Range);
        config.addDefault("Abilities.Spirits.LightSpirit.EnergyTransfer.TransferPerSecond", BloodTuning.Base_Spirits_LightSpirit_EnergyTransfer_TransferPerSecond);
        config.addDefault("Abilities.Spirits.LightSpirit.EnergyTransfer.Efficiency", BloodTuning.Base_Spirits_LightSpirit_EnergyTransfer_Efficiency);
        config.addDefault("Abilities.Spirits.LightSpirit.EnergyTransfer.Reserve", BloodTuning.Base_Spirits_LightSpirit_EnergyTransfer_Reserve);
        config.addDefault("Abilities.Spirits.LightSpirit.EnergyTransfer.MaximumDonation", BloodTuning.Base_Spirits_LightSpirit_EnergyTransfer_MaximumDonation);
        config.addDefault("Abilities.Spirits.LightSpirit.EnergyTransfer.Cooldown", BloodTuning.Base_Spirits_LightSpirit_EnergyTransfer_Cooldown);
        config.addDefault("Abilities.Spirits.Neutral.SpiritTether.Enabled", BloodTuning.Base_Spirits_Neutral_SpiritTether_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.SpiritTether.Range", config.getDouble("Abilities.Spirits.Spirit.SpiritTether.Range", BloodTuning.Read_Spirits_Spirit_SpiritTether_Range_2));
        config.addDefault("Abilities.Spirits.Neutral.SpiritTether.ChargeTime", BloodTuning.Base_Spirits_Neutral_SpiritTether_ChargeTime);
        config.addDefault("Abilities.Spirits.Neutral.SpiritTether.Cooldown", BloodTuning.Base_Spirits_Neutral_SpiritTether_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.LightTether.Enabled", BloodTuning.Base_Spirits_LightSpirit_LightTether_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.LightTether.Range", BloodTuning.Base_Spirits_LightSpirit_LightTether_Range);
        config.addDefault("Abilities.Spirits.LightSpirit.LightTether.ChargeTime", BloodTuning.Base_Spirits_LightSpirit_LightTether_ChargeTime);
        config.addDefault("Abilities.Spirits.LightSpirit.LightTether.Cooldown", BloodTuning.Base_Spirits_LightSpirit_LightTether_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.LightTether.Effects", java.util.List.of("regeneration1"));
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkTether.Enabled", BloodTuning.Base_Spirits_DarkSpirit_DarkTether_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkTether.Range", BloodTuning.Base_Spirits_DarkSpirit_DarkTether_Range);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkTether.ChargeTime", BloodTuning.Base_Spirits_DarkSpirit_DarkTether_ChargeTime);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkTether.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_DarkTether_Cooldown);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkTether.Effects", java.util.List.of("resistance1"));
        config.addDefault("Abilities.Spirits.Primal.PrimalLightTether.Enabled", BloodTuning.Base_Spirits_Primal_PrimalLightTether_Enabled);
        config.addDefault("Abilities.Spirits.Primal.PrimalLightTether.Range", BloodTuning.Base_Spirits_Primal_PrimalLightTether_Range);
        config.addDefault("Abilities.Spirits.Primal.PrimalLightTether.ChargeTime", BloodTuning.Base_Spirits_Primal_PrimalLightTether_ChargeTime);
        config.addDefault("Abilities.Spirits.Primal.PrimalLightTether.Cooldown", BloodTuning.Base_Spirits_Primal_PrimalLightTether_Cooldown);
        config.addDefault("Abilities.Spirits.Primal.PrimalLightTether.SelectionRange", BloodTuning.Base_Spirits_Primal_PrimalLightTether_SelectionRange);
        config.addDefault("Abilities.Spirits.Primal.PrimalLightTether.Effects", java.util.List.of("regeneration1"));
        config.addDefault("Abilities.Spirits.Primal.PrimalDarkTether.Enabled", BloodTuning.Base_Spirits_Primal_PrimalDarkTether_Enabled);
        config.addDefault("Abilities.Spirits.Primal.PrimalDarkTether.Range", BloodTuning.Base_Spirits_Primal_PrimalDarkTether_Range);
        config.addDefault("Abilities.Spirits.Primal.PrimalDarkTether.ChargeTime", BloodTuning.Base_Spirits_Primal_PrimalDarkTether_ChargeTime);
        config.addDefault("Abilities.Spirits.Primal.PrimalDarkTether.Cooldown", BloodTuning.Base_Spirits_Primal_PrimalDarkTether_Cooldown);
        config.addDefault("Abilities.Spirits.Primal.PrimalDarkTether.SelectionRange", BloodTuning.Base_Spirits_Primal_PrimalDarkTether_SelectionRange);
        config.addDefault("Abilities.Spirits.Primal.PrimalDarkTether.Effects", java.util.List.of("wither1"));

        config.addDefault("Abilities.Spirits.Primal.Exchange.Enabled", BloodTuning.Base_Spirits_Primal_Exchange_Enabled);
        config.addDefault("Abilities.Spirits.Primal.Exchange.Cooldown", BloodTuning.Base_Spirits_Primal_Exchange_Cooldown);

        config.addDefault("Abilities.Spirits.LightSpirit.LightAgility.Enabled", BloodTuning.Base_Spirits_LightSpirit_LightAgility_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.LightAgility.LightDash.Cooldown", BloodTuning.Base_Spirits_LightSpirit_LightAgility_LightDash_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.LightAgility.LightDash.Distance", BloodTuning.Base_Spirits_LightSpirit_LightAgility_LightDash_Distance);
        config.addDefault("Abilities.Spirits.LightSpirit.LightAgility.LightSoar.Cooldown", BloodTuning.Base_Spirits_LightSpirit_LightAgility_LightSoar_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.LightAgility.LightSoar.Duration", BloodTuning.Base_Spirits_LightSpirit_LightAgility_LightSoar_Duration);
        config.addDefault("Abilities.Spirits.LightSpirit.LightAgility.LightSoar.Speed", BloodTuning.Base_Spirits_LightSpirit_LightAgility_LightSoar_Speed);

        config.addDefault("Abilities.Spirits.DarkSpirit.DarkAgility.Enabled", BloodTuning.Base_Spirits_DarkSpirit_DarkAgility_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkAgility.DarkDash.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_DarkAgility_DarkDash_Cooldown);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkAgility.DarkDash.Distance", BloodTuning.Base_Spirits_DarkSpirit_DarkAgility_DarkDash_Distance);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkAgility.DarkSoar.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_DarkAgility_DarkSoar_Cooldown);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkAgility.DarkSoar.Duration", BloodTuning.Base_Spirits_DarkSpirit_DarkAgility_DarkSoar_Duration);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkAgility.DarkSoar.Speed", BloodTuning.Base_Spirits_DarkSpirit_DarkAgility_DarkSoar_Speed);
        
        config.addDefault("Abilities.Spirits.DarkSpirit.Berserker.Enabled", BloodTuning.Base_Spirits_DarkSpirit_Berserker_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.Berserker.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_Berserker_Cooldown);
        config.addDefault("Abilities.Spirits.DarkSpirit.Berserker.DurationTicks", BloodTuning.Base_Spirits_DarkSpirit_Berserker_DurationTicks);
        config.addDefault("Abilities.Spirits.DarkSpirit.Berserker.Distance", BloodTuning.Base_Spirits_DarkSpirit_Berserker_Distance);

        config.addDefault("Abilities.Spirits.Neutral.Possess.Enabled", BloodTuning.Base_Spirits_Neutral_Possess_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.Possess.Cooldown", BloodTuning.Base_Spirits_Neutral_Possess_Cooldown);
        config.addDefault("Abilities.Spirits.Neutral.Possess.Range", BloodTuning.Base_Spirits_Neutral_Possess_Range);
        config.addDefault("Abilities.Spirits.Neutral.Possess.MinDamage", BloodTuning.Base_Spirits_Neutral_Possess_MinDamage);
        config.addDefault("Abilities.Spirits.Neutral.Possess.MaxDamage", BloodTuning.Base_Spirits_Neutral_Possess_MaxDamage);
        config.addDefault("Abilities.Spirits.Neutral.Possess.FailureSelfDamage", BloodTuning.Base_Spirits_Neutral_Possess_FailureSelfDamage);
        referenceDefault(config, "Abilities.Spirits.Neutral.Possess.Duration", 2000, 60000);
        config.addDefault("Abilities.Spirits.Neutral.Possess.Speed", BloodTuning.Base_Spirits_Neutral_Possess_Speed);
        config.addDefault("Abilities.Spirits.Neutral.Possess.Durability", BloodTuning.Base_Spirits_Neutral_Possess_Durability);
        config.addDefault("Abilities.Spirits.Neutral.Possess.ChargeTime", BloodTuning.Base_Spirits_Neutral_Possess_ChargeTime);

        /*config.addDefault("Abilities.Spirits.Neutral.SpiritBlast.Enabled", BloodTuning.Base_Spirits_Neutral_SpiritBlast_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.SpiritBlast.Cooldown", BloodTuning.Base_Spirits_Neutral_SpiritBlast_Cooldown);
        config.addDefault("Abilities.Spirits.Neutral.SpiritBlast.Range", BloodTuning.Base_Spirits_Neutral_SpiritBlast_Range);
        config.addDefault("Abilities.Spirits.Neutral.SpiritBlast.Damage", BloodTuning.Base_Spirits_Neutral_SpiritBlast_Damage);
        config.addDefault("Abilities.Spirits.Neutral.SpiritBlast.MaxBlasts", BloodTuning.Base_Spirits_Neutral_SpiritBlast_MaxBlasts);
        config.addDefault("Abilities.Spirits.Neutral.SpiritBlast.Duration", BloodTuning.Base_Spirits_Neutral_SpiritBlast_Duration);
        config.addDefault("Abilities.Spirits.Neutral.SpiritBlast.Speed", BloodTuning.Base_Spirits_Neutral_SpiritBlast_Speed);
        config.addDefault("Abilities.Spirits.Neutral.SpiritBlast.Radius", BloodTuning.Base_Spirits_Neutral_SpiritBlast_Radius);
        config.addDefault("Abilities.Spirits.Neutral.SpiritBlast.CanRedirect", BloodTuning.Base_Spirits_Neutral_SpiritBlast_CanRedirect);
        config.addDefault("Abilities.Spirits.Neutral.SpiritBlast.CanAlwaysRedirect", BloodTuning.Base_Spirits_Neutral_SpiritBlast_CanAlwaysRedirect);
        */
        
        config.addDefault("Abilities.Spirits.Neutral.Passive.SpiritualBody.Enabled", BloodTuning.Base_Spirits_Neutral_Passive_SpiritualBody_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.Passive.SpiritualBody.FallDamageModifier", BloodTuning.Base_Spirits_Neutral_Passive_SpiritualBody_FallDamageModifier);
        
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.EtherealBody.Enabled", BloodTuning.Base_Spirits_DarkSpirit_Passive_EtherealBody_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.EtherealBody.FallDamageModifier", BloodTuning.Base_Spirits_DarkSpirit_Passive_EtherealBody_FallDamageModifier);
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.EtherealBody.AttackDamageModifier", BloodTuning.Base_Spirits_DarkSpirit_Passive_EtherealBody_AttackDamageModifier);
        
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.EphemeralBody.Enabled", BloodTuning.Base_Spirits_LightSpirit_Passive_EphemeralBody_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.EphemeralBody.FallDamageModifier", BloodTuning.Base_Spirits_LightSpirit_Passive_EphemeralBody_FallDamageModifier);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.EphemeralBody.MagicDamageModifier", BloodTuning.Base_Spirits_LightSpirit_Passive_EphemeralBody_MagicDamageModifier);
        
        config.addDefault("Abilities.Spirits.Neutral.Passive.EnergyVeil.Enabled", BloodTuning.Base_Spirits_Neutral_Passive_EnergyVeil_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.Passive.EnergyVeil.experienceMultiplier", BloodTuning.Base_Spirits_Neutral_Passive_EnergyVeil_experienceMultiplier);
        config.addDefault("Abilities.Spirits.Neutral.Passive.EnergyVeil.healthDivider", BloodTuning.Base_Spirits_Neutral_Passive_EnergyVeil_healthDivider);
        config.addDefault("Abilities.Spirits.Neutral.Passive.EnergyVeil.maxHPBonus", BloodTuning.Base_Spirits_Neutral_Passive_EnergyVeil_maxHPBonus);
        
        config.addDefault("Abilities.Spirits.Neutral.Vanish.Enabled", BloodTuning.Base_Spirits_Neutral_Vanish_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.Vanish.Cooldown", BloodTuning.Base_Spirits_Neutral_Vanish_Cooldown);
        config.addDefault("Abilities.Spirits.Neutral.Vanish.Duration", BloodTuning.Base_Spirits_Neutral_Vanish_Duration);
        referenceDefault(config, "Abilities.Spirits.Neutral.Vanish.ChargeTime", 1, 50);
        config.addDefault("Abilities.Spirits.Neutral.Vanish.Range", BloodTuning.Base_Spirits_Neutral_Vanish_Range);
        config.addDefault("Abilities.Spirits.Neutral.Vanish.Radius", BloodTuning.Base_Spirits_Neutral_Vanish_Radius);
        config.addDefault("Abilities.Spirits.Neutral.Vanish.ParticleFrequency", BloodTuning.Base_Spirits_Neutral_Vanish_ParticleFrequency);
        config.addDefault("Abilities.Spirits.Neutral.Vanish.RemoveFire", BloodTuning.Base_Spirits_Neutral_Vanish_RemoveFire);
        config.addDefault("Abilities.Spirits.Neutral.Vanish.DivideRange.Enabled", BloodTuning.Base_Spirits_Neutral_Vanish_DivideRange_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.Vanish.DivideRange.HealthRequired", BloodTuning.Base_Spirits_Neutral_Vanish_DivideRange_HealthRequired);
        config.addDefault("Abilities.Spirits.Neutral.Vanish.DivideRange.DivideFactor", BloodTuning.Base_Spirits_Neutral_Vanish_DivideRange_DivideFactor);

        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Enabled", BloodTuning.Base_Spirits_LightSpirit_Alleviate_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.StrengthEnabled", BloodTuning.Base_Spirits_LightSpirit_Alleviate_StrengthEnabled);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Others.Cooldown", BloodTuning.Base_Spirits_LightSpirit_Alleviate_Others_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Others.Range", BloodTuning.Base_Spirits_LightSpirit_Alleviate_Others_Range);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Others.PotionInterval", BloodTuning.Base_Spirits_LightSpirit_Alleviate_Others_PotionInterval);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Others.HealInterval", BloodTuning.Base_Spirits_LightSpirit_Alleviate_Others_HealInterval);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Others.SelfDamage", BloodTuning.Base_Spirits_LightSpirit_Alleviate_Others_SelfDamage);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Others.Healing", BloodTuning.Base_Spirits_LightSpirit_Alleviate_Others_Healing);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Others.ChannelTicks", BloodTuning.Base_Spirits_LightSpirit_Alleviate_Others_ChannelTicks);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Self.ChannelTicks", BloodTuning.Base_Spirits_LightSpirit_Alleviate_Self_ChannelTicks);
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
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Others.PotionDuration", BloodTuning.Base_Spirits_LightSpirit_Alleviate_Others_PotionDuration);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Others.PotionLevel", BloodTuning.Base_Spirits_LightSpirit_Alleviate_Others_PotionLevel);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Self.Cooldown", BloodTuning.Base_Spirits_LightSpirit_Alleviate_Self_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Self.ChargeTime", BloodTuning.Base_Spirits_LightSpirit_Alleviate_Self_ChargeTime);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Self.HealDuration", BloodTuning.Base_Spirits_LightSpirit_Alleviate_Self_HealDuration);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Self.NightVisionDuration", BloodTuning.Base_Spirits_LightSpirit_Alleviate_Self_NightVisionDuration);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Self.RemoveNegativePotionEffects", BloodTuning.Base_Spirits_LightSpirit_Alleviate_Self_RemoveNegativePotionEffects);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Self.PotionDuration", BloodTuning.Base_Spirits_LightSpirit_Alleviate_Self_PotionDuration);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.Self.PotionLevel", BloodTuning.Base_Spirits_LightSpirit_Alleviate_Self_PotionLevel);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.ParticleColor.Red", BloodTuning.Base_Spirits_LightSpirit_Alleviate_ParticleColor_Red);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.ParticleColor.Green", BloodTuning.Base_Spirits_LightSpirit_Alleviate_ParticleColor_Green);
        config.addDefault("Abilities.Spirits.LightSpirit.Alleviate.ParticleColor.Blue", BloodTuning.Base_Spirits_LightSpirit_Alleviate_ParticleColor_Blue);


        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.Enabled", BloodTuning.Base_Spirits_LightSpirit_LightBlast_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.Cooldown", BloodTuning.Base_Spirits_LightSpirit_LightBlast_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.Controllable", BloodTuning.Base_Spirits_LightSpirit_LightBlast_Controllable);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.Damage", BloodTuning.Base_Spirits_LightSpirit_LightBlast_Damage);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.Range", BloodTuning.Base_Spirits_LightSpirit_LightBlast_Range);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.SelectionDuration", BloodTuning.Base_Spirits_LightSpirit_LightBlast_SelectionDuration);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.PotionDuration", BloodTuning.Base_Spirits_LightSpirit_LightBlast_PotionDuration);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.PotionPower", BloodTuning.Base_Spirits_LightSpirit_LightBlast_PotionPower);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.FirstBlastSpeed", BloodTuning.Base_Spirits_LightSpirit_LightBlast_FirstBlastSpeed);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.SecondBlastSpeed", BloodTuning.Base_Spirits_LightSpirit_LightBlast_SecondBlastSpeed);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBlast.BlastRadius", BloodTuning.Base_Spirits_LightSpirit_LightBlast_BlastRadius);

        config.addDefault("Abilities.Spirits.LightSpirit.Orb.GraceTime", BloodTuning.Base_Spirits_LightSpirit_Orb_GraceTime);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.Enabled", BloodTuning.Base_Spirits_LightSpirit_Orb_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.Cooldown", BloodTuning.Base_Spirits_LightSpirit_Orb_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.ChargeTime", BloodTuning.Base_Spirits_LightSpirit_Orb_ChargeTime);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.Duration", BloodTuning.Base_Spirits_LightSpirit_Orb_Duration);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.WarmUpTime", BloodTuning.Base_Spirits_LightSpirit_Orb_WarmUpTime);
        if (config.getInt("ConfigVersion.WildsOrb", 0) < 1) {
            String warmUp = "Abilities.Spirits.LightSpirit.Orb.WarmUpTime";
            if (config.contains(warmUp, true) && config.get(warmUp) instanceof Number oldWarmUp
                    && (oldWarmUp.doubleValue() == 10.0 || oldWarmUp.doubleValue() == 50.0)) {
                config.set(warmUp, 500);
            }
            config.set("ConfigVersion.WildsOrb", 1);
        }
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.ExpansionTicks", BloodTuning.Base_Spirits_LightSpirit_Orb_ExpansionTicks);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.Damage", BloodTuning.Base_Spirits_LightSpirit_Orb_Damage);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.PlaceRange", BloodTuning.Base_Spirits_LightSpirit_Orb_PlaceRange);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.DetonateRange", BloodTuning.Base_Spirits_LightSpirit_Orb_DetonateRange);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.EffectRange", BloodTuning.Base_Spirits_LightSpirit_Orb_EffectRange);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.BlindnessDuration", BloodTuning.Base_Spirits_LightSpirit_Orb_BlindnessDuration);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.NauseaDuration", BloodTuning.Base_Spirits_LightSpirit_Orb_NauseaDuration);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.PotionPower", BloodTuning.Base_Spirits_LightSpirit_Orb_PotionPower);
        config.addDefault("Abilities.Spirits.LightSpirit.Orb.RequireGround", BloodTuning.Base_Spirits_LightSpirit_Orb_RequireGround);

        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Enabled", BloodTuning.Base_Spirits_LightSpirit_Shelter_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.RemoveOnDamage", BloodTuning.Base_Spirits_LightSpirit_Shelter_RemoveOnDamage);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Duration", BloodTuning.Base_Spirits_LightSpirit_Shelter_Duration);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.DarkSpiritDamage", BloodTuning.Base_Spirits_LightSpirit_Shelter_DarkSpiritDamage);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.HostileMobDamage", BloodTuning.Base_Spirits_LightSpirit_Shelter_HostileMobDamage);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.DamageAll", BloodTuning.Base_Spirits_LightSpirit_Shelter_DamageAll);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Others.ClickDelay", BloodTuning.Base_Spirits_LightSpirit_Shelter_Others_ClickDelay);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Others.Cooldown", BloodTuning.Base_Spirits_LightSpirit_Shelter_Others_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Self.Cooldown", BloodTuning.Base_Spirits_LightSpirit_Shelter_Self_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Others.Radius", BloodTuning.Base_Spirits_LightSpirit_Shelter_Others_Radius);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Self.Radius", BloodTuning.Base_Spirits_LightSpirit_Shelter_Self_Radius);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Others.KnockbackPower", BloodTuning.Base_Spirits_LightSpirit_Shelter_Others_KnockbackPower);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Self.KnockbackPower", BloodTuning.Base_Spirits_LightSpirit_Shelter_Self_KnockbackPower);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Others.Range", BloodTuning.Base_Spirits_LightSpirit_Shelter_Others_Range);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.RemoveIfFarAway.Enabled", BloodTuning.Base_Spirits_LightSpirit_Shelter_RemoveIfFarAway_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.RemoveIfFarAway.Range", BloodTuning.Base_Spirits_LightSpirit_Shelter_RemoveIfFarAway_Range);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Self.BlockArrows", BloodTuning.Base_Spirits_LightSpirit_Shelter_Self_BlockArrows);
        config.addDefault("Abilities.Spirits.LightSpirit.Shelter.Others.BlockArrows", BloodTuning.Base_Spirits_LightSpirit_Shelter_Others_BlockArrows);

        config.addDefault("Abilities.Spirits.LightSpirit.LightShot.Enabled", BloodTuning.Base_Spirits_LightSpirit_LightShot_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.LightShot.BlockDisplays", BloodTuning.Base_Spirits_LightSpirit_LightShot_BlockDisplays);
        config.addDefault("Abilities.Spirits.LightSpirit.LightShot.Cooldown", BloodTuning.Base_Spirits_LightSpirit_LightShot_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.LightShot.Range", BloodTuning.Base_Spirits_LightSpirit_LightShot_Range);
        config.addDefault("Abilities.Spirits.LightSpirit.LightShot.Radius", BloodTuning.Base_Spirits_LightSpirit_LightShot_Radius);
        config.addDefault("Abilities.Spirits.LightSpirit.LightShot.AoeRadius", BloodTuning.Base_Spirits_LightSpirit_LightShot_AoeRadius);
        config.addDefault("Abilities.Spirits.LightSpirit.LightShot.PotionDuration", BloodTuning.Base_Spirits_LightSpirit_LightShot_PotionDuration);
        config.addDefault("Abilities.Spirits.LightSpirit.LightShot.SelfDamage", BloodTuning.Base_Spirits_LightSpirit_LightShot_SelfDamage);
        

        config.addDefault("Abilities.Spirits.Water.Purify.MaximumHealthRatio", BloodTuning.Base_Spirits_Water_Purify_MaximumHealthRatio);
        config.addDefault("Abilities.Spirits.Water.Purify.PlayerPotionDuration", BloodTuning.Base_Spirits_Water_Purify_PlayerPotionDuration);
        config.addDefault("Abilities.Spirits.Water.Purify.PlayerPotionLevel", BloodTuning.Base_Spirits_Water_Purify_PlayerPotionLevel);
        config.addDefault("Abilities.Spirits.Water.Purify.Enabled", BloodTuning.Base_Spirits_Water_Purify_Enabled);
        config.addDefault("Abilities.Spirits.Water.Purify.Cooldown", BloodTuning.Base_Spirits_Water_Purify_Cooldown);
        config.addDefault("Abilities.Spirits.Water.Purify.Duration", BloodTuning.Base_Spirits_Water_Purify_Duration);
        config.addDefault("Abilities.Spirits.Water.Purify.Range", BloodTuning.Base_Spirits_Water_Purify_Range);
        config.addDefault("Abilities.Spirits.Water.Purify.PotionDuration", BloodTuning.Base_Spirits_Water_Purify_PotionDuration);
        config.addDefault("Abilities.Spirits.Water.Purify.PotionLevel", BloodTuning.Base_Spirits_Water_Purify_PotionLevel);
        config.addDefault("Abilities.Spirits.Water.Purify.SetElement", BloodTuning.Base_Spirits_Water_Purify_SetElement);

        config.addDefault("Abilities.Spirits.Water.Corrupt.Damage", BloodTuning.Base_Spirits_Water_Corrupt_Damage);
        config.addDefault("Abilities.Spirits.Water.Corrupt.MaximumHealthRatio", BloodTuning.Base_Spirits_Water_Corrupt_MaximumHealthRatio);
        config.addDefault("Abilities.Spirits.Water.Corrupt.PlayerPotionDuration", BloodTuning.Base_Spirits_Water_Corrupt_PlayerPotionDuration);
        config.addDefault("Abilities.Spirits.Water.Corrupt.PlayerPotionLevel", BloodTuning.Base_Spirits_Water_Corrupt_PlayerPotionLevel);
        config.addDefault("Abilities.Spirits.Water.Corrupt.PlayerDamage", BloodTuning.Base_Spirits_Water_Corrupt_PlayerDamage);
        config.addDefault("Abilities.Spirits.Water.Corrupt.Enabled", BloodTuning.Base_Spirits_Water_Corrupt_Enabled);
        config.addDefault("Abilities.Spirits.Water.Corrupt.Cooldown", BloodTuning.Base_Spirits_Water_Corrupt_Cooldown);
        config.addDefault("Abilities.Spirits.Water.Corrupt.Duration", BloodTuning.Base_Spirits_Water_Corrupt_Duration);
        config.addDefault("Abilities.Spirits.Water.Corrupt.Range", BloodTuning.Base_Spirits_Water_Corrupt_Range);
        config.addDefault("Abilities.Spirits.Water.Corrupt.PotionDuration", BloodTuning.Base_Spirits_Water_Corrupt_PotionDuration);
        config.addDefault("Abilities.Spirits.Water.Corrupt.PotionLevel", BloodTuning.Base_Spirits_Water_Corrupt_PotionLevel);
        config.addDefault("Abilities.Spirits.Water.Corrupt.SetElement", BloodTuning.Base_Spirits_Water_Corrupt_SetElement);
        
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.AllowFreeAim", BloodTuning.Base_Spirits_DarkSpirit_Intoxicate_AllowFreeAim);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Enabled", BloodTuning.Base_Spirits_DarkSpirit_Intoxicate_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_Intoxicate_Cooldown);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Range", BloodTuning.Base_Spirits_DarkSpirit_Intoxicate_Range);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.PotionInterval", BloodTuning.Base_Spirits_DarkSpirit_Intoxicate_PotionInterval);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.HarmInterval", BloodTuning.Base_Spirits_DarkSpirit_Intoxicate_HarmInterval);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.SelfDamage", BloodTuning.Base_Spirits_DarkSpirit_Intoxicate_SelfDamage);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.BlastSpeed", BloodTuning.Base_Spirits_DarkSpirit_Intoxicate_BlastSpeed);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.PulseIntervalTicks", BloodTuning.Base_Spirits_DarkSpirit_Intoxicate_PulseIntervalTicks);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.WitherTicks", BloodTuning.Base_Spirits_DarkSpirit_Intoxicate_Potions_WitherTicks);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.HungerTicks", BloodTuning.Base_Spirits_DarkSpirit_Intoxicate_Potions_HungerTicks);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.NauseaTicks", BloodTuning.Base_Spirits_DarkSpirit_Intoxicate_Potions_NauseaTicks);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.ParticleColor.Red", BloodTuning.Base_Spirits_DarkSpirit_Intoxicate_ParticleColor_Red);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.ParticleColor.Green", BloodTuning.Base_Spirits_DarkSpirit_Intoxicate_ParticleColor_Green);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.ParticleColor.Blue", BloodTuning.Base_Spirits_DarkSpirit_Intoxicate_ParticleColor_Blue);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.WitherDuration", BloodTuning.Base_Spirits_DarkSpirit_Intoxicate_Potions_WitherDuration);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.WitherPower", BloodTuning.Base_Spirits_DarkSpirit_Intoxicate_Potions_WitherPower);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.HungerDuration", BloodTuning.Base_Spirits_DarkSpirit_Intoxicate_Potions_HungerDuration);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.HungerPower", BloodTuning.Base_Spirits_DarkSpirit_Intoxicate_Potions_HungerPower);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.ConfusionDuration", BloodTuning.Base_Spirits_DarkSpirit_Intoxicate_Potions_ConfusionDuration);
        config.addDefault("Abilities.Spirits.DarkSpirit.Intoxicate.Potions.ConfusionPower", BloodTuning.Base_Spirits_DarkSpirit_Intoxicate_Potions_ConfusionPower);

        config.addDefault("Abilities.Spirits.DarkSpirit.Shackle.Enabled", BloodTuning.Base_Spirits_DarkSpirit_Shackle_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.Shackle.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_Shackle_Cooldown);
        config.addDefault("Abilities.Spirits.DarkSpirit.Shackle.Duration", BloodTuning.Base_Spirits_DarkSpirit_Shackle_Duration);
        config.addDefault("Abilities.Spirits.DarkSpirit.Shackle.Range", BloodTuning.Base_Spirits_DarkSpirit_Shackle_Range);
        config.addDefault("Abilities.Spirits.DarkSpirit.Shackle.Radius", BloodTuning.Base_Spirits_DarkSpirit_Shackle_Radius);

        config.addDefault("Abilities.Spirits.Neutral.Swap.Enabled", BloodTuning.Base_Spirits_Neutral_Swap_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.Swap.Cooldown", BloodTuning.Base_Spirits_Neutral_Swap_Cooldown);
        config.addDefault("Abilities.Spirits.Neutral.Swap.Range", BloodTuning.Base_Spirits_Neutral_Swap_Range);
        config.addDefault("Abilities.Spirits.Neutral.Swap.Radius", BloodTuning.Base_Spirits_Neutral_Swap_Radius);
        config.addDefault("Abilities.Spirits.Neutral.Swap.Speed", BloodTuning.Base_Spirits_Neutral_Swap_Speed);   
        
        config.addDefault("Abilities.Spirits.Neutral.Paint.DrawInterval", BloodTuning.Base_Spirits_Neutral_Paint_DrawInterval);
        config.addDefault("Abilities.Spirits.Neutral.Paint.RenderInterval", BloodTuning.Base_Spirits_Neutral_Paint_RenderInterval);
        config.addDefault("Abilities.Spirits.Neutral.Paint.Range", BloodTuning.Base_Spirits_Neutral_Paint_Range);
        config.addDefault("Abilities.Spirits.Neutral.Paint.DustSize", BloodTuning.Base_Spirits_Neutral_Paint_DustSize);
        config.addDefault("Abilities.Spirits.Neutral.Paint.Enabled", BloodTuning.Base_Spirits_Neutral_Paint_Enabled);
        referenceDefault(config, "Abilities.Spirits.Neutral.Paint.Cooldown", 50, 0);
        config.addDefault("Abilities.Spirits.Neutral.Paint.Duration", BloodTuning.Base_Spirits_Neutral_Paint_Duration);
        
        config.addDefault("Abilities.Spirits.Neutral.Vortex.Enabled", BloodTuning.Base_Spirits_Neutral_Vortex_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.Vortex.Cooldown", BloodTuning.Base_Spirits_Neutral_Vortex_Cooldown);
        config.addDefault("Abilities.Spirits.Neutral.Vortex.Duration", BloodTuning.Base_Spirits_Neutral_Vortex_Duration);
        config.addDefault("Abilities.Spirits.Neutral.Vortex.Radius", BloodTuning.Base_Spirits_Neutral_Vortex_Radius);
        config.addDefault("Abilities.Spirits.Neutral.Vortex.Pull", BloodTuning.Base_Spirits_Neutral_Vortex_Pull);
        config.addDefault("Abilities.Spirits.Neutral.Vortex.EffectAmplifier", BloodTuning.Base_Spirits_Neutral_Vortex_EffectAmplifier);
        config.addDefault("Abilities.Spirits.Neutral.Vortex.EffectDuration", BloodTuning.Base_Spirits_Neutral_Vortex_EffectDuration);
        
        config.addDefault("Abilities.Spirits.DarkSpirit.Strike.Enabled", BloodTuning.Base_Spirits_DarkSpirit_Strike_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.Strike.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_Strike_Cooldown);
        config.addDefault("Abilities.Spirits.DarkSpirit.Strike.Range", BloodTuning.Base_Spirits_DarkSpirit_Strike_Range);
        config.addDefault("Abilities.Spirits.DarkSpirit.Strike.Damage", BloodTuning.Base_Spirits_DarkSpirit_Strike_Damage);
        config.addDefault("Abilities.Spirits.DarkSpirit.Strike.Radius", BloodTuning.Base_Spirits_DarkSpirit_Strike_Radius);
        config.addDefault("Abilities.Spirits.DarkSpirit.Strike.Speed", BloodTuning.Base_Spirits_DarkSpirit_Strike_Speed);

        //COMBOS

        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Enabled", BloodTuning.Base_Spirits_LightSpirit_Combo_Rejuvenate_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Cooldown", BloodTuning.Base_Spirits_LightSpirit_Combo_Rejuvenate_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Duration", BloodTuning.Base_Spirits_LightSpirit_Combo_Rejuvenate_Duration);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Radius", BloodTuning.Base_Spirits_LightSpirit_Combo_Rejuvenate_Radius);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Damage", BloodTuning.Base_Spirits_LightSpirit_Combo_Rejuvenate_Damage);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.RegenDuration", BloodTuning.Base_Spirits_LightSpirit_Combo_Rejuvenate_RegenDuration);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.RegenPower", BloodTuning.Base_Spirits_LightSpirit_Combo_Rejuvenate_RegenPower);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.EffectInterval", BloodTuning.Base_Spirits_LightSpirit_Combo_Rejuvenate_EffectInterval);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.HurtDarkSpirits", BloodTuning.Base_Spirits_LightSpirit_Combo_Rejuvenate_HurtDarkSpirits);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.HurtMonsters", BloodTuning.Base_Spirits_LightSpirit_Combo_Rejuvenate_HurtMonsters);

        config.addDefault("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.Enabled", BloodTuning.Base_Spirits_LightSpirit_Combo_RadiantCorruption_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.Cooldown", BloodTuning.Base_Spirits_LightSpirit_Combo_RadiantCorruption_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.Duration", BloodTuning.Base_Spirits_LightSpirit_Combo_RadiantCorruption_Duration);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.Radius", BloodTuning.Base_Spirits_LightSpirit_Combo_RadiantCorruption_Radius);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.EffectInterval", BloodTuning.Base_Spirits_LightSpirit_Combo_RadiantCorruption_EffectInterval);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.HurtDarkSpirits", BloodTuning.Base_Spirits_LightSpirit_Combo_RadiantCorruption_HurtDarkSpirits);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.HurtMonsters", BloodTuning.Base_Spirits_LightSpirit_Combo_RadiantCorruption_HurtMonsters);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.playerDamage", BloodTuning.Base_Spirits_LightSpirit_Combo_RadiantCorruption_playerDamage);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.radiantcorruptionMobDamage", BloodTuning.Base_Spirits_LightSpirit_Combo_RadiantCorruption_radiantcorruptionMobDamage);

        refreshStockHelp(config, "Language.Abilities.Spirit.Combo.TrueConnections.Description", "A companion with both a charged LightTether and DarkTether can use permitted basic air, water, earth and fire abilities while both links remain active.", "A companion linked by both LightTether and DarkTether can borrow enabled basic elements while both links hold. Normal ability permissions still apply. Up to 128 companions can connect at once.");
        config.addDefault("Language.Abilities.Spirit.Combo.TrueConnections.Instructions", "Connect LightTether and DarkTether to the same companion. This activates automatically; no extra input is needed.");
        config.addDefault("Abilities.Spirits.Neutral.Combo.TrueConnections.Enabled", BloodTuning.Base_Spirits_Neutral_Combo_TrueConnections_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.Combo.TrueConnections.Lend.Air", BloodTuning.Base_Spirits_Neutral_Combo_TrueConnections_Lend_Air);
        config.addDefault("Abilities.Spirits.Neutral.Combo.TrueConnections.Lend.Water", BloodTuning.Base_Spirits_Neutral_Combo_TrueConnections_Lend_Water);
        config.addDefault("Abilities.Spirits.Neutral.Combo.TrueConnections.Lend.Earth", BloodTuning.Base_Spirits_Neutral_Combo_TrueConnections_Lend_Earth);
        config.addDefault("Abilities.Spirits.Neutral.Combo.TrueConnections.Lend.Fire", BloodTuning.Base_Spirits_Neutral_Combo_TrueConnections_Lend_Fire);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.Enabled", BloodTuning.Base_Spirits_Neutral_Combo_Levitation_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.Cooldown", BloodTuning.Base_Spirits_Neutral_Combo_Levitation_Cooldown);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.Duration", BloodTuning.Base_Spirits_Neutral_Combo_Levitation_Duration);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.Range", BloodTuning.Base_Spirits_Neutral_Combo_Levitation_Range);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.FlightSpeed", BloodTuning.Base_Spirits_Neutral_Combo_Levitation_FlightSpeed);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.AllowedHealthLoss", BloodTuning.Base_Spirits_Neutral_Combo_Levitation_AllowedHealthLoss);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Agility.Enabled", BloodTuning.Base_Spirits_Neutral_Combo_Levitation_AbilityCooldownMultipliers_Agility_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Agility.Multiplier", BloodTuning.Base_Spirits_Neutral_Combo_Levitation_AbilityCooldownMultipliers_Agility_Multiplier);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Phase.Enabled", BloodTuning.Base_Spirits_Neutral_Combo_Levitation_AbilityCooldownMultipliers_Phase_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Phase.Multiplier", BloodTuning.Base_Spirits_Neutral_Combo_Levitation_AbilityCooldownMultipliers_Phase_Multiplier);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Levitation.Enabled", BloodTuning.Base_Spirits_Neutral_Combo_Levitation_AbilityCooldownMultipliers_Levitation_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Levitation.AbilityCooldownMultipliers.Levitation.Multiplier", BloodTuning.Base_Spirits_Neutral_Combo_Levitation_AbilityCooldownMultipliers_Levitation_Multiplier);

        config.addDefault("Abilities.Spirits.Neutral.Combo.Phase.Enabled", BloodTuning.Base_Spirits_Neutral_Combo_Phase_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Phase.CooldownMultiplier", BloodTuning.Base_Spirits_Neutral_Combo_Phase_CooldownMultiplier);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Phase.Duration", BloodTuning.Base_Spirits_Neutral_Combo_Phase_Duration);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Phase.Range", BloodTuning.Base_Spirits_Neutral_Combo_Phase_Range);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Phase.MinHealth", BloodTuning.Base_Spirits_Neutral_Combo_Phase_MinHealth);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Phase.Vanish.ApplyCooldown", BloodTuning.Base_Spirits_Neutral_Combo_Phase_Vanish_ApplyCooldown);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Phase.Vanish.CooldownMultiplier", BloodTuning.Base_Spirits_Neutral_Combo_Phase_Vanish_CooldownMultiplier);

        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.Enabled", BloodTuning.Base_Spirits_DarkSpirit_DarkBlast_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.BlockDisplays", BloodTuning.Base_Spirits_DarkSpirit_DarkBlast_BlockDisplays);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_DarkBlast_Cooldown);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.Controllable", BloodTuning.Base_Spirits_DarkSpirit_DarkBlast_Controllable);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.Damage", BloodTuning.Base_Spirits_DarkSpirit_DarkBlast_Damage);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.Range", BloodTuning.Base_Spirits_DarkSpirit_DarkBlast_Range);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.DurationOfSelection", BloodTuning.Base_Spirits_DarkSpirit_DarkBlast_DurationOfSelection);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.PotionDuration", BloodTuning.Base_Spirits_DarkSpirit_DarkBlast_PotionDuration);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.PotionPower", BloodTuning.Base_Spirits_DarkSpirit_DarkBlast_PotionPower);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.FirstBlastSpeed", BloodTuning.Base_Spirits_DarkSpirit_DarkBlast_FirstBlastSpeed);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.SecondBlastSpeed", BloodTuning.Base_Spirits_DarkSpirit_DarkBlast_SecondBlastSpeed);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBlast.BlastRadius", BloodTuning.Base_Spirits_DarkSpirit_DarkBlast_BlastRadius);

        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.Enabled", BloodTuning.Base_Spirits_DarkSpirit_Combo_Infest_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_Combo_Infest_Cooldown);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.Duration", BloodTuning.Base_Spirits_DarkSpirit_Combo_Infest_Duration);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.Radius", BloodTuning.Base_Spirits_DarkSpirit_Combo_Infest_Radius);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.EffectInterval", BloodTuning.Base_Spirits_DarkSpirit_Combo_Infest_EffectInterval);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.Damage", BloodTuning.Base_Spirits_DarkSpirit_Combo_Infest_Damage);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.DamageEntities", BloodTuning.Base_Spirits_DarkSpirit_Combo_Infest_DamageEntities);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.HealDarkSpirits", BloodTuning.Base_Spirits_DarkSpirit_Combo_Infest_HealDarkSpirits);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.ResistanceDuration", BloodTuning.Base_Spirits_DarkSpirit_Combo_Infest_ResistanceDuration);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.ResistancePower", BloodTuning.Base_Spirits_DarkSpirit_Combo_Infest_ResistancePower);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.OffenseDuration", BloodTuning.Base_Spirits_DarkSpirit_Combo_Infest_OffenseDuration);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Infest.OffensePower", BloodTuning.Base_Spirits_DarkSpirit_Combo_Infest_OffensePower);
        //Neutral - Float
        config.addDefault("Abilities.Spirits.Neutral.Float.Enabled", BloodTuning.Base_Spirits_Neutral_Float_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.Float.Cooldown", BloodTuning.Base_Spirits_Neutral_Float_Cooldown);
        config.addDefault("Abilities.Spirits.Neutral.Float.FloatDuration", BloodTuning.Base_Spirits_Neutral_Float_FloatDuration);
        config.addDefault("Abilities.Spirits.Neutral.Float.FloatPower", BloodTuning.Base_Spirits_Neutral_Float_FloatPower);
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
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.Enabled", BloodTuning.Base_Spirits_DarkSpirit_Corruption_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_Corruption_Cooldown);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.Radius", BloodTuning.Base_Spirits_DarkSpirit_Corruption_Radius);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.Duration", BloodTuning.Base_Spirits_DarkSpirit_Corruption_Duration);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.EffectDuration", BloodTuning.Base_Spirits_DarkSpirit_Corruption_EffectDuration);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.EffectAmplifier", BloodTuning.Base_Spirits_DarkSpirit_Corruption_EffectAmplifier);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.AttackRadius", BloodTuning.Base_Spirits_DarkSpirit_Corruption_AttackRadius);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.AttackYRadius", BloodTuning.Base_Spirits_DarkSpirit_Corruption_AttackYRadius);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.SpiderTotal", BloodTuning.Base_Spirits_DarkSpirit_Corruption_SpiderTotal);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.VisualRadiusMultiplier", BloodTuning.Base_Spirits_DarkSpirit_Corruption_VisualRadiusMultiplier);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.MaxDisplays", BloodTuning.Base_Spirits_DarkSpirit_Corruption_MaxDisplays);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.LingerTicks", BloodTuning.Base_Spirits_DarkSpirit_Corruption_LingerTicks);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.FadeTicks", BloodTuning.Base_Spirits_DarkSpirit_Corruption_FadeTicks);
        config.addDefault("Abilities.Spirits.DarkSpirit.Corruption.SpawnChance", BloodTuning.Base_Spirits_DarkSpirit_Corruption_SpawnChance);
        config.addDefault("Language.Abilities.DarkSpirit.Corruption.Description", "Dark spirits are entities filled with rage and malevolence. "
                + "They are able to infect and influence the area around them and imbue their negative "
                + "energies to it. They could also summon more dark spirits within this area in order to spread their corruption. "
                + "Mobs and land are also affected in this area of influence.");
        config.addDefault("Language.Abilities.DarkSpirit.Corruption.Instructions", "To use, hold sneak.");

        //DarkBeam
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBeam.Width", BloodTuning.Base_Spirits_DarkSpirit_DarkBeam_Width);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBeam.Enabled", BloodTuning.Base_Spirits_DarkSpirit_DarkBeam_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBeam.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_DarkBeam_Cooldown);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBeam.ChargeTime", BloodTuning.Base_Spirits_DarkSpirit_DarkBeam_ChargeTime);
        referenceDefault(config, "Abilities.Spirits.DarkSpirit.DarkBeam.Duration", 1300, 1150);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBeam.Damage", BloodTuning.Base_Spirits_DarkSpirit_DarkBeam_Damage);
        config.addDefault("Abilities.Spirits.DarkSpirit.DarkBeam.Range", BloodTuning.Base_Spirits_DarkSpirit_DarkBeam_Range);
        refreshStockHelp(config, "Language.Abilities.DarkSpirit.DarkBeam.Description", "By channeling all the stored energy within the bodies of "
                + "Dark spirits, they are able to release it in the form of a deadly beam!",
                "Bend a violet beam around cover. Hits follow the visible curve until the beam meets a wall.");
        refreshStockHelp(config, "Language.Abilities.DarkSpirit.DarkBeam.Instructions", "To use, hold sneak until purple spell particles appear and left click.", "Hold sneak until purple spell particles appear, then left-click while still sneaking. Release sneak to stop. The charge expires after 10 seconds at normal tick speed by default.");
        refreshStockHelp(config, "Language.Abilities.DarkSpirit.DarkBeam.Instructions",
                "Hold sneak until purple spell particles appear, then left-click while still sneaking. Release sneak to stop. The charge expires after 10 seconds at normal tick speed by default.",
                "Hold sneak until purple spell particles appear, then left-click while still sneaking. Turn to bend the beam around an edge. Your hand leads and the tip follows. Release sneak to stop. The charge expires after 10 seconds by default.");

        //Onslaught
        config.addDefault("Abilities.Spirits.DarkSpirit.Onslaught.Enabled", BloodTuning.Base_Spirits_DarkSpirit_Onslaught_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.Onslaught.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_Onslaught_Cooldown);
        config.addDefault("Abilities.Spirits.DarkSpirit.Onslaught.Radius", BloodTuning.Base_Spirits_DarkSpirit_Onslaught_Radius);
        config.addDefault("Abilities.Spirits.DarkSpirit.Onslaught.Speed", BloodTuning.Base_Spirits_DarkSpirit_Onslaught_Speed);
        config.addDefault("Abilities.Spirits.DarkSpirit.Onslaught.EffectAmplifier", BloodTuning.Base_Spirits_DarkSpirit_Onslaught_EffectAmplifier);
        referenceDefault(config, "Abilities.Spirits.DarkSpirit.Onslaught.EffectDuration", 1.5, 1);
        config.addDefault("Abilities.Spirits.DarkSpirit.Onslaught.Duration", BloodTuning.Base_Spirits_DarkSpirit_Onslaught_Duration);
        config.addDefault("Abilities.Spirits.DarkSpirit.Onslaught.Damage", BloodTuning.Base_Spirits_DarkSpirit_Onslaught_Damage);
        config.addDefault("Language.Abilities.DarkSpirit.Onslaught.Description", "Dark spirits are able to charge and assault their "
                + "victims, oftentimes badly deforming and corrupting them!");
        config.addDefault("Language.Abilities.DarkSpirit.Onslaught.Instructions", "To use, hold sneak and left click.");

        //Shadow
        config.addDefault("Abilities.Spirits.DarkSpirit.Shadow.Enabled", BloodTuning.Base_Spirits_DarkSpirit_Shadow_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.Shadow.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_Shadow_Cooldown);
        config.addDefault("Abilities.Spirits.DarkSpirit.Shadow.Duration", BloodTuning.Base_Spirits_DarkSpirit_Shadow_Duration);
        config.addDefault("Abilities.Spirits.DarkSpirit.Shadow.CollisionRadius", BloodTuning.Base_Spirits_DarkSpirit_Shadow_CollisionRadius);
        config.addDefault("Abilities.Spirits.DarkSpirit.Shadow.TeleportRange", BloodTuning.Base_Spirits_DarkSpirit_Shadow_TeleportRange);
        config.addDefault("Language.Abilities.DarkSpirit.Shadow.Description", "Dark spirits are able to travel quickly in the darkness and render themselves "
                + "permeable for a split second to any attack by transforming into the night! When in shadow mode however, spirits are unable "
                + "to see due to transforming into pure darkness.");
        config.addDefault("Language.Abilities.DarkSpirit.Shadow.Instructions", "To use, hold sneak. While holding sneak and in shadow mode temporarily, release to teleport. "
                + "(Note: This is quick use ability, all effects are to be used within that split second of shadow mode)");

        //Light Abilities
        //Enlightenment
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.Enabled", BloodTuning.Base_Spirits_LightSpirit_Enlightenment_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.Cooldown", BloodTuning.Base_Spirits_LightSpirit_Enlightenment_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.ChargeTime", BloodTuning.Base_Spirits_LightSpirit_Enlightenment_ChargeTime);
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.EnlightenRadius", BloodTuning.Base_Spirits_LightSpirit_Enlightenment_EnlightenRadius);
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.EffectAmplifier", BloodTuning.Base_Spirits_LightSpirit_Enlightenment_EffectAmplifier);
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.EffectDuration", BloodTuning.Base_Spirits_LightSpirit_Enlightenment_EffectDuration);
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.AbsorptionHealth", BloodTuning.Base_Spirits_LightSpirit_Enlightenment_AbsorptionHealth);
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.Forcefield.Enabled", BloodTuning.Base_Spirits_LightSpirit_Enlightenment_Forcefield_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.Forcefield.ShieldRadius", BloodTuning.Base_Spirits_LightSpirit_Enlightenment_Forcefield_ShieldRadius);
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.Forcefield.Damage", BloodTuning.Base_Spirits_LightSpirit_Enlightenment_Forcefield_Damage);
        config.addDefault("Abilities.Spirits.LightSpirit.Enlightenment.Forcefield.Repel", BloodTuning.Base_Spirits_LightSpirit_Enlightenment_Forcefield_Repel);
        config.addDefault("Abilities.LightSpirit.Enlightenment.DeathMessage", "{victim} was repelled by {attacker}'s {ability} shield!");
        config.addDefault("Language.Abilities.LightSpirit.Enlightenment.Description", "Enlightenment allows the user to gain buffs and positive effects "
                + "through the use of spiritual knowledge! With the help of other spirits and light spirits, buffs are "
                + "more stronger and effective and you are able to share your enlightenment! After gaining enlightenment, your light "
                + "attacks become stronger and you produce a temporary forcefield to ward out dark spirits.");
        config.addDefault("Language.Abilities.LightSpirit.Enlightenment.Instructions", "To use, hold sneak until a certain time and release. If close to other spirits or light spirits, "
                + "your buffs increase and you are able to enlighten them as well.");

        //LightBeam
        config.addDefault("Abilities.Spirits.LightSpirit.LightBeam.Width", BloodTuning.Base_Spirits_LightSpirit_LightBeam_Width);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBeam.Enabled", BloodTuning.Base_Spirits_LightSpirit_LightBeam_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBeam.Cooldown", BloodTuning.Base_Spirits_LightSpirit_LightBeam_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBeam.ChargeTime", BloodTuning.Base_Spirits_LightSpirit_LightBeam_ChargeTime);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBeam.Duration", BloodTuning.Base_Spirits_LightSpirit_LightBeam_Duration);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBeam.Damage", BloodTuning.Base_Spirits_LightSpirit_LightBeam_Damage);
        config.addDefault("Abilities.Spirits.LightSpirit.LightBeam.Range", BloodTuning.Base_Spirits_LightSpirit_LightBeam_Range);
        refreshStockHelp(config, "Language.Abilities.LightSpirit.LightBeam.Description", "By channeling all the stored energy within the bodies of "
                + "Light spirits, they are able to release it in the form of a bright beam!",
                "Bend a golden beam around cover. Hits follow the visible curve until the beam meets a wall.");
        refreshStockHelp(config, "Language.Abilities.LightSpirit.LightBeam.Instructions", "To use, hold sneak until white spell particles appear and left click.", "Hold sneak until white spell particles appear, then left-click while still sneaking. Release sneak to stop. The charge expires after 10 seconds at normal tick speed by default.");
        refreshStockHelp(config, "Language.Abilities.LightSpirit.LightBeam.Instructions",
                "Hold sneak until white spell particles appear, then left-click while still sneaking. Release sneak to stop. The charge expires after 10 seconds at normal tick speed by default.",
                "Hold sneak until white spell particles appear, then left-click while still sneaking. Turn to bend the beam around an edge. Your hand leads and the tip follows. Release sneak to stop. The charge expires after 10 seconds by default.");

        //Safeguard
        config.addDefault("Abilities.Spirits.LightSpirit.Safeguard.Enabled", BloodTuning.Base_Spirits_LightSpirit_Safeguard_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.Safeguard.Cooldown", BloodTuning.Base_Spirits_LightSpirit_Safeguard_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.Safeguard.Duration", BloodTuning.Base_Spirits_LightSpirit_Safeguard_Duration);
        config.addDefault("Language.Abilities.LightSpirit.Safeguard.Description", "By creating a shield of positive light energy around themselves, "
                + "Light spirits are able to protect themselves from negative status effects with positive status effects. Clears all negative effects and grants buffs for a duration.");
        config.addDefault("Language.Abilities.LightSpirit.Safeguard.Instructions", "To use, tap sneak.");

        //Wish
        config.addDefault("Abilities.Spirits.LightSpirit.Wish.Enabled", BloodTuning.Base_Spirits_LightSpirit_Wish_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish.Cooldown", BloodTuning.Base_Spirits_LightSpirit_Wish_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish.ChargeTime", BloodTuning.Base_Spirits_LightSpirit_Wish_ChargeTime);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish.WaitDuration", BloodTuning.Base_Spirits_LightSpirit_Wish_WaitDuration);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish.WishDuration", BloodTuning.Base_Spirits_LightSpirit_Wish_WishDuration);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish.AbsorptionHealthRatio", BloodTuning.Base_Spirits_LightSpirit_Wish_AbsorptionHealthRatio);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish.HealthBoostDuration", BloodTuning.Base_Spirits_LightSpirit_Wish_HealthBoostDuration);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish.HealthBoostPower", BloodTuning.Base_Spirits_LightSpirit_Wish_HealthBoostPower);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish.RegenerationDuration", BloodTuning.Base_Spirits_LightSpirit_Wish_RegenerationDuration);
        config.addDefault("Abilities.Spirits.LightSpirit.Wish.RegenerationPower", BloodTuning.Base_Spirits_LightSpirit_Wish_RegenerationPower);
        config.addDefault("Language.Abilities.LightSpirit.Wish.Description", "By wishing and having a great mind, "
                + "light spirits are able to harness and channel their inner energies and gain energy from the Spirit World after a time.");
        config.addDefault("Language.Abilities.LightSpirit.Wish.Instructions", "To use, hold sneak until white spell particles appear and release");

        //Passives
        //AfterGlow (light)
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.Afterglow.Enabled", BloodTuning.Base_Spirits_LightSpirit_Passive_Afterglow_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.Afterglow.Cooldown", BloodTuning.Base_Spirits_LightSpirit_Passive_Afterglow_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.Afterglow.HealAmount", BloodTuning.Base_Spirits_LightSpirit_Passive_Afterglow_HealAmount);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.Afterglow.Damage", BloodTuning.Base_Spirits_LightSpirit_Passive_Afterglow_Damage);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.Afterglow.Duration", BloodTuning.Base_Spirits_LightSpirit_Passive_Afterglow_Duration);
        config.addDefault("Language.Abilities.LightSpirit.Passive.Afterglow.Description", "When Light spirits perish, they leave behind a piece of residual energy containing "
                        + "light. Any fellow Light spirits touching and absorbing this afterglow will gain back health and energy while "
                        + "any Dark spirit or creature will be hurt.");

        //WishfulThinking
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.WishfulThinking.MinimumHit", BloodTuning.Base_Spirits_LightSpirit_Passive_WishfulThinking_MinimumHit);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.WishfulThinking.ProcIntervalTicks", BloodTuning.Base_Spirits_LightSpirit_Passive_WishfulThinking_ProcIntervalTicks);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.WishfulThinking.Enabled", BloodTuning.Base_Spirits_LightSpirit_Passive_WishfulThinking_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.WishfulThinking.EffectDuration", BloodTuning.Base_Spirits_LightSpirit_Passive_WishfulThinking_EffectDuration);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.WishfulThinking.EffectAmplifier", BloodTuning.Base_Spirits_LightSpirit_Passive_WishfulThinking_EffectAmplifier);
        config.addDefault("Abilities.Spirits.LightSpirit.Passive.WishfulThinking.Chance", BloodTuning.Base_Spirits_LightSpirit_Passive_WishfulThinking_Chance);
        config.addDefault("Language.Abilities.LightSpirit.Passive.WishfulThinking.Description", "Light spirits are the embodiment of positive energy! "
                + "With the mentality of hopeful and positive thinking, they gain positive effects! "
                + "Everytime you get hit, there is a small chance of getting regeneration.");

        //DarkAlliance
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.DarkAlliance.Enabled", BloodTuning.Base_Spirits_DarkSpirit_Passive_DarkAlliance_Enabled);
        config.addDefault("Language.Abilities.DarkSpirit.Passive.DarkAlliance.Description", "Dark spirits and mobs alike are mutual with one another! "
                + "Their alliance compels monsters to not target the dark spirits.");

        //SinisterAura
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.SinisterAura.ExpansionSpeed", BloodTuning.Base_Spirits_DarkSpirit_Passive_SinisterAura_ExpansionSpeed);
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.SinisterAura.MinimumHit", BloodTuning.Base_Spirits_DarkSpirit_Passive_SinisterAura_MinimumHit);
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.SinisterAura.Enabled", BloodTuning.Base_Spirits_DarkSpirit_Passive_SinisterAura_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.SinisterAura.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_Passive_SinisterAura_Cooldown);
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.SinisterAura.Range", BloodTuning.Base_Spirits_DarkSpirit_Passive_SinisterAura_Range);
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.SinisterAura.EffectAmplifier", BloodTuning.Base_Spirits_DarkSpirit_Passive_SinisterAura_EffectAmplifier);
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.SinisterAura.EffectDuration", BloodTuning.Base_Spirits_DarkSpirit_Passive_SinisterAura_EffectDuration);
        config.addDefault("Abilities.Spirits.DarkSpirit.Passive.SinisterAura.Chance", BloodTuning.Base_Spirits_DarkSpirit_Passive_SinisterAura_Chance);
        config.addDefault("Language.Abilities.DarkSpirit.Passive.SinisterAura.Description", "Dark spirits are full of negative energy that can influence their targets. "
                + "Dark spirits are able to release this energy and conjure an aura that gives negative effects to any nearby entity. "
                + "Everytime you get hit, there is a small chance of releasing an aura wave.");

        //Combos
        //Awakening
        referenceDefault(config, "Abilities.Spirits.LightSpirit.Combo.Awakening.AttackInterval", 5, 20, 2);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Awakening.SpawnChance", BloodTuning.Base_Spirits_LightSpirit_Combo_Awakening_SpawnChance);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Awakening.Enabled", BloodTuning.Base_Spirits_LightSpirit_Combo_Awakening_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Awakening.Cooldown", BloodTuning.Base_Spirits_LightSpirit_Combo_Awakening_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Awakening.Duration", BloodTuning.Base_Spirits_LightSpirit_Combo_Awakening_Duration);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Awakening.Damage", BloodTuning.Base_Spirits_LightSpirit_Combo_Awakening_Damage);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Awakening.Radius", BloodTuning.Base_Spirits_LightSpirit_Combo_Awakening_Radius);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Awakening.MaxSummons", BloodTuning.Base_Spirits_LightSpirit_Combo_Awakening_MaxSummons);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Awakening.HealAmount", BloodTuning.Base_Spirits_LightSpirit_Combo_Awakening_HealAmount);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Awakening.AttackChance", BloodTuning.Base_Spirits_LightSpirit_Combo_Awakening_AttackChance);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Awakening.EnableParticles", BloodTuning.Base_Spirits_LightSpirit_Combo_Awakening_EnableParticles);
        config.addDefault("Language.Abilities.LightSpirit.Combo.Awakening.Description", "Light spirits like dark spirits are able to summon aid from "
                + "the other worlds. Your aid will attack anything nearby except you with a "
                + "powerful beam of light! By intercepting these beams as a light spirit, you are able to gain health!");
        refreshStockHelp(config, "Language.Abilities.LightSpirit.Combo.Awakening.Instructions", "Alleviate (Tap sneak) > Alleviate (Tap Sneak) > Alleviate (Left click)", "");

        //Nightmare
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Nightmare.CurseDuration", BloodTuning.Base_Spirits_DarkSpirit_Combo_Nightmare_CurseDuration);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Nightmare.Enabled", BloodTuning.Base_Spirits_DarkSpirit_Combo_Nightmare_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Nightmare.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_Combo_Nightmare_Cooldown);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Nightmare.Radius", BloodTuning.Base_Spirits_DarkSpirit_Combo_Nightmare_Radius);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Nightmare.Damage", BloodTuning.Base_Spirits_DarkSpirit_Combo_Nightmare_Damage);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Nightmare.EffectAmplifier", BloodTuning.Base_Spirits_DarkSpirit_Combo_Nightmare_EffectAmplifier);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Nightmare.EffectDuration", BloodTuning.Base_Spirits_DarkSpirit_Combo_Nightmare_EffectDuration);
        config.addDefault("Language.Abilities.DarkSpirit.Combo.Nightmare.Description", "Dark spirits are able to infect their targets with dark energy and spread "
                + "their negative energies towards their mind. By doing so, they can cause absolute chaos towards the strengths of "
                + "all creatures with every worst status effect.");
        refreshStockHelp(config, "Language.Abilities.DarkSpirit.Combo.Nightmare.Instructions", "Intoxicate (Hold sneak) > Onslaught (Release sneak) > Onslaught (Left click) > Shackle (Hold sneak)", "");

        //Pandemonium
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Pandemonium.Enabled", BloodTuning.Base_Spirits_DarkSpirit_Combo_Pandemonium_Enabled);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Pandemonium.Cooldown", BloodTuning.Base_Spirits_DarkSpirit_Combo_Pandemonium_Cooldown);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Pandemonium.Duration", BloodTuning.Base_Spirits_DarkSpirit_Combo_Pandemonium_Duration);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Pandemonium.Radius", BloodTuning.Base_Spirits_DarkSpirit_Combo_Pandemonium_Radius);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Pandemonium.Pull", BloodTuning.Base_Spirits_DarkSpirit_Combo_Pandemonium_Pull);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Pandemonium.EffectAmplifier", BloodTuning.Base_Spirits_DarkSpirit_Combo_Pandemonium_EffectAmplifier);
        config.addDefault("Abilities.Spirits.DarkSpirit.Combo.Pandemonium.EffectDuration", BloodTuning.Base_Spirits_DarkSpirit_Combo_Pandemonium_EffectDuration);
        config.addDefault("Language.Abilities.DarkSpirit.Combo.Pandemonium.Description", "Dark spirits are able to use their dark influence on other creatures nearby, "
                + "slowly corrupting them by penetrating their free will and their ability to move and pulling them towards the darkness.");
        refreshStockHelp(config, "Language.Abilities.DarkSpirit.Combo.Pandemonium.Instructions", "Intoxicate (Tap sneak) > Intoxicate (Hold sneak) > Shackle (Release sneak)", "");

        //Sanctuary
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Sanctuary.Enabled", BloodTuning.Base_Spirits_LightSpirit_Combo_Sanctuary_Enabled);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Sanctuary.Cooldown", BloodTuning.Base_Spirits_LightSpirit_Combo_Sanctuary_Cooldown);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Sanctuary.Duration", BloodTuning.Base_Spirits_LightSpirit_Combo_Sanctuary_Duration);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Sanctuary.Radius", BloodTuning.Base_Spirits_LightSpirit_Combo_Sanctuary_Radius);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Sanctuary.Repel", BloodTuning.Base_Spirits_LightSpirit_Combo_Sanctuary_Repel);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Sanctuary.Damage", BloodTuning.Base_Spirits_LightSpirit_Combo_Sanctuary_Damage);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Sanctuary.EffectDuration", BloodTuning.Base_Spirits_LightSpirit_Combo_Sanctuary_EffectDuration);
        config.addDefault("Abilities.Spirits.LightSpirit.Combo.Sanctuary.EffectAmplifier", BloodTuning.Base_Spirits_LightSpirit_Combo_Sanctuary_EffectAmplifier);
        config.addDefault("Language.Abilities.LightSpirit.Combo.Sanctuary.Description", "Light spirits are able to generate a protective " +
                "barrier that expands from their location and repel Dark Spirits and Mobs away while boosting their " +
                "light spirit allies with damage protection and removing negative effects!");
        refreshStockHelp(config, "Language.Abilities.LightSpirit.Combo.Sanctuary.Instructions", "Alleviate (Tap sneak) > Alleviate (Hold sneak) > Shelter (Release sneak)", "");

        //Skyrocket
        config.addDefault("Abilities.Spirits.Neutral.Combo.Skyrocket.Enabled", BloodTuning.Base_Spirits_Neutral_Combo_Skyrocket_Enabled);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Skyrocket.Cooldown", BloodTuning.Base_Spirits_Neutral_Combo_Skyrocket_Cooldown);
        referenceDefault(config, "Abilities.Spirits.Neutral.Combo.Skyrocket.RegenTime", 5000, 120000, 4);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Skyrocket.Speed", BloodTuning.Base_Spirits_Neutral_Combo_Skyrocket_Speed);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Skyrocket.Damage", BloodTuning.Base_Spirits_Neutral_Combo_Skyrocket_Damage);
        config.addDefault("Abilities.Spirits.Neutral.Combo.Skyrocket.Radius", BloodTuning.Base_Spirits_Neutral_Combo_Skyrocket_Radius);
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
        var gate2116 = BloodGate.Config_refreshStockHelp_gate1.observe(config.contains(path, true));
        if (gate2116.probe == 2) gate2116 = gate2116.observe(oldDefault.equals(config.get(path)));
        if (gate2116.accept()) {
            config.set(path, newDefault);
        }
        config.addDefault(path, newDefault);
    }

}
