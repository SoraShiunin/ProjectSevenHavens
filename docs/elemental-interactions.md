# Elemental interactions

For the 96 new moves, see the [ability guide](ability-guide.md). It covers combo inputs, material requirements, costs and the Sound, Daggers and Energy branches.

## Try a combination

Use `/b help interactions` to see the current reaction rules, including steam, conduction and interception. Disabled rules are marked `[Off]`. Click **Next** or type `/b help interactions 2` or `/b help interactions 3`.

Put Pull in the first slot with `/b bind Pull 1` and Push in the second with `/b bind Push 2`. Aim at the middle of a settled RaiseEarth pillar. Punch with Pull, wait for the stones to hover in front of you, then turn, switch to Push and punch again. The same stones fly in the new direction. This works with ordinary exposed earth too. The first cast keeps track of the ground until the throw takes over. The ground is borrowed once. By default Push deals 3 points of damage (1½ hearts before mitigation) per target, even if all three stones hit. Pull itself deals no damage.

For a defensive variation, hold sneak and left-click to fold the ground in front of you, let the wall settle, then use Shatter to open a passage. Another qualified bender can use the settled wall as a source. A held block stays with the player holding it. When a protection plugin vetoes an occupant's lift, EarthFold leaves the whole group and floor in place and charges no stamina.

## Controls and stock values

Use `/b help <ability>` for instructions and `/b bind <ability> <slot>` to bind a move. Punch means left-click. Costs are stamina on activation and per second of upkeep. Times are seconds under normal server timing. Server settings and attribute modifiers can change these values. The named subelements in the first column are required. Sand, metal and lava keep their usual bending requirements.

| Element | Ability | Controls | Start | Per second | Cooldown |
| --- | --- | --- | ---: | ---: | ---: |
| Earth | Pull | Punch earth up to 14 blocks away. Hold up to three stones for five seconds. Punch with Pull to return them or with Push to throw them. | 22 | 0 | 2.4 |
| Earth | EarthSurf | Sprint and left-click once on bendable ground. Release sprint and steer with your view for up to 12 seconds. Climb bendable ledges up to 1.5 blocks high with clear headroom. Tap sneak to carry momentum into a dismount or Catapult. Gaps and blocked routes end the ride. | 24 | 12 | 2.5 |
| Earth | EarthFold | Hold sneak and left-click level ground within six blocks. A three-by-three strip lifts its occupants and turns toward its far edge to make a three-wide wall. Leave room for it to rotate. Cover lasts about two minutes. | 32 | 0 | 5 |
| Earth | Shatter | Punch toward incoming earth or aim at bent cover within eight blocks. The brief defensive cone and the opening in cover deal no fragment damage. Ordinary buildings and terrain stay intact. | 18 | 0 | 2.2 |
| Water | WaterRing | Tap sneak at a source and wait for the four blocks to form. Punch to launch one portion. Switch slots to keep guarding. Tap sneak with the ring selected to dismiss it. | 32 | 6 | 4.5 |
| Water · Ice | IceBridge | Stand on the bank or surface. Left-click reusable water or ice and wait for the first tiles. Jump forward to climb once, crouch forward to descend. Punch again to stop building. | 18 | 14 | 2 |
| Water · Plant | PlantControl | Punch living vegetation. Aim and punch to restrain an opponent, or hold sneak to pull yourself to the plant. The vine can last 3.5 seconds after commitment. | 22 | 5 | 4 |
| Fire | Backdraft | Hold sneak to draw in up to five flames. The pull spreads outward and extinguishes exposed flames and incoming attacks on contact. Aim and release within 3.25 seconds. Each new charge needs 0.25 seconds. An early release keeps your aim until it finishes. Releasing empty gives no burst. | 26 | 8 | 4.5 |
| Fire · Lightning | LightningStream | Hold sneak for 3 seconds. The lightning arcs circle you and then gather in front of you. Left-click to begin. Keep holding sneak to steer and release to stop. The stream lasts up to four seconds, reaches 18 blocks and pulses every eight ticks. | 35 | 55 | 5.5 |
| Air | AirStep | Left-click in midair for one extra upward impulse. Touch down on a solid surface to earn another step. | 18 | 0 | 0.65 |
| Air | Crosswind | Punch twice to set start and end, including points in open air. Sneak to cancel the first point. The current runs toward the second point for six seconds. | 24 | 0 | 4.5 |
| Chi | RopeArrow | Punch to throw one arrow. Hold sneak to pull yourself toward it. Punch again or switch slots to detach. | 20 | 5 | 1 |

