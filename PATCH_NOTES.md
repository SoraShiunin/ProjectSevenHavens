# ProjectSevenHavens patch notes

## [Version 2.0.1](https://github.com/SoraShiunin/ProjectSevenHavens/releases/tag/v2.0.1) · Spigot 26.4.1 and 26.3

- **Strike** catches the first enemy its tendril touches, even when they’re standing against a wall. It can reach through up to two blocks. If cover blocks your rush, the tendril delivers the bite and you stay on your side.
- Projectiles now follow the shape of stairs and other partial blocks more closely. Shots through gaps are less likely to vanish at the edges.
- **DarkBlast** and **LightForm** shots check for targets along their flight path before a wall behind the target can stop the shot.
- **DragonDance** can tighten its curve to clear a dry obstacle when only the outer curl clips it. The dragon still needs a clear path.
- The [build](docs/maintainer-guide.md#build) now uses Blood **0.0.30** for the Windows x64 and Linux x64 (glibc) libraries. Linux remains untested.
- [Install the JAR](README.md#installation) and start Spigot as usual. Standard Java 25 permits native access by default and may print a warning. No extra JVM flags are required. If the host blocks the native library, ProjectSevenHavens stays disabled.

---

## Version 2.0.0 · Spigot 26.4.1 and 26.3

**Check your server before updating.** ProjectSevenHavens now requires Java 25 with native access enabled. One JAR includes the Blood libraries for Windows x64 and Linux x64 with glibc. **Linux is untested.** If the library cannot load, the plugin stays disabled. The previous [portable Java release, 1.2.0](https://github.com/SoraShiunin/ProjectSevenHavens/releases/tag/v1.2.0), remains available for Spigot 26.3.

The source now includes Blood rules for cast timing, targeting, stamina and more. The port is partial. Java still handles Spigot integration and some gameplay. **0.5.1** is the internal Blood integration version.

### Changes in play

- **PhaseChange** can refreeze water you just melted. Release Sneak, aim at the exposed water and left-click. You can also freeze a moving **WaterRing** shot while the other portions stay liquid.
- **WaterSaw** stops dealing damage where a wall cuts the blade short. Interrupted **Torrent**, **OctopusForm** and **IceBullet** casts clean up temporary blocks.
- **EarthBlast** preserves the source and its snow when a point-blank launch fails. **Evaporate** can reach the water you aimed at past a shallow bank.
- **Lightning** keeps the catch flash visible as the next charge starts. **WaterArms Freeze** and **IceBlast** use snowball particles compatible with Spigot 26.4.1.
- Logging out at zero stamina preserves the remaining exhaustion time. Rejoining no longer restarts the penalty.

### Coming from 1.1.1 on Modrinth?

You also get the 1.2.0 moves, including Echoes, VineSwing and LightningSpan, plus [17 team combos](docs/ability-guide.md#team-combos). Invite a partner with `/b teamcombo <player>`. Sixteen recipes combine two moves. For **UndertowRescue**, only the rescuer binds the ability. Aim at your swimming partner from shore and hold Sneak to bring them back.

### Updating

Stop the server and back up your world, plugin folder and database. Replace the old JAR with `ProjectSevenHavens-2.0.0.jar` and keep your data folder. Add `--enable-native-access=ALL-UNNAMED` before `-jar` in your [launch command](README.md#installation). After startup, check `/b version` and `/hb` as an operator. Players can keep using vanilla clients.

---

## Version 1.2.0 · 24 December 2026 · Spigot 26.3

Merry Christmas, everyone! 🎄 Thank you for playing, sharing ability ideas and telling us what felt off in a fight.

### Team combos
Invite a partner with `/b teamcombo <player>`. Once they accept, open `/b help teamcombos` to see the recipes. Your link stays active between sessions until one of you leaves.

- **DragonDance** — Sweep AirSwipe through your partner’s FireBlast. Steer the flame with your aim and watch the tail flare on turns.
- **WaterSaw** — Cross two WaterManipulation streams near a source you can both bend. Hold Sneak together while the second player steers the blade. Only the teeth deal damage.
- **PalaceBreach** — Raise two touching ridges and ride the moving wall together.
- **UndertowRescue** — Hold Sneak on shore to send a current out to a swimming teammate. They can swim aside to opt out.

Operators can use `/b teamcombo solo` to perform both roles. Combo names are now underlined in the menus.

### More ways to bend
- Try Echoes, VineSwing, IceShelf, LightningSpan, TwinCrescents and more. Use `/b help <ability>` for controls.
- Earth and Water source markers orbit the selected block. Follow-up draws can switch to another eligible nearby material. Natural ice is reusable, while ice created by bending gets spent.
- FlyingKick follows your foot more closely. Fire clears thin snow without creating water, and EarthSurf adjusts to your momentum.

### Updating
Stop the server, replace the previous plugin JAR with `ProjectSevenHavens-1.2.0.jar` and keep the plugin data folder. Start the server and run `/b version` to confirm 1.2.0. No client mod is required.

---

## Version 1.1.1 · 15 December 2026 · Spigot 26.3

### Casting and visuals

- **Suffocate** can start charging again when you aim at a valid target. Release Sneak early to cancel without spending stamina or starting the cooldown.
- **Shockwave and other attacks** ignore the caster and visual effects when checking for a hit. An opponent standing right beside you can still be hit.
- **Strike** extends from the tip and curves as you aim. **DarkBeam** and **LightningStream** now start closer to your body so there’s no gap in front of you.
- **WallRun** leaves visible chips of the wall behind for longer after a boost.
- **SandDome** now uses sand dust alone for its swirling effect. **Shackle** keeps its visible tether without the extra particles.

### Server performance

- The plugin skips unnecessary work while players are idle and sends fewer repeated updates for stamina, lighting and ability effects. Tornado and Shockwave also do less work each tick.
- Moving displays generally update every three ticks. Pieces that barely move can wait six ticks. The client smooths the motion between updates. Fast turns can briefly get ahead of the picture. Hit detection and targeting still follow the ability itself.

### Updating from 1.1

Stop the server and replace the old plugin JAR with `ProjectSevenHavens-1.1.1.jar`. Keep your existing plugin folder and database. Start the server and check `/b version` for `1.1.1`. No client changes are needed.

---

**Version 1.1 · 15 December 2026 · Spigot 26.3**

Changes since [v1.0, released 12 December 2026](https://github.com/SoraShiunin/ProjectSevenHavens/releases/tag/v1.0).

Pull stones out of a raised wall and throw them back. Freeze a WaterRing and fire the ice. Bend a beam around the edge of a pillar.

This update adds **109 moves, combos and passives**, **13 configurable interactions** and **eight starter hotbars**.

[New abilities](#new-abilities) · [Sources and terrain](#sources-and-terrain) · [Combat and balance](#combat-and-balance) · [Spirits](#spirits) · [Visuals](#hit-detection-and-visuals) · [Commands](#commands-and-menus) · [Server owners](#for-server-owners)

## New abilities

### 13 moves to try

Use `/b help <move>` for controls and `/b bind <move> <slot>` to equip a move. Punch means left-click.

| Element | What you can do |
| --- | --- |
| Earth | **Pull** up to three exposed blocks toward you. While they hover, aim and punch with **Push** to launch them. Push also works directly on ordinary earth or a settled RaiseEarth wall. A volley hits each target once. |
| Earth | Sprint and left-click once to ride **EarthSurf**. Steer with your view, climb bendable ledges up to 1½ blocks high and tap Sneak to dismount. |
| Earth | Hold Sneak and left-click to turn a strip of ground into an **EarthFold** wall. **Shatter** opens bent cover or breaks incoming earth while leaving ordinary buildings intact. |
| Water | Tap Sneak at a source to form **WaterRing**. Each of its four water blocks can intercept a shot. Punch to launch one. Use PhaseChange to freeze the remaining portions, then switch back to throw ice. |
| Ice | Left-click water or ice from the bank or surface to start **IceBridge**. Jump forward to climb one block above the last real ground or water. The bridge stays level across gaps. Crouch and move forward to descend. |
| Plant | Punch a plant with **PlantControl**. Aim and punch again to restrain a target or hold Sneak to pull yourself to the plant. Fire can sever the vine. |
| Fire | Hold Sneak with **Backdraft** to absorb nearby flames and incoming fire attacks immediately. Release to send the stored heat back. |
| Lightning | Hold Sneak for three seconds with **LightningStream**, then left-click to fire. Keep holding to steer. Release to stop. |
| Air | Left-click in midair with **AirStep** for one extra jump before landing. Punch twice with **Crosswind** to direct arrows, thrown potions, primed TNT and other loose objects. Players and mobs stay put. |
| Chi | Carry an arrow and punch with **RopeArrow** to throw it. Hold Sneak to reel yourself in, even while the arrow is flying. Punch again or switch slots to detach. |

### 96 more abilities

These include **20 combos, 11 passives and five moves with temporary hotbars**. Explore three new branches in `/elements` — **Sound** for Air, **Daggers** for Chi and **Energy** for Avatar.

- **EarthSphere** — Stand on bendable ground. Hold Sneak on EarthSurf, switch to EarthArmor and release to roll inside a stone shell.
- **FlashFreeze** — Launch WaterManipulation, switch to PhaseChange and press Sneak before the shot lands.
- **Fishing** — Hold Sneak while aiming at still water. Punch when a wild fish arrives to lift it out alive.
- **EnergyBeam** — Hold Sneak to fire. Punch to send a new color down the beam. Blue damages, green heals and orange ignites.

<details>
<summary>Explore all 96 abilities by element</summary>

| Element | Count | Abilities |
| --- | ---: | --- |
| [Air](docs/ability-guide.md#air) | 15 | AirBlade, AirGlide, AirKick, DeflectStance, GaleGust, Meditate, QuietStep, AirSlam, AirSpin, Tailwind, SwiftStream, SonicBlast, SpiritScout, Taming, WhistleCall |
| [Water](docs/ability-guide.md#water) | 22 | CurrentSkiff, Fishing, Hydrojet, Stream, TideParcel, WaterAffinity, Whip, WaterControl, Whirlpool, LandCorruption, LandPurity, FlashFreeze, IceClaws, IceWalk, IceWall, ShapeIce, PlantWhip, Reshape, Sprout, BloodControl, BloodRip, Siphon |
| [Earth](docs/ability-guide.md#earth) | 23 | Bulldoze, Dig, EarthMole, EarthKick, EarthLaunch, EarthLine, EarthShard, Crevice, EarthSphere, Toss, OrePull, Repressure, ShapeEarth, SandDome, SandSurge, MetalGloves, MetalStrips, Shrapnel, QuickWeld, Fissure, LavaDisc, LavaFlux, LavaThrow |
| [Fire](docs/ability-guide.md#fire) | 18 | ChiReading, FireComet, FlameWelding, HeatRelay, InnerWarmth, Jets, FieryCalm, FieryRage, Evaporate, FireWave, FlameBreath, FlameRush, RagingFire, TurboJet, ChargeBolt, Electrify, JetsCombustion, SuperHeat |
| [Chi](docs/ability-guide.md#chi) | 13 | Backstab, Bola, Jab, NinjaStance, QuickHands, FlyingKick, WeakeningJab, DaggerThrow, Camouflage, Dodging, KyoshiArts, TrainedBody, WeaponProspector |
| [Avatar](docs/ability-guide.md#avatar) | 5 | ElementSphere, EnergyBeam, SpiritAvatar, EnergySeal, EnergySever |

</details>

See the [ability guide](docs/ability-guide.md) for every input, cost and combo recipe.

## Sources and terrain

- **Pick the first source yourself.** After a successful draw, [compatible Earth and Water moves](docs/elemental-interactions.md#repeat-draws) can find another nearby source while you keep aiming at your target. Stay on the same slot. Switching slots clears the selection.
- **EarthBlast** leaves the block in place when you tap Sneak to mark it. Punch to lift and launch a full block. It moves one cell every four ticks. You spend stamina on launch.
- **WaterManipulation** can start at a river and use plants, ice, snow or other nearby sources for later shots. You still need the right subelements.
- **Steer or fire again.** With either move, punch during cooldown to steer and punch once ready to launch again. To queue the next shot, tap Sneak in open air and punch during the last 0.6 seconds of cooldown.
- **Watch the water travel.** Torrent, OctopusForm, WaterArms and other moves that draw water toward you now pull a short stream of real water blocks from the source. Fire or cold can interrupt it. If the water never arrives, you keep the source and stamina and avoid the cooldown.
- **Most temporary terrain changes last about two minutes.** Push leaves gaps in a RaiseEarth wall after the thrown blocks land. Cancelling an unthrown Pull returns the blocks immediately. Moving shots and brief restraints still clear on their own timers.

Open `/b help interactions` to see which of the [13 reactions](docs/elemental-interactions.md#server-settings) are active. Water cools lava, heat melts bridge tiles and strong gusts put out flames. Electricity can travel through connected water, ice, copper and lightning rods. You can also carry EarthSurf speed into a launch.

## Combat and balance

These figures use the default settings.

| Move | What changed |
| --- | --- |
| Water and its subelements | Movement, utility and defense run 15% slower. Attacks run 20% slower in total. |
| Earth attacks | EarthBlast drops from 10 to 5 blocks per second. MetalClips, EarthGrab, Shockwave and thrown EarthSmash boulders also travel more slowly. |
| Bloodbending | Adding a target now costs 120 stamina, up from 24. Holding costs 80 per second, up from 16. |
| FrostBreath | Hold Sneak for 1.5 seconds to fire automatically. Release early to cancel for free. Ice pins the target’s feet for one second. The cooldown lasts two seconds. |
| Lightning | Base charge time rises from 1.9 to 2.2 seconds. LightningStream uses the same charging arcs and branching water effects. |
| FireBlast | Keep the move selected and turn to guide a regular or charged shot slightly, up to 8° over its flight. |
| Combustion | The shot slows from 2.6 to about 1.67 blocks per tick. A braided trail follows the curve through the particle rings. |

## Spirits

- **Corrupt and Purify are temporary by default.** Corrupt turns Light Spirits into Dark Spirits. Purify does the reverse. You receive a matching hotbar. Death, logout or the opposite conversion restores your previous Spirit and binds. Only you can make the switch permanent with `/b spirit keep`.
- Customize the replacement hotbar with `/b preset save darkspiritcorrupt` or `/b preset save lightspiritpurify`. If your preset is missing or unusable, the server supplies one.
- **LightBarrier** lasts 14 seconds. The first barrier starts a shared 21-second cooldown within four blocks. Players nearby lose unfinished charges without spending stamina. Barriers cast farther apart can still overlap.
- **LightForm** shows modes and recovery on the scoreboard. Gold clusters are busy. An ivory cluster is ready as soon as it returns to its place in orbit.
- **RadiantCorruption** now uses **Lumen**. Punch twice with Lumen, then tap Sneak. Affected hotbars and saved presets switch to Lumen automatically.

## Hit detection and visuals

- Fixed hits on targets beside the visible path of EarthBlast, IceBlast, WaterManipulation and other projectiles. Explosions still deal damage across an area.
- **LightBeam, DarkBeam and EnergyBeam** curve smoothly as you turn. The tip follows your hand about a quarter-second later. Hits, cover and beam clashes follow the visible curve.
- **Explosions** fling chunks of the blocks they remove. Pieces tumble outward at different angles, fall and match the surrounding light. Hits on intact terrain scatter tiny chips. The fragments fade without placing blocks or dropping items.
- Spirit effects use teal for neutral, ivory and gold for Light, and obsidian and violet for Dark. Shelter, Alleviate, LightShot and Spirit charge effects use temporary block models.
- IceBullet, LightShot and DarkBlast have redesigned projectile models. WallRun kicks up chips from the wall you’re running on. SandDome shows only dust while charging.
- Fixed lingering AirSweep trails and launch problems where shots could hit their own source immediately.
- WaterArms releases a stalled grapple. Icebenders see frozen tips when they select Freeze or Spear. WaterRing stays steady while you stand still.

## Commands and menus

- Element icons, clearer colors and spacing separate menu headings, selected tabs, ability names and clickable actions.
- Open `/b preset` and hover over a starter to preview all nine slots. Save your binds with `/b preset save mine` before loading a starter such as `/b preset load default_water`.
- Choose from `default_air`, `default_water`, `default_earth`, `default_fire`, `default_chi`, `default_spirit`, `default_light` and `default_dark`. Starters use no personal save slots.
- `/b preset load` looks up a saved name. Use `/b preset import <code>` for shared codes. A personal save takes priority over a starter with the same name.
- `/b remove all` removes all your permanent elements. To clear only your hotbar, use `/b clear`.
- Paint colors moved from `/paintcolor` to `/b paintcolor`. Try `/b paintcolor #8FC8F5`.
- Removed the update checker and `/b check`. Use `/b version` to check your installed version. The optional join message now reads “Thanks for using ProjectSevenHavens for Bending”.

## For server owners

- **Permanent terrain edits** include ShapeEarth, ShapeIce, Repressure, Reshape and harvesting with OrePull or FlameWelding. Use Undo before leaving a shaping hotbar. Its history ends when you exit.
- **Operator access** is required for LandCorruption, LandPurity and EnergySever. EnergySeal disables bending for 60 seconds. EnergySever lasts until an operator or the console runs `/b energy restore <player>`. Both locks survive logout and restart.
- **Commands** — `/b toggle all` requires operator status and `bending.command.toggle.all`. Review `/b add all`, `/b add avatar` and changes to another player’s element with `/b choose` before confirming within 30 seconds. Use `/b temp add` in place of `tempadd` or `addtemp`.
- **Permissions** — The new branches use `bending.air.soundbending`, `bending.chi.daggers` and `bending.avatar.energybending`. The five Avatar moves require `bending.avatar`. Viewing another player’s presets also requires `bending.command.preset.list.other`.
- **Configuration** — All 13 interaction rules are enabled by default under `Properties.Interactions` in `config.yml`. `Properties.Earth.DynamicSourcing` and `Properties.Water.DynamicSourcing` control repeat draws. Edit the starter and conversion hotbars in `presets.yml`. Upgrades refresh matching old defaults and preserve custom values.

**Existing limitation** — [Pending plant and dried-block regrowth](docs/november18-parity.md#boundaries) can still be lost on shutdown.

See the [server settings guide](docs/maintainer-guide.md#server-configuration) for migration details, permissions and preset rules.
