# Ability guide

Pick your element to see what to bind, where to aim and what each move costs. These timings and costs use the bundled settings.

[Air](#air) · [Water](#water) · [Earth](#earth) · [Fire](#fire) · [Chi](#chi) · [Avatar](#avatar) · [Team Combos](#team-combos) · [Combining moves](#combining-moves)

## Getting started

Use `/b display binds` to check your slots. For example, an Air player can use `/b bind AirBlade 2`, select slot 2 and punch. Check `/b help AirBlade` for the server’s own instructions.

- **Punch** means left-click. **Tap Sneak** means press and release. To switch moves while holding Sneak, change slots before you release the key.
- **Watch the leading edge.** A ranged effect needs time to reach its target. Give a distant ally a moment to receive a heal or shield. Self-casts and melee hits keep their usual timing.
- For a **combo**, bind each move in its recipe and follow the steps in order. **Passives** work without a bind. For a **hotbar** move, bind it once. Its temporary slots replace your usual binds until you exit.
- You’ll need any branch listed beside a move. Open `/elements` to preview branches under their parents. Use `/b list Sound` or `/b help Sound` to explore a branch. Use `/b toggle Sound` to switch that branch on or off. Turning off the parent also turns off its branches.
- **Stamina** lists the starting cost and any ongoing cost per second. **Cooldown** shows the base wait in seconds. Server settings, passives and other bonuses can change both. Use `/b board stamina` to show or hide your stamina bar.

## Air

**Sound** is an Air branch. Learn it to use SonicBlast and EchoCast. The three Spiritual moves focus on scouting and animals.

| Move | Controls and effects | Stamina | Cooldown |
| --- | --- | --- | --- |
| **AirBlade** | Punch at an opponent within six blocks to send a vertical slice of air. | 16 | 0.7s |
| **AirGlide** | Tap Sneak in open air. Look ahead to steer or down to slow. Tap again or land to stop. Deep water, swimming, flight, Elytra and Riptide also end the glide. | 10 + 5/s | — |
| **AirKick** | Face a group within four blocks and tap Sneak to sweep them sideways. | 80 | 1.5s |
| **DeflectStance** | Punch to toggle. A close melee hit still hurts you, but pushes the attacker back. Each counter costs 8, at most once a second. | 0 | 2s |
| **GaleGust** | Punch to launch a gust. Hold Sneak and turn to steer the push. | 28 | 1.5s |
| **Meditate** | Stand still on solid ground and hold Sneak for six seconds to gain absorption, speed and jump boosts. A hit breaks your focus. | 20 | 10s |
| **QuietStep** · Passive | Walking and landing no longer alert sculk. Other noises and scent can still give you away. | 0 | — |
| **AirSlam** · Combo | Hold Sneak on AirSwipe. Switch to AirBlast, release and hold again. Turn as your target rises to throw them into a wall or another opponent. | 60 | 2s |
| **AirSpin** · Combo | Hold Sneak on AirBlast. Face the group, switch to AirSuction, release and press again. The gusts turn opponents around. | 60 | 4s |
| **Tailwind** · Combo | Hold Sneak on AirBlast and release on AirBurst. Run forward for a speed boost. Going fully underwater ends it. | 24 | 1s |
| **SwiftStream** · Flight · Combo | Tap Sneak twice on Flight to launch forward and sweep others along in your wake. You can start on foot. | 60 | 4s |
| **SlipstreamStep** | Punch while on the ground. Stand still to dash forward. Dash up to 2.5 blocks in the direction you are moving. You can still be hit. | 16 | 4s |
| **LandingDraft** | Stand on solid ground. Hold Sneak and punch a floor within 8 blocks. Keep holding until the chime. Place a three-second cushion. The first player to land on it while sneaking takes half fall damage, saving up to 6 HP. | 22 | 8s |
| **EchoCast** · Sound | Aim where you want the footsteps and punch once. Throw two footstep sounds up to 12 blocks away to distract nearby players. | 16 | 5s |
| **SonicBlast** · Sound | Hold Sneak for 1.4 seconds, aim and release. A hit blinds and disorients the target. | 32 | 1s |
| **SpiritScout** · Spiritual | Stand still and hold Sneak for 1.5 seconds, then release to scout up to 48 blocks away. Near the limit a private wisp points home. Sneak again to return. Your body stays vulnerable and a hit brings you back. | 24 + 3/s | 10s |
| **Taming** · Spiritual | Aim and hold Sneak for two seconds to tame an unowned pet or calm an angry creature. Damage breaks the calm. Bosses and other players’ pets are immune. | 20 | 6s |
| **WhistleCall** · Spiritual | Aim at your cat or wolf and hold Sneak for a second to call just that pet. Aim away to call up to 12 pets and farm animals. Leave a path. Seated pets sit again on arrival. | 12 | 5s |

## Water

Ice and snow require Icebending. Vegetation requires Plantbending. Whirlpool uses PhaseChange from Ice, and Siphon needs Healing for HealingWaters.

Stream and Whip prefer a carried water bottle. Without one, a plant draw needs three usable blocks for Stream or two for Whip. WaterControl needs water or ice with at least two neighboring still water or ice blocks, or a patch of 24 usable plant blocks. A bottle alone won’t start it.

| Move | Controls and effects | Stamina | Cooldown |
| --- | --- | --- | --- |
| **CurrentSkiff** | Take the driver’s seat of a boat on open water and press Jump. Look to steer for up to ten seconds. Press Jump again or dismount to stop. | 15 + 5/s | 3s |
| **Fishing** | Hold Sneak and keep aiming at one still water block within five blocks. Punch when a wild fish arrives to lift it alive. | 12 | 2s |
| **Hydrojet** · Passive | Start swimming to gain Dolphin’s Grace. | 0 | — |
| **Stream** | Hold Sneak and punch water, ice or a plant. Wait for water to reach your hand. Release to attack and turn to steer. Hold Sneak to recall without hitting anyone. Release again to resume the attack. | 16 + 4/s | 1.2s |
| **SweatLash** | In Survival or Adventure, start with at least six drumsticks. Hold Sneak for 1.5 seconds, then punch within two seconds. The lash reaches 3.5 blocks and pushes the first opponent without dealing damage. Firing costs two drumsticks even on a miss. | 26 | 20s |
| **TideParcel** | Hold Sneak on a loose item until water from a nearby source or your bottle reaches it. To use a finite source like a plant, tap Sneak on it first, then hold on the item within three seconds in the same slot. Aim to guide, punch to launch or release to drop. | 60 | — |
| **UndertowRescue** · Team Combo | Stand on the bank, aim at your [linked partner](#undertow-rescue) swimming within seven blocks and hold Sneak. The foam picks them up automatically. Keep holding until they reach the bank. | 28 | 9s |
| **WaterAffinity** · Passive | Stay in water at five hearts or less to regenerate health. | 0 | — |
| **Whip** | Hold Sneak and punch at a source. Keep holding and turn to sweep the block around you. Plants and ice slow opponents. Snow blinds them. | 12 | 1s |
| **WaterControl** · Combo | Tap Sneak on WaterManipulation. On Torrent, tap Sneak and then hold it. Switch back to WaterManipulation and release at a large source. Look to steer, hold Sneak to recall and release to extend. | 30 + 6/s | 2s |
| **Whirlpool** · Combo | Hold Sneak on PhaseChange. Switch to Torrent and punch twice at water at least two blocks deep. The current pulls swimmers under, including you. | 24 | 5s |
| **LandCorruption** | Operators can hold Sneak until ready and release near visible targets to corrupt creatures and turn Light Spirits into Dark Spirits. | 32 | 2s |
| **LandPurity** | Operators can hold Sneak until ready and release near visible targets to purify creatures and turn Dark Spirits into Light Spirits. | 24 | 2s |
| **FlashFreeze** · Ice · Combo | Punch to fire a prepared WaterManipulation shot. Press Sneak on PhaseChange before it lands. The next hit briefly freezes its target. | 9 | 4s |
| **IceShelf** · Ice | Tap Sneak on water, ice, snow or a bendable plant, then punch the side of a wall. With a water bottle, tap Sneak into open air. Freeze a four-second step against a wall. It cracks before it disappears. Select within 10 blocks and place within 8. Leave two clear blocks above the step. | 18 | 10s |
| **IceClaws** · Ice | Hold Sneak until three claws form. Punch for a straight volley or sprint as you punch for a shorter fan. Overlapping claws slow and damage a target only once. | 20 | 0.5s |
| **IceWalk** · Ice · Combo | Right-click ice three times on PhaseChange. Reach the final block within a second. The opening spreads through connected ice and refreezes behind you. Hold Sneak and punch to stop. | 18 + 6/s | 2s |
| **IceWall** · Ice | Tap Sneak at water, ice or snow to raise an arch. Tap again while aiming at it to scatter shards. A creak and two frost pulses warn you before it shatters on its own. | 32 | 1.5s |
| **ShapeIce** · Ice · Hotbar | Tap Sneak to open the [building slots](#shaping-blocks). Moving ice this way permanently changes the terrain. | 1.5 | 0.5s |
| **VineSwing** · Plant | Aim at a plant or log 2 to 12 blocks overhead and hold Sneak. The vine grows down to your hand and pulls you into a swing when it catches you. You can start on the ground. Release to let go and watch your landing. | 22 | 5s |
| **PlantWhip** · Plant | Hold Sneak on a plant and punch to launch. Punch once in flight to turn by up to 60° and arm the trap. Release to stop. Break the leaves to escape a dome. | 20 | 3s |
| **Reshape** · Plant · Hotbar | Punch or tap Sneak to open the gardening slots. Punch a spot or hold Sneak to spread the change. Edits are permanent. | 0.75 per block | By mode |
| **Sprout** · Plant | Stand on grass, hold Sneak and punch. Follow fertile ground with your aim to send roots that hurt and slow opponents. | 4 | 0.2s |
| **BloodControl** · Blood · Hotbar | Hold Sneak to open the [group controls](#blood-control). Punch on Add to hold a living target. Keep the group in sight and in range. | By action | 3s |
| **BloodRip** · Blood | Hold Sneak and keep aiming at a living target. Release after a second for a partial strike or wait for full power. Wounded targets need less time. | 40 | 2s |
| **Siphon** · Blood · Combo | Punch on HealingWaters, then punch a nearby opponent on Bloodbending. Regeneration starts when the stream from your opponent reaches you. | 15 | 4s |

**Drawing water.** For Stream and TideParcel, a nearby source leaves less time for fire or cold to [interrupt the draw](elemental-interactions.md#water-timing). Water travels about ten blocks per second. A blocked draw leaves the original source and your stamina intact. Whip and WaterControl start at the source without this wait.

**Riding WaterControl.** Step into your own current to travel with it. With Icebending, punch to freeze unoccupied stretches. Taking damage breaks control. End the river before starting Stream or Whip.

**Spirit changes.** LandCorruption and LandPurity work within five blocks. The affected player’s previous Spirit and binds return on death, logout or the opposite conversion. Only that player can make the change permanent with `/b spirit keep`.

**Gardening with Reshape.** Fertile tills and moistens soil. Select Path and walk to lay a trail. Boost grows grass, Regrow restores grass blocks and Prune clears vegetation. Aim Bloom at a flower to grow another nearby, or hold Sneak for up to four. Boost and Bloom need source water within four blocks. Punch on Exit when finished.

### Blood control

Bloodless creatures and immune players resist these moves. With BloodControl, **Add** costs 10 per target, up to eight. Holding a group costs 50 per second. Punch on **Exit** to release everyone.

- Hold Sneak on **Control** and aim to move the group. Stay on **Mapping** to sense living targets for 10 per second.
- Punch on **Fight** to toggle attacks on nearby opponents for 20. **Hurt** hits once and **Weaken** slows the group and impairs attacks and mining. Each costs 30.
- **PassOut** drains players’ hunger. It costs 50, one heart and four food points.
- Punch a held target on **Kill** for 100. A trapped player can escape by punching 12 times within five seconds. The struggle drains food and a hungry caster can collapse.

## Earth

| Move | Controls and effects | Stamina | Cooldown |
| --- | --- | --- | --- |
| **Bulldoze** | Aim at earth, hold Sneak and release to cut a round tunnel. A longer charge digs farther. | 35 | 3s |
| **Dig** | Stand on bendable ground and hold Sneak while looking into earth. Steer underground with your aim. | 20 + 5/s | 1s |
| **EarthMole** | Hold Sneak on earth to burrow down. Aim along your route and release to spring back up. | 25 + 10/s | 2s |
| **EarthKick** | Tap Sneak at nearby earth to kick up a fan of stones. The ground stays intact. | 24 | 4s |
| **EarthLaunch** | Hold Sneak at exposed earth to mark a spot. Charge for more force and punch to launch nearby targets. Release to cancel. | 28 | 6s |
| **EarthLine** | Tap Sneak at earth, aim and punch to spend the source. Hold Sneak and turn to steer the eruptions across connected earth. | 24 | 0.8s |
| **EarthShard** | Tap Sneak at up to nine earth or metal blocks. Keep them in sight as they rise and punch to fire. Aim at a lifted shard, hold Back and tap Sneak to return just that one. | 20 | 0.7s |
| **Crevice** · Combo | Right-click earth on Collapse. On Shockwave, tap Sneak and then hold it. Anyone with Shockwave can aim at the nearby crack and tap Sneak to close it. | 27 | 0.8s |
| **EarthSphere** · Combo | Stand on bendable earth. Hold Sneak on EarthSurf, switch to EarthArmor and release Sneak. Use your movement keys to roll. Sneak again or switch slots to exit. | 30 + 4.5/s | 8s |
| **Toss** · Combo | Punch, then hold Sneak on EarthBlast. Switch to Catapult, aim at earth and release. Enemies have eight ticks to step off the marked ground. Anyone still marked gets thrown and can take fall damage. | 24 | 3s |
| **OrePull** | Make room in your inventory. Punch ore or hold Sneak on it for two seconds for triple yield. Keep aiming until the ore reaches you. The block turns to stone permanently. Ancient Debris resists extraction. | 9 | 1s |
| **Repressure** | Punch to break stone or soil down into gravel, then gravel into sand. Tap Sneak for a three-by-three patch. These edits are permanent and loose blocks can fall. | 6 | 1s per input |
| **ShapeEarth** · Hotbar | Tap Sneak to open the [building slots](#shaping-blocks). Use Undo before leaving the hotbar. | 1.5 | 0.5s |
| **SandDome** · Sand | Hold Sneak near sand. Punch after formation to harden it for 20 more stamina. From inside, punch a low wall to open one doorway after six ticks. Anyone can use it. Release or switch slots to lower the dome. | 32 + 12/s | 2.5s |
| **SandSurge** · Sand | Tap Sneak at sand. Aim and punch before the lifted blocks fall to throw a blinding wave. A target can take one hit across both stages. | 28 | 1s |
| **MetalGloves** · Metal | Punch to throw. Hold Sneak before impact to pull. Aim at an incoming glove and tap Sneak to counter just that glove. A throw or successful counter costs one iron ingot. | 12 | 1s per throw |
| **MetalStrips** · Metal | Punch to wrap a target or item. Hold Sneak to pull the group toward your aim. Aim at one marked item within six blocks and hold Back as you press Sneak to retrieve just that item. To shatter an EarthSmash boulder, hold Sneak, punch it and release. | 20 | 3s |
| **Shrapnel** · Metal | Punch to fire an iron or gold nugget. Hold Sneak and punch to spend five on a spread. | 16 | 0.6s |
| **QuickWeld** · Metal | Hold iron gear and keep iron ingots in your inventory. Hold Sneak to repair 25 durability at a time. Fully repaired gear can store 249 more. | 6 | 1s |
| **Fissure** · Lava | Punch earth to split it with lava. Tap Sneak to widen the crack. At full width, aim at it and tap again to cool it. | 32 | 4s |
| **LavaDisc** · Lava | Hold Sneak on earth or lava and release to throw. Aim to steer. Hold Sneak again to recall, then release to rethrow. Raise a spinning disc of molten rock. It cuts through earth on the way out and stops at cover on the way back. You get up to three recalls. Releasing early queues the throw. | 24 + 4/s | 2s |
| **LavaFlux** · Lava | Punch toward exposed earth to send a lava wave. It cools to stone before the original ground returns. | 28 | 2s |
| **LavaThrow** · Lava | Punch at a nearby lava pool. Stay on this slot and punch again within 1.25 seconds of each shot, even after a hit. You can fire up to five shots in five seconds. Keep the pool in reach. Each shot needs a fresh block. | 16 | 0.8s |

**Metal supplies.** In Survival or Adventure, carry plain materials for metal moves. Another MetalGloves throw costs 8 stamina. Each MetalStrips shot uses an iron ingot or nugget. If both run out, the move takes 10 durability from worn iron or chainmail armor. Follow-up strips cost 1.6 stamina each and pulling costs 0.8 per second. Each extra QuickWeld repair costs 3.

### Shaping blocks

Aim at connected earth or ice within eight blocks. Leave the entire path and landing space clear. Opening the bar is free. Pay 1.5 stamina when you first use it, then 1.5 per edit including Undo.

- On **Block**, **Wall**, **Platform**, **Pillar** or **Ramp**, punch to raise and tap Sneak to lower. On **PushPull**, punch to push a wall away and tap Sneak to pull it closer.
- On **ControlBlock**, punch to select, aim the preview and punch to place. Keeping the preview costs 0.75 per second. Sneak cancels it.
- Punch or tap Sneak on **Undo** to reverse up to eight unchanged edits, one at a time. **Exit** restores your binds and clears that history. The terrain stays where you left it.

## Fire

| Move | Controls and effects | Stamina | Cooldown |
| --- | --- | --- | --- |
| **ChiReading** | Hold Sneak while aiming at a creature within eight blocks. Its health appears above your hotbar and its effects appear in chat. | 6 | 3s |
| **TwinCrescents** | Aim and punch once. Each blade can be blocked separately. Two blades of fire curve together where you aimed. A hit burns and knocks the target back. | 28 | 5s |
| **EmberTrace** | Stand on solid ground, hold Sneak for 0.4 seconds and punch a floor within 4 blocks. The row follows your facing. Mark a short row of ground. Each spot flares in turn. Jump or step clear to dodge. | 18 | 5s |
| **FireComet** | Hold Sneak to charge for seven seconds, then aim and release an explosive comet. | 80 | 4s |
| **FlameWelding** | In Survival, tap Sneak with an empty hand to mine with Haste and the strength of an iron pickaxe. Each harvest costs 3 more. Tap again or switch moves to stop. | 60 | 1s |
| **HeatRelay** | Tap Sneak at a burning furnace, smoker or blast furnace. Punch the receiving one and keep the slot selected while the heat transfers. | 9 | 4s |
| **InnerWarmth** | Hold Sneak to thaw yourself. Release to stop. Health and other effects stay the same. | 8 | 2s |
| **Jets** | Hold Sneak and steer with your aim for up to 1.2 seconds. Release early to stop. | 5 + 1/s | 1s |
| **FieryCalm** · Passive | At 90% health or higher, fire moves take 20% less time to charge and recover. | 0 | — |
| **FieryRage** · Passive | At 20% health or lower, regain stamina at half speed even during a cast or sprint. Wait out exhaustion before casting again. | 0 | — |
| **Evaporate** · Combo | On FireBlast, tap Sneak and then hold it. Aim at water and release on HeatControl to dry the area temporarily. Swimmers take no damage. | 15 | 3s |
| **FireWave** · Combo | Tap Sneak twice on HeatControl. Face clear ground and hold Sneak on WallOfFire. Each section follows its own strip of terrain and stops at a wall or gap. | 36 | 4s |
| **FlameBreath** · Combo | Tap Sneak on FireBlast and hold it on HeatControl. Aim the cone to burn opponents and ignite ground. Release to stop. | 18 | 1s |
| **FlameRush** · Combo | Hold Sneak, punch and release on FireBurst. Tap Sneak on FireBlast to gather a wave. Let it widen, tap again to launch and turn to steer. | 36 | 1s |
| **RagingFire** · Combo | Keep nearby ground fire in sight. Punch twice on FireBlast and once on Blaze. The columns can support FireBlast shots or boost one FireJet. | 30 | 10s |
| **TurboJet** · Combo | Hold Sneak on HeatControl and release on Jets for a fast leap. Hold Back on release while moving in midair to brake instead. You keep your fall speed. | 24 | 0.8s |
| **LightningSpan** · Lightning | Punch one surface, then punch another within four seconds. Keep the two marks 1 to 10 blocks apart. Strike between two marks. Lightning can jump to nearby targets and travel through water or metal. You can also mark water. Copper, rods and ice follow your server’s Lightning settings. | 32 | 5s |
| **ChargeBolt** · Lightning | Hold Sneak to gather six bolts. Punch to fire individual shots and release to send the remaining bolts in a spread. | 40 | 2s |
| **Electrify** · Lightning | Punch at connected water or metal to slow and weaken opponents. Water also shocks them. Lightningbenders resist the slowing and weakness. | 28 | 2s |
| **JetsCombustion** · Combustion | Hold and release Sneak to boost. Repeat within 1.5 seconds for up to four boosts. Each extra boost costs 10. A fast fall triggers a blast on landing. | 40 | 3.5s |
| **SuperHeat** · BlueFire | Hold Sneak with a smeltable item in hand and room for the result. Each extra item costs 0.6. Custom items need an exact furnace recipe. | 3 | 0.3s |

## Chi

**Daggers** is a Chi branch. DaggerThrow uses real arrows. Its ForceField variant pushes enemies away and Electro briefly restrains them.

| Move | Controls and effects | Stamina | Cooldown |
| --- | --- | --- | --- |
| **Backstab** | Get behind an opponent and punch to damage them and briefly block their chi. | 80 | 0.3s |
| **Bola** | Punch to throw. Hit the same player up to three times to slow them and block chi. Mobs take damage. | 24 | 4s |
| **Jab** | Punch an opponent normally or right-click them with an empty hand to jab. The fourth hit starts the cooldown. | 8 | 3s |
| **NinjaStance** | Punch to toggle speed and jump boosts. Unarmed hits deal half damage. Hold Sneak to charge and release to hide for six seconds. Taking a hit or landing an unarmed hit reveals you. | 100 | 19s for stealth |
| **QuickHands** | In Survival or Adventure, punch to catch a flying arrow or snowball. To craft four arrows, hold a stick, carry flint and hold Sneak. | 80 | 0.5s |
| **FlyingKick** · Combo | Stand on solid ground, hold Sneak on SwiftKick and punch. The leap hits each opponent once and ends when you land. | 18 | 4s |
| **WeakeningJab** · Combo | Punch twice on Jab, then right-click a nearby opponent. The marked target takes 50% more damage for four seconds. | 18 | 6s |
| **DaggerThrow** · Daggers | Tap Sneak to cycle through Normal, Poisonous, Explosive, ForceField and Electro. Punch to throw up to five times, spending one arrow each. Tipped arrows keep their effects. | 16 | 4s |
| **Camouflage** · Passive | Hold Sneak with your whole body in tall grass to hide. Cover lingers briefly when you step out. | 0 | — |
| **Dodging** · Passive | Sneak before a direct hit for a 15% chance to dodge. Falls and environmental damage still hurt. | 0 | — |
| **KyoshiArts** · Passive | Take 20% less damage from bending attacks. | 0 | — |
| **TrainedBody** · Passive | Regain stamina 50% faster after the recovery delay. | 0 | — |
| **WeaponProspector** · Passive | Deal 20% more damage with weapon strikes. | 0 | — |

## Avatar

These five moves require `bending.avatar`. Holding all four elements or receiving an Avatar grant alone won’t give you that permission. **Energy** is an Avatar branch. Seal and Sever also require access to that branch and the move itself.

| Move | Controls and effects | Stamina | Cooldown |
| --- | --- | --- | --- |
| **ElementSphere** · Hotbar | Punch to summon four rings. Select a shot and punch to fire. Hold Sneak to fly. Punch twice quickly while sneaking or select Ending to exit. | 75 + 20/s | 100s |
| **EnergyBeam** | Hold Sneak to fire along your aim. Punch to cycle colors. Release to stop. Walls block the beam and opposing beams can collide. | 40 + 24/s | 30s |
| **SpiritAvatar** · Passive | Receive PrimalLink or PrimalLink2 from a spirit. Below 30% health, you enter Avatar State and clear harmful effects if the move is ready and you have enough stamina. Heal to 30% to reset. | Avatar State | Avatar State |
| **EnergySeal** · Energy | Face a player within three blocks and hold Sneak for four seconds. Their bending stops for 60 seconds, even across logout or restart. | 80 | 30s |
| **EnergySever** · Energy | Operators only. Face a player within three blocks and hold Sneak for eight seconds. Their bending stays locked until restored. | 80 | 30s |

**ElementSphere.** Each ring starts with 20 uses. A shot costs 5 stamina. Air pushes, Earth leaves a temporary crater, and you can guide Fire and Water with your aim. Stream spends 25 stamina and two uses from each ring on one blast, ending the sphere.

**EnergyBeam.** Turn while firing to [curl a shot around cover](elemental-interactions.md#beams-and-blast-effects). Your hand moves first and the tip catches up about a quarter of a second later. The whole bend needs a clear path. Each punch sends a new color along the strands. Use blue for damage. Try green to heal, orange to ignite or gray to hide a target.

**Energy locks.** Hold the same slot and keep the target in sight. Releasing early or losing the target cancels the charge without spending stamina. A lock stops casts and passives but preserves elements, binds and toggle choices. An operator or the console can use `/b energy restore <player>` even while that player is offline.

## Changes to familiar moves

| Move | What to do |
| --- | --- |
| **AirScooter** | Steer over stairs and slabs. The scooter follows the tread below you. |
| **AirSpout** | Hold Jump to rise. Under a low ceiling the top ring narrows. Move out from underneath to keep rising, or Sneak to descend. |
| **AirBreath** | Aim steeply down at solid ground to launch yourself once per exhale. |
| **AirSuction** | If your chosen destination flashes red, aim at a point more than one block from it and within range. Punch again while the mark is still active. The failed pull costs no stamina. |
| **Tornado** | Low ceilings limit both the funnel and how high it can lift targets. It grows back as you move into open space. |
| **FastSwim** | Look level underwater to keep your depth. Tilt up or down to resume climbing or diving. |
| **HealingWaters** | Punch a recipient to switch. A miss keeps the selection. If range or cover interrupts healing, get back in range and in sight within 12 ticks. Healing resumes on a scheduled pulse once the stream reaches them again. Missed pulses are lost. Start a fresh cast to heal yourself. |
| **PhaseChange** | Hold Sneak to melt ice, release it and punch the exposed meltwater to refreeze it. You can do this while the melt is still active. The new ice counts as bent ice. |
| **WaterManipulation** | Turn and punch to redirect your moving streams, even during cooldown. Once the move is ready, the same punch can also launch a new shot from a repeat source. That shot costs stamina. |
| **WaterRing** | Punch to fire the portion closest to your target that has a clear path out of the ring. With PhaseChange, aim at a moving portion and punch to freeze just that shot. |
| **IceWave** | If the wave hits you, move out of the marked area within six ticks. The ice forms around the impact point and cannot spread through a solid wall. |
| **WaterBubble** | Swim away after releasing the bubble. The remaining air closes from the outside in at its last position. |
| **Torrent** | To steer by crosshair alone, hold Back when you punch to throw the ring. Punch again to freeze on impact with Icebending. |
| **OctopusForm** | Strike through a visible, connected tentacle. A blocked or missing arm leaves a gap in your reach. |
| **Collapse** | Hold Back and punch to drop a column by one block. Punch normally for a full drop or tap Sneak for a wall. |
| **EarthGrab** | If your server uses the movement trap, a stone ring warns you shortly before it releases you. |
| **EarthSurf** | Sprint and punch to start. The crest follows your speed. Hold Back to slow down, release Back to speed up and tap Sneak to dismount. |
| **EarthTunnel** | If your aim slips, look back down the original tunnel within six ticks. Punches during the pause do nothing. |
| **MetalClips** | Aim at a fully wrapped opponent and hold Sneak through the six-tick warning. If they break sight or range, press Sneak again for a new attempt. |
| **Tremorsense** | Foot dust stops at takeoff. Heavy falls can send a pulse when the target lands on bendable ground. |
| **Ground Listening** · Tremorsense | Aim down at the dry earth under your feet, hold Sneak and punch. Stay still for one second to hear whether someone sprinted left, ahead or right, even around one corner. Walking can go undetected. Costs 12 stamina with a six-second cooldown. |
| **FireJet** | Look straight up for a steady vertical launch. Tilt away to resume steering. |
| **HeatControl** | If cooking pauses with a low ember, make room for the cooked item in your inventory. |
| **FireBreath** | Stand still and aim steadily for eight ticks to focus the stream once per cast. Move or turn to resume normal steering. |
| **Illumination** | Hold Sneak briefly to dim your light. Stand to bring it back to full brightness. |

## Team Combos

Invite one partner with `/b teamcombo <player>`. They have 60 seconds to click **Accept** or **Decline**. Once they accept, you enter **Team Combo Mode** together. You can play with your confirmed partner regardless of your Minecraft scoreboard teams.

Look for **⚡ Team Combos** on the sidebar. Your link survives death, logout, world changes, reloads and restarts. Use `/b teamcombo` to check your status and `/b help teamcombos` to see the recipes. Either player can end the link with `/b teamcombo leave`. Leave before switching partners or modes.

### Cross-element recipes

1. Each player binds and selects their move. One player casts the **opener** normally.
2. Hit the opener’s **live effect** with the **finisher**. Linked pairs leave no combo trail. Stay within **12 blocks** and in sight of each other when the moves meet. If you miss, the moves stay separate.
3. Keep your role slots selected after the moves fuse. For a held combo, both players have 0.6 seconds to hold Sneak. The effect begins when both are holding. Either player can release to end it. For other combos, punch when prompted or sneak to cancel. Your link stays active.

**Solo (OP only).** Use `/b teamcombo solo`. Only solo mode gives you a visible trail. Each point lasts **six seconds**. Cast the opener, switch slots and hit your own effect or trail with the finisher. For matching moves, cast twice on the same slot. MetalClips requires two real hits on the same wrapped target. Stay on the finishing slot and hold Sneak yourself for a held combo.

Use the usual sources for both moves. Normal costs and cooldowns apply even on a miss. When the moves fuse, each player pays only what’s left of the listed stamina after their move’s starting cost. In solo mode, both starting costs count toward one payment. If you already spent more, you pay nothing extra and get no refund.

| Recipe | Opener | Finisher | Where to hit and what happens next | Stamina each | Cooldown |
| --- | --- | --- | --- | --- | --- |
| **DragonDance** | FireBlast | AirSwipe | Sweep through the fireball in flight. Air steers the flame for four seconds. Only the hot tip hits as the tail curls behind it. | 30 | 12s |
| **TidalFault** | Shockwave | WaterManipulation | Send water into a Shockwave crest over level, exposed bendable ground. Geysers erupt from the point of contact along the crack. | 28 | 10s |
| **MoltenSiege** | EarthBlast | FireBlast | Hit the flying rock with fire. Earth has five seconds to aim and **punch** to throw the molten boulder. | 34 | 14s |
| **Cloudburst** | WaterManipulation | AirBlast | Hit the moving water shot with eight clear blocks overhead. Air looks around to steer the cloud and **punches** to release the rain. | 24 | 10s |
| **Eclipse** | DarkBeam | LightBeam | Hit DarkBeam’s tip to form a four-second guard. Dark faces the incoming bending shot. Once the charge arrives, Light has three seconds to aim and **punch** to fire it back. Requires PvP and water interception. Ordinary arrows pass through. | 28 | 12s |
| **BreakingPoint** | Catapult | QuickStrike | Stand on connected earth with QuickStrike selected. While your partner is airborne, **punch the block they launched from**. Face the launch direction and **punch again** in midair to kick. FlyingKick must be ready. | 24 | 9s |
| **Thunderstorm** | Torrent | Lightning | Strike Torrent’s ring or stream with eight clear blocks overhead. The Lightning player aims three strikes. Watch for a warning circle before each bolt. As with Lightning, the bolts can arc through water or metal. | 34 | 15s |

### New team techniques

| Technique | How the moves meet | Control | Stamina each | Cooldown |
|---|---|---|---:|---:|
| CloudBending | Sweep AirSweep through a WaterSpout column. The cloud takes one draw from the spout’s original support when both players hold Sneak. Air guides the mist. | Hold | 28 | 12s |
| Slurry | Send EarthBlast into a moving Surge wave to turn it into heavy mud. | Hold | 28 | 12s |
| WaterSaw | Cross two WaterManipulation streams within six blocks of a source both players can bend. Both hold Sneak while the second steers for up to six seconds. Only the teeth deal damage. A wall shortens the blade and its reach. Full water sources, bubble columns and natural ice last. Finite sources such as bent ice, snow and plants pay one draw per second. The saw switches to another nearby source when needed. | Hold | 30 | 12s |
| SiegePillar | Land AirSlam on a pillar from RaiseEarth. The impact sends a rupture through the ground. | Impact | 30 | 12s |
| PalaceBreach | Raise two touching ridges with RaiseEarth. Stay close to ride the moving wall. | Hold | 34 | 15s |
| AirNation | Overlap two Tornado funnels to pull airborne targets down. | Hold | 38 | 20s |
| CycloneShield | Bring Tornado into the edge of AirShield. The shield stays in place. | Hold | 34 | 16s |
| Colossus | Throw EarthSmash against a RaiseEarth wall to topple a slab. | Impact | 36 | 18s |
| BeifongAssault | Land MetalClips on the same opponent while the first wrap is still active. Keep both cables clear and stay at least 90° apart around the target. Solo needs two hits without the angle requirement. | Hold | 32 | 14s |

With permanent earthbending enabled, SiegePillar sends the impact down the original pillar and Colossus tips its slab beside it. Both leave the permanent pillar in place. PalaceBreach requires two distinct ridges that are still standing, even in solo mode.

Use the regular combo sequences for AirSlam and AirSweep. Stay on the final move in the sequence.

**Strengthening AirNation.** Join a founder’s scoreboard team or have an active partner link of your own. Direct an AirBlast into the active funnel while sneaking. Keep holding Sneak on AirBlast to contribute. Each helper pays their own stamina. The vortex shrinks when helpers stop. The original two casters must both maintain it.

| Benders | Radius | Height | Maximum total time |
|---|---:|---:|---:|
| 2 | 5 | 12 | 5s |
| 3 | 7 | 17 | 7s |
| 4 | 9 | 22 | 9s |
| 5 | 12 | 30 | 12s |

### Undertow Rescue

**With your linked partner.** Only the caster binds `UndertowRescue`. Stand on the bank, aim at your swimming partner within seven blocks and hold Sneak. When the foam reaches them, the current picks them up automatically. Keep holding until the swimmer reaches the edge and can climb out.

The swimmer can sneak or swim sideways to leave the current. Moving away from the bank, switching slots, releasing Sneak or taking damage breaks the caster’s hold.

**Solo (OP only).** Enter `/b teamcombo solo` and bind `UndertowRescue`. Only you can ride this current.

1. Stand on the bank, aim at open natural water clear of players and hold Sneak.
2. When the foam reaches the mark, release Sneak. Stay on the same slot.
3. Swim into the foam lane within 10 seconds. The current picks you up automatically and carries you back to the bank. Sneak to cancel.

In both modes, pickup spends the caster’s stamina and starts the cooldown.

## Combining moves

- **Catch a shot in flight.** Prepare WaterManipulation first. Fire at a distant target and switch to PhaseChange while the stream is moving. Press Sneak before the hit to add FlashFreeze. Pressing it after impact is too late.
- **Roll up a ledge.** Stay on bendable earth throughout the EarthSphere combo. Keep EarthArmor selected and walk against an earth ledge with room above it to climb. The shell absorbs hits, but enough damage will break it.
- **Spend bent ice.** One natural ice block can fuel repeated casts. Ice from Torrent or PhaseChange supplies one unit per eligible block. Allow one for WaterManipulation, two for IceBlast, sixteen for Torrent or OctopusForm and twenty-four for WaterArms.
- **Switching materials** — When the last patch runs short, keep the same slot and aim into open air for a repeat cast. Torrent can switch from bent ice to a large enough plant patch with Plantbending. EarthBlast can switch from sand to stone. Each move still needs a full draw from a compatible source. Ice-only and lava-only moves keep their restrictions.
- **Choose your fuel.** For RagingFire, keep ground flames in view before starting the combo. For HeatRelay, start at a furnace that’s already burning. Its remaining burn time supplies the receiving furnace.
- **Find a new source.** Make the first selection yourself. With [repeat draws](elemental-interactions.md#repeat-draws) enabled, EarthKick, EarthLine, EarthShard, Stream and Whip can look for another suitable source when you repeat the move on the same slot while aiming into open air.
- **Watch the ground.** The passages from Dig, Bulldoze, EarthMole and Crevice use the usual two-minute recovery. Borrowed lava sources, Toss steps, EarthLine trails and FireComet craters also recover. ShapeEarth, ShapeIce, Repressure, Reshape and harvesting can leave permanent changes.

See [elemental interactions](elemental-interactions.md) for shared reactions, source selection, region protection and recovery.

### Server settings

Look under the parent element in `config.yml`, even for a branch move. Use `Abilities.Air.SonicBlast.Range` for SonicBlast, `Abilities.Fire.Passive.FieryCalm.HealthThreshold` for FieryCalm and `Abilities.Earth.EarthSphere.Combination` for the EarthSphere recipe. Set stamina under `Stamina.Abilities.<move>` with `Activation` and `PerSecond`.

Set the move’s main `Cooldown` in milliseconds. Where `SourceCooldown` appears, it records the original timing in ticks for reference. Most other timers use ticks. For a two-minute return, `Toss.Duration` uses 120000 milliseconds and `EarthLine.TrailRevert` uses 2400 ticks.

The new branch permissions are `bending.air.soundbending`, `bending.chi.daggers` and `bending.avatar.energybending`. Parent and move permissions still apply. See [server configuration](maintainer-guide.md#server-configuration) for how edits and reloads work.