### RopeArrow

Bind it with `/b bind RopeArrow 1`. Carry an arrow. You can leave your bow behind. Aim just above a ledge, punch to throw, then hold Shift to reel yourself in. You can start pulling while the arrow is in the air or wait for it to stick. Let go of Shift to pause. A wall stops the pull until the way clears.

The arrow can fly beyond 20 blocks. Holding Shift beyond that distance lets go of the rope. A hit on a player or creature releases it harmlessly. Breaking or changing the anchor also releases it. The rope lasts up to ten seconds. The one-second cooldown starts when you detach.

A successful throw spends one ordinary, spectral or tipped arrow, including in Creative. The offhand takes priority, followed by the selected slot and then storage. After release, collect the arrow where it lands. It keeps its original type and item details. A rejected launch spends nothing.

### Water timing

**Try Torrent.** Punch a pool and hold Sneak. Watch a full water block and up to two shallower blocks travel from the pool to the edge of your ring. These are real, temporary water blocks. They move about ten blocks per second, so a nearby pool gives an opponent less time to react. Each block clears as the stream passes. You can't use the moving water as a fresh source.

**Protect the draw.** Fire can turn the incoming water to steam and cold can freeze it. Either interrupts the draw. If the water never arrives, you keep your stamina and the original source, and the move stays off cooldown. Once the water arrives and the move is ready, you pay for the draw. HealingWaters also needs its charge to finish. IceBullet needs room for its shell.

| Where the water goes | What to expect |
| --- | --- |
| Torrent, OctopusForm, WaterRing, WaterArms, WaterSpout Wave and Surge's shield | Wait for the water to reach the forming ring, arms, wave or shield before using it. |
| Stream and TideParcel | Keep holding Sneak while the water travels to your hand or the item. |
| IceBridge | Wait for water at your feet when you first start and whenever the bridge changes supply. |
| WaterManipulation, Surge's wave, Whip and WaterControl | These moves launch from the source. Aim and fire as usual without waiting for water to reach you first. |
| Bottles | A bottle supplies water at your hand. For TideParcel and IceShelf, watch it travel to the item or wall. When a move refills an empty bottle, look for water traveling home. |

The pace applies to Water and its subelements. Movement, preparation of utility moves and defensive effects run at 85% of the previous rate. Attacks run at 80% in total. The game still checks for a released key, a lost target or an invalid source while a move is in progress. The pace adjustment leaves costs, cooldowns and terrain recovery to each move. Slower windups can require more upkeep, and a timed ride can cover less ground.

| Move | What changes |
| --- | --- |
| WaterManipulation, IceBlast, IceSpike and IceBullet | Slower travel. A stock WaterManipulation shot takes four movement steps per five ticks. IceSpike field pillars use the same pace as single pillars. |
| WaterRing, Torrent and Surge | Orbit and wall movement use the utility rate. Launched portions, waves and attacking streams use the attack rate. |
| OctopusForm and FrostBreath | Once OctopusForm is ready, punch to send a strike out from the tentacles. Hold sneak for 1.5 seconds to fire FrostBreath automatically. Let go early to cancel for free. The cold travels out from your mouth and briefly traps targets it reaches. There’s a two-second cooldown from release. |
| WaterSpout, FastSwim and IceBridge | Slower movement or construction. An IceWave ride uses the attack rate. |
| WaterArms and PlantControl | Grabbing opponents, offensive whips and shots use the attack rate. Climbing and pulling yourself along a vine use the utility rate. Grapple lets go on arrival or if you stop moving toward the anchor. Icebenders see ice at the tips of free arms when they select Freeze or Spear. |
| WaterBubble, PhaseChange, HealingWaters and Mend | Slower bubble growth and contraction, processing of ice and thawing, healing pulses and charge. |
| Bloodbending, Corrupt and Purify | Bloodbending costs 120 stamina per new target and 80 per second while holding. Corrupt charges at attack speed and Purify at utility speed. |

An instant trigger with no travel, buildup or pulse has no speed to scale. HydroSink still prevents fall damage on contact.

### Repeat draws

**Choose the first source.** Aim at a valid block and use the move’s usual input. An empty first attempt leaves nearby terrain alone. A successful draw lets the same move find a fresh source on later casts. Simply hovering over a block, cancelling preparation or missing the selection cannot enable that search. A carried bottle or water recovered from another move can still supply an eligible cast. Neither unlocks nearby terrain.

With dynamic sourcing on, fire once with **EarthBlast** or **WaterManipulation**. Keep the same slot and aim into open air. Tap Shift, then left-click to send another shot. Holding Shift through the click works too. If you click a little early, the marked shot waits up to 12 ticks for the cooldown to finish. Extra clicks during that wait still cost just one activation. Shift alone never launches the next shot.

- **EarthBlast** — Tap sneak on earth to mark it. The block stays in place. Turn toward a target and punch. A full-size block rises from the mark, pauses at the top like WaterManipulation, then flies toward your crosshair one block every four ticks. Each cell clears as the stone leaves it. You pay only on launch. Punch during cooldown to steer an existing shot. The next ready punch can take another exposed stone in front of you. Sneak to choose a new block or intercept an opposing blast.
- **WaterManipulation** — Tap sneak on a valid source, aim and punch. Keep aiming and punch after cooldown to send another stream. The next shot can switch materials. For example, start at a river and then draw from nearby grass, leaves or logs with Plantbending, or from snow or ice with Icebending. Mud, wet sponges and filled cauldrons can also supply a shot. The search tries a new cell before reusing your last one. Each shot costs its own activation. A punch during recovery still steers the flying streams. An idle punch at a source can also prepare the first shot. Bottles still use two clicks.
- **Pull and Push** — Punch exposed earth, or tap sneak to mark a row, aim into open space and punch. After a successful cast, punch into open space to use another exposed row or upright patch. Push can also launch a patch you already retrieved with Pull.
- **RaiseEarth and Collapse** — Aim to place a pillar or wall. Subsequent empty gestures can find another suitable column if terrain recovery is enabled. A direct hit on glass or a protected block cannot redirect the cast to a different cell.
- **EarthArmor and EarthSmash** — Point at two stacked earth blocks for armor or release a charged EarthSmash at a sufficiently large patch. Afterward, use the same move into open air for a fresh pair or patch. A new boulder still needs room to rise and a full charge. Grabbing or riding a boulder requires aiming at it.
- **PlantControl** — After the first vine, keep the same slot and punch toward an eligible target once the move is ready again. A new plant must have a clear path to the target. For a grapple, select the plant yourself.
- **WaterRing, Torrent, OctopusForm, Surge, WaterArms and WaterSpout Wave** — Select a source as usual. On repeats, a finite patch must still provide the whole draw. WaterArms returns to the original slot when its temporary controls close.
- **IceBlast, IceSpike and IceBullet** — IceBlast needs eligible ice or snow. IceSpike’s projectile and the IceBullet chamber use their own volume requirements. IceBullet still requires the combo and its finishing slot. Individual moves in the combo cannot use the chamber’s selection.
- **Ice supplies** — One natural ice, packed ice or blue ice block can supply repeated casts. Each eligible block of bent ice supplies just one unit. WaterManipulation spends one, IceBlast two and Torrent sixteen. A short draw leaves the patch intact. Borrowing from a Torrent formation removes only the ice you use. Any water already underneath becomes available again.
- **Freezing on impact** — Torrent and Surge Wave spend 16 units each and create up to 16 ice blocks around the hit. Occupied or protected spaces can leave a smaller formation. Drawing from a growing Torrent does not refill its budget. PhaseChange and FrostBreath freeze water already in the world, one block at a time.
- **Placed ice** — Placed, moved and frosted ice have a finite supply too. Spent terrain recovers on the usual timer. A draw from bent ice never spends a neighboring ice build to make up the difference.
- **IceBridge and HealingWaters** — Point at a valid supply before starting the first bridge or healing channel. IceBridge needs reusable water or natural ice. HealingWaters needs two units within five blocks or a portable supply.

The repeat search checks up to six blocks around you and three around the last source, inside the move's normal selection range. It skips unloaded terrain, blocked sight lines, denied cells and ineligible materials. Leaving the slot or changing its binding clears ordinary selections. A combo can pass through its own input sequence. Moving over terrain, choosing a structure to break, targeting a tunnel or placing a fold still uses the actual surface or aimed location.

### Crossing a ravine with IceBridge

1. Stand on the bank or at the water surface. If you are swimming, climb out first. Aim at a full water source, bubble column or eligible ice and left-click. To choose the starting direction separately, tap sneak at the source, then face the gap and punch. Icebending is required.
2. Wait for water to arrive at your feet before stepping off the bank. Ice fills open cells at your feet and one step ahead. The two-block-wide path follows your movement, including turns. Anyone can use the solid tiles. The bridge temporarily replaces grass, ferns and flowers and restores them on melt. It skips crops, protected cells and occupied space. Falling into the water stops construction.
3. Jump forward for a rise of at most one block above the last real ground or water surface. Jumping again over a ravine keeps the bridge level. Only reaching real support resets the height limit. To descend, crouch and keep moving forward onto the next ice section. Once you cross the seam the tread lowers by one block if it is clear. It will not lower a section under another living occupant.
4. Keep a reusable source within 16 blocks. With dynamic sourcing enabled, the bridge can reconnect if it loses its supply or a step would cover the selected water. Stay on the last solid tiles while water travels from the new source. Construction resumes without a second activation cost. A lone source stays open. The bridge cannot supply itself or draw from a plant. With no replacement it stops adding ice and sends you a private action bar notice.
5. Punch again to stop. Existing tiles keep their two-minute timers. A caster can have 256 active sections by default. Building beyond that replaces the oldest section. Heat can open a gap. Reach the other side before the path melts.

For example, you can round a bend along one riverbank and continue onto a second river without recasting. Across a dry ravine with no source in reach, watch the action bar. If construction stops, you have only the remaining lifetime of the last few tiles to get back to solid ground.

### Water, fire and air

- **Four portions, one reserve.** Each successful interception or shot uses one of four portions. The ring lasts up to 12 seconds. It holds its portions about 2.2 blocks from your center in open space. While you stand still, the four water blocks stay in place as spray circles you. They follow you as you move and shift around people or walls when space allows. A portion without a safe cell remains in reserve. The water cannot spread or supply another move. An incoming fire shot uses the guard rule even when the water block extends past the orbit. Frozen portions use ice displays so they never trap the wearer. A finite plant draw follows the existing ring cost of 16 eligible cells. Use PhaseChange to freeze the remaining orbit, then switch back to throw shards. A water shot deals 2.5 base damage and an ice shot deals 3.5. A flying portion can freeze or thaw separately from the rest.
- **Vines need an anchor.** PlantControl requires Plantbending. Changing the plant, leaving range or burning the vine breaks the restraint. The leafy stem grows from the selected plant and coils around a caught target’s feet. A grapple shows the same stem without the coil. These displays leave the terrain alone.
- **Guiding fire.** Keep FireBlast selected to guide a regular or charged blast with your view. It turns up to 0.75° per flight step, with 8° of steering available for the entire shot. Looking backward does not turn it around. FireBurst rays fly straight.
- **Collecting heat.** Backdraft draws from fire, soul fire and exposed fire fields such as WallOfFire. Its burst deals 2 base damage plus 0.8 per charge. Lava, campfires and lightning provide no charge.
- **Conducting electricity.** Lightning and LightningStream draw the same bright branches through connected water. While channeling, the branches follow your aim between pulses. Each LightningStream pulse can hit a target once for 1.5 base damage, even when two paths meet. Standing in connected water can feed a pulse back to the caster under the server's lightning settings. Grounding and redirection also apply.
- **Moving loose objects.** Crosswind creates a three-block-wide current up to 12 blocks long. Arrows in flight, thrown tridents, eggs, potions, snowballs, other eligible projectiles, primed TNT, dropped items, falling blocks and empty boats and minecarts can move. Players, mobs, riders, occupied vehicles, fishing lines, embedded arrows, displays, bending-controlled projectiles and placed blocks stay outside this effect. The current leaves flames alone.

### Beams and blast effects

**Steer a beam.** Hold Sneak to fire EnergyBeam. Punch to send a new color outward along it. For LightBeam or DarkBeam, hold Sneak to charge, then punch while still sneaking to fire. Light uses ivory and gold, Dark uses obsidian and violet. Release Sneak to stop.

**Bend a shot around cover.** Sweep your aim past the edge of a pillar. The beam turns at your hand first and the tip catches up over five ticks, about a quarter of a second. You can curl a shot around the edge if the entire curve stays clear. Hits follow the visible bend. A wall, shield or protected area in the curve still stops the beam.

**Combustion** fires on release after you hold Sneak to charge. Follow the bright tip to aim the hit. Its braided trail bends along the flight path, with circles of particles around it. The stock shot travels about 1.67 blocks per tick, 25% slower than the previous default. [Server settings](maintainer-guide.md#new-ability-settings) explain which speeds change on upgrade.

When a blast opens a crater, chunks of the blocks it removed tumble outward at different angles and fall back down. They pick up the light around them as they fly. A hit that leaves the ground intact makes a short spray of tiny chips close to the impact. Both effects fade without placing blocks or dropping items.

### Spirit displays

Neutral spirits use teal and blue, Light uses ivory and warm gold, and Dark uses obsidian and violet. LightDome uses six translucent faces that fade on release. LightForm shows mode selection, toggles and recovery on the scoreboard. Ivory clusters in orbit are ready. Gold clusters are in use or returning. Each one can be used again the moment it reaches its own place in orbit. Use `/b status` to check your current slot when the board is hidden.

### Spirit changes and LightBarrier

**Corrupt** switches a Light Spirit to Dark. **Purify** switches a Dark Spirit to Light. Operators can use [LandCorruption and LandPurity](ability-guide.md#water) to affect several nearby targets. Each gives the target a matching hotbar. Dying, logging out or receiving the opposite conversion returns the original Spirit and bindings. Only the affected player can use `/b spirit keep` to save the new Spirit and current slots permanently.

| When you become a… | Arrange your slots and type… |
| --- | --- |
| Dark Spirit | `/b preset save darkspiritcorrupt` |
| Light Spirit | `/b preset save lightspiritpurify` |

Your preset keeps its slot order and gaps. If it’s missing or has no usable moves for the new Spirit, the server uses the matching list from `presets.yml`. Server owners can reorder the nine entries there. Normal ability permissions still apply.

**LightBarrier** starts a shared 21-second cooldown as soon as the first player releases a charged barrier. Nearby players within four blocks lose their unfinished charges without paying for them. The barrier lasts 14 seconds. A separate barrier cast outside that area can still overlap it. The shared cooldown always lasts at least a second longer than the barrier.

## Server settings

All 13 switches default to `true`. In `config.yml`, edit the existing `Properties.Interactions` section. Only boolean values belong here. The corresponding `ServerOverrides.Properties.Interactions` keys take precedence when set. A reload changes future contacts. Existing restoration timers and saved terrain recovery still run.

```yaml
Properties:
  Interactions:
    WaterExtinguishesFire: true
    WaterCoolsLava: true
    HeatThawsIce: true
    HeatBurnsPlants: true
    ColdFreezesWater: true
    ElectricityConductsWater: true
    ElectricityConductsMetal: true
    AirExtinguishesFire: true
    EarthReuse: true
    EarthFracture: true
    FireAbsorption: true
    WaterInterception: true
    CarryMomentum: true
```

| Switch | Contact it controls |
| --- | --- |
| WaterExtinguishesFire | Wet contact extinguishes exposed flames with steam. Wet barriers quench incoming fire. Fire can interrupt an incoming water draw with steam. |
| WaterCoolsLava | Contact turns source lava into temporary obsidian and flowing lava into temporary cobblestone. |
| HeatThawsIce | Heat releases compatible ice, including bridge tiles and IceShelf steps. Natural ice can melt temporarily. Snow layers, snow blocks and powder snow clear to air. The original snow returns on the terrain timer. |
| HeatBurnsPlants | Heat severs active vines and releases their targets. |
| ColdFreezesWater | Cold can freeze an incoming water draw and interrupt it. It also freezes eligible source water, orbiting reserves, shots and held wall sections. |
| ElectricityConductsWater | Electrical pulses can spread along connected water cells and eligible ice. |
| ElectricityConductsMetal | Lightning can arc through eligible copper and rods under the Lightning settings. |
| AirExtinguishesFire | Strong gusts extinguish exposed flames. Crosswind only moves objects. |
| EarthReuse | Qualified benders may borrow exposed, settled material. Its holder can pass a prepared group into a throw. |
| EarthFracture | A defensive fracture can disperse approaching earth and release exposed bent structures. |
| FireAbsorption | Grants absorption of exposed flame cells and incoming fire into a limited reserve. |
| WaterInterception | Lets a water or ice guard spend a portion to intercept a projectile. |
| CarryMomentum | Allows a launch to use a recent ride's horizontal motion once. |

The default `Properties.Earth.DynamicSourcing` and `Properties.Water.DynamicSourcing` settings enable follow-up sourcing. Set the relevant option to `false` to require manual selection. With `Abilities.Earth.EarthBlast.HoveringSource` enabled, `Abilities.Earth.EarthBlast.DirectLaunch` defaults to `true`. Direct flight uses a real, temporary earth block. If the source is a slab, the shot uses a double slab. Lava flies as a magma block. The moving cell clears on each step. The hole at launch stays open until terrain recovery. Setting `DirectLaunch` to `false` restores the optional pull-to-hand style, which pays for the source on sneak and uses the `BlockDisplays` setting.

The default `Abilities.Earth.EarthBlast.Speed` is 5 blocks per second. The WaterManipulation base setting remains 20. Its attack pace gives 16 steps per second. Turn on `Abilities.Earth.EarthBlast.MatchWaterSpeed` to share that rate, including the fractional timing. The first launch update lifts the block immediately at either setting.

The stock attack speeds are 0.9 blocks per tick for Push and MetalClips, 0.75 for EarthGrab’s ground shot and 0.375 for Shockwave. The moving-terrain Shockwave advances three columns in four ticks. A thrown EarthSmash steps every 67 ms on average, with whole ticks carried across steps. Pull still retrieves stones at 1.1 blocks per tick. Boulder lifting, riding, EarthSurf, Catapult, armor formation and terrain construction keep their previous speeds. The first startup updates only matching old defaults and records `ConfigVersion.EarthAttacks`.

### Terrain recovery

Push, EarthBlast, EarthSmash and formed EarthArmor leave the spent cells open for about two minutes after use. This includes a Push that gets intercepted or takes stones from Pull. A settled RaiseEarth pillar keeps its own deadline. When that deadline passes, the ground returns and the spent blocks stay out of the air. Cancelling an unthrown Pull returns the stones immediately.

`Properties.Terrain.RecoveryTime` defaults to 120000 milliseconds for excavated sources, fire drying and terrain reactions. Raised columns, folded walls, bridges, spent plants and other timed terrain changes have their own settings with the same two-minute default. Tick-based settings use 2400 ticks at 20 ticks per second. The first startup updates old stock values and keeps custom durations. The timers apply to terrain left behind. Moving attack cells, active guards and traps retain their own lifetimes. Occupied blocks can wait for a safe opening before restoration.

Bulldoze, Dig, EarthMole and Crevice use the shared recovery timer. [ShapeEarth and ShapeIce](ability-guide.md#shaping-blocks) make permanent edits. Their Undo slots are available during the current session. Repressure, Reshape and mining with OrePull or FlameWelding also change the world permanently.

`Abilities.Fire.Backdraft.ChargeTime` defaults to 250 milliseconds and adds to the collection window. The minimum windup is four ticks. `Abilities.Fire.LightningStream.ChargeTime` defaults to 3000 milliseconds. Release sneak before clicking to cancel without spending stamina. Regular `Abilities.Fire.Lightning.ChargeTime` starts at 2200 milliseconds before modifiers.

`Abilities.Water.FrostBreath.ChargeTime` sets the windup in milliseconds. `BreathDuration` sets the burst length, initially 600 milliseconds. `Ice.HoldTicks` controls the ankle restraint, initially 20 ticks. The ice around the feet is visual only. It never uses the terrain recovery timer. The breath can still freeze nearby water and leave snow.

Set move attributes under `Abilities.<element>.<ability>` and stamina under `Stamina.Abilities.<ability>`. IceBridge and PlantControl use Water, LightningStream uses Fire. For instance, `Abilities.Water.IceBridge.SourceRange` measures blocks and `SectionLifetime` uses milliseconds. `LightningStream.PulseTicks` measures ticks. A switch controls the physical interaction. Use a move's own `Enabled` setting or permission to control access to that move. The existing collision tiers, subelement checks, region protections, team rules and PvP checks still apply. The system adds no elemental damage multiplier.

RopeArrow uses `Abilities.Chi.RopeArrow`. Its stock `Cooldown` is 1000 ms, `Duration` is 10000 ms and `PullRange` is 20 blocks. `LaunchSpeed` and `PullSpeed` are 1.2 and 0.65 blocks per tick. Stamina comes from `Stamina.Abilities.RopeArrow`.

## Ability inventory

These examples describe what each move contributes to a contact. A stance, passive or visual cue can use the same material for presentation without producing world material. A combo that delegates to a projectile uses that projectile's properties. For more examples, see [ability interactions](ability-guide.md#combining-moves).

### Earth

| Ability or component | Exposed behavior |
| --- | --- |
| RaiseEarth, RaiseEarthWall, Collapse, CollapseWall | The column mover borrows valid support and records its original layer. A raised solid section becomes borrowable once the group settles. Lowering preserves the underlying records. |
| EarthDome, EarthDomeSelf, EarthDomeOthers | The self and target combos delegate to the column and dome routines. Settled temporary cover uses the same ownership checks. |
| EarthPillars | Can use eligible settled support. Only real, settled terrain in terrain-moving mode supplies material. Decorative pillars supply none. |
| EarthFold, Shatter | The rotating strip owns its source holes and displays. On settling it publishes temporary solid cover. Fracture accepts only exposed bent sections or incoming solid earth. |
| Pull, Push, EarthBlast, EarthSmash | Pull holds an owned patch. Push launches separate pieces. Blast and Smash distinguish held from launched material. Earth, sand and metal can be fractured. Lava retains its own behavior. |
| EarthArmor, EarthTunnel, EarthGrab | Armor can borrow an exposed source. Temporary tunneling can open a borrowed section. Permanent excavation refuses it. Grab can use settled support without offering its lock as new terrain. |
| EarthSurf, Catapult | Follow the collision surface of bendable ground up a maximum of 1.5 blocks per rise. The riser and cap both need to be bendable, with room for the rider to clear them. Six tilting displays use light measured near the rider’s head. Terrain sounds depend on both distance and time. A launch can consume recent momentum. The rendered crest supplies no blocks. |
| Shockwave, Ripple | Ground impact and optional moving ripples. Transient motion supplies no new settled mass. |
| Tremorsense, FerroControl, Extraction | Sensing, mechanism operation and controlled ore extraction respectively. No new earth projectile or reusable display. |
| DensityShift, EarthPassive | Temporary sand can settle as a source. The physics helper guards existing layers against flow and updates. |
| LavaFlow, LavaSurgeWall, LavaSurgeWave | Flow can expose lava and cooled rock. Moving lava has heat and can meet water. The hidden legacy LavaSurge remains unchanged. |
| MetalClips | Launched metal. The cast owns its ingots until release. An ordinary loose ingot can move in a current. |

### Water

| Ability or component | Exposed behavior |
| --- | --- |
| WaterManipulation, WaterReturn | The flying water head carries wet impact. A source lift and displacement stay separate from attack travel. Returning water uses wet contact. |
| WaterRing | A guard with stable water cells, rotating ice shards and independent launched components. Each can change phase without replacing the other components. |
| SurgeWall, SurgeWave | Wet wall and wave barriers quench fire. A held wall section can freeze and thaw locally. The traveling wave can become a cold effect. |
| Torrent, TorrentWave, OctopusForm | Formed water, launched heads or wet waves, with ice owned by the producing cast when frozen. |
| WaterSpout, WaterSpoutWave, IceWave | Water support, a moving wave and an attached freezing effect. Exposed ice has its own recovery handle. |
| WaterArms, WaterArmsWhip, WaterArmsFreeze, WaterArmsSpear | Held water, wet arms and individually swept cold or water shots. An overlay mode owns its input, even when its label is also a normal bind. |
| IceBridge, PhaseChange | Bridge ice is temporary and unavailable as a source. Freezing and thawing first consider eligible components, then terrain. |
| FrostBreath, IceBlast, IceSpikeBlast, IceSpikePillar, IceSpikePillarField, IceBullet | Cold breath, launched ice, raised ice and the moving or fired parts of the bullet combo. Pillar fields delegate to pillars. Exposed temporary ice can thaw through its owner. |
| PlantControl, PlantRegrowth | The active vine is combustible. The source and regrowth manager handles finite vegetation draws. The disabled PlantTether stays disabled. |
| WaterBubble, FastSwim, HydroSink | Displacement and movement. A bubble's temporary air supplies no water. |
| Bloodbending, HealingWaters, Mend | Entity control or healing. Source use follows the move's normal rules. These effects do not emit damaging water shots. |

### Fire

| Ability or component | Exposed behavior |
| --- | --- |
| FireBlast, FireBlastCharged, FireBurst, FireShots | Launched heat. Burst uses individual blasts. Each shot can be consumed independently. |
| Blaze, BlazeRing, BlazeArc | Blaze shapes emit moving fire arcs. The exposed flames they leave can be extinguished or absorbed. |
| FireBreath, FireShield, FireManipulation | Heat at validated contacts. Manipulation distinguishes its active field from its fired stream. |
| FireJet, FireSki, JetBlast, JetBlaze | Heat along the validated movement path or exhaust. Cosmetic trails supply no loose objects. |
| FireKick, FireSpin, FireWheel | Swept hot attacks. The shared combo stream uses the originating cast's material. |
| WallOfFire, Backdraft | Exposed fire cells can be quenched or drawn individually. Absorption ends on release. The burst launches when the most recent charge is ready. |
| HeatControl, Illumination, FirePassive | Deliberate heat can thaw compatible material. Lighting and passive management supply no fire attack. |
| Combustion | Carries heat while launched. Its explosive component is distinct from an absorbable flame. |
| Lightning, LightningStream | Electrical tracing, redirection, water branches, copper arcs, rod leases and grounding. Both casts share the orbiting charge, aimed spark, sound and lit water branches. Rendering a stroke never deals additional damage. |

### Air

| Ability or component | Exposed behavior |
| --- | --- |
| AirBlast, AirSuction, AirSwipe, AirSweep | Moving gusts with projectile contact. Sweep shares the stream renderer and retains an air effect. |
| AirBreath, AirBurst, AirShield, AirStream, Tornado, Twister | Gust fields where the breath, pressure wave, shield, stream or vortex actually reaches. |
| AirScooter, AirSpout | Local gusts where the moving air touches terrain. |
| AirStep, Crosswind | A self impulse and a current limited to physical objects. Neither exposes a sweeping gust to terrain. |
| Flight, AirAgility, AirSaturation, GracefulDescent | Movement modes, speed, hunger or fall passives. No material source. |
| Suffocate | Target control. The spiral is visual. |

### Chi

RopeArrow owns its harmless arrow while the line is attached. Crosswind leaves that arrow alone. The brown cord follows the arrow without placing blocks or acting as an elemental attack.

## Launching from terrain

Use [SourceExit](../src/main/java/com/projectsevenhavens/interaction/SourceExit.java) when a move starts inside a source cell. For an intact block, preview the lift with the current model width and full flight radius at the turn. For a borrowed block, check the route out of its cell and then the path from the exposed face. A rooted vine can start at the outer face while the plant stays in place. Keep terrain and protection checks active on the first tick. Return any blocked side pieces to their owners before charging.

Use [BlockSource](../src/main/java/com/projectsevenhavens/util/BlockSource.java) to keep selection and flight separate. `aimed` can pick a plant by its outline. `earthGround` can resolve the soil below it. For the shot, `projectileAim` and `projectileBlockAim` skip soft, passable ground cover. A shot aimed across tall grass still stops at the glass or water behind it. Keep the actual collision sweep active along the route.

For repeated draws, use [DynamicSources](../src/main/java/com/projectsevenhavens/util/DynamicSources.java) to record the original material after a successful draw. Search on the next ready input. Pass the move's own eligibility check so a denied, blocked or undersized patch can be skipped. Recheck the chosen block and payment at commitment. Preserve the exact target for location-dependent casts. The ordinary source cache belongs to one player, bind, slot and gesture.

In the isolated tests, include a shot across a flush wall at an angle, a source next to a solid neighbor, a blocked exit and a protected replacement. Check stamina, cooldown, ownership and restoration in addition to the visible projectile.

## Adding a material interaction

1. Describe the component with [ElementalPart](../src/main/java/com/projectsevenhavens/interaction/ElementalPart.java). Override `CoreAbility.elementAt(point)` for a single moving part or pass a specific part for each shot. A producer can switch materials in place.
2. After validating the route and before delivering a hit, call `reactAt(point, part, travel)` at each existing sweep sample, or `reactAlong(start, motion)` on a short validated step. A true return consumes that component. A nonblocking thermal change may still have occurred when the return is false.
3. For an orbit, barrier or field implement [ContactFields.Receiver](../src/main/java/com/projectsevenhavens/interaction/ContactFields.java). Publish current contact points, attach independent parts if necessary and forget closed parts. Put checks in `accepts` and mutation in `receive`. The dispatcher looks only in nearby loaded space, checks access again after a cancellable collision and forgets the cast on removal.
4. For a solid surface use `TempBlock.surface(part, release)` on the exact owned layer. For settled earth use `EarthLayers.settled`. A covered, unloaded or externally replaced layer cannot respond. Restore through the producer's release operation. Mark a cast-owned physical item with `PhysicalObjects.manage` while it is under control and release it afterwards.
5. Reuse an existing switch whenever a property already describes the reaction. Add a [Reaction](../src/main/java/com/projectsevenhavens/interaction/Reaction.java) only for a new independently configurable effect. Test both switch states, interrupted casts, access checks and restoration in the [isolated suite](spigot-validation.md).
