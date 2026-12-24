# November 18 behavior port

[Latest source changes and the Torrent throw](#wave-179-source-changes) · [Last installed build and earlier results](#verification)

## Baseline and scope

The PSH baseline is `bd955636b17b0b99a3c6ed0be083e008d85d7fdd`. This pass compares the existing [PSH ability inventory](avatarwilds-parity.md#source-dispositions) with the **November 18, 2026** Paper 26.3 release `live-menu-20261118`. Its `WildsBending.jar` SHA-256 is `afae492f25019152cde3e97259b2312c1de65df9bc1c6a28e9b323fd751b4bb4`. The release manifest matched all 39 installed first-party JARs. The November gameplay source is the corresponding Paper plugin tree, including `wilds-bending`, `wilds-ability-support` and the element packs. The version string alone is insufficient to identify this build.

The comparison uses the registered factories, their actual session and input handlers, the shared bending and ability support code, the sidebar and the installed ability settings. In particular, a class or factory ending in `2` can implement an ordinary existing move. Other similarly named classes are inactive or separate abilities. Keep the existing PSH registry and the parent's public identity when the reference splits an ability into several sessions.

The destination remains a standalone Spigot plugin. This pass brings over behaviors of existing moves, their player controls and necessary support. It adds no new moves, Spirit variants, mod dependencies, resource packs, progression tree, NPC combat system or server services. The ordinary command is `/b`, WaterSpout is wave-first, WallRun stays global and stamina has one HUD gauge on the boss bar.

## Inventory and dispatch

The [178-row PSH inventory](avatarwilds-parity.md#source-dispositions) includes aliases, helpers and inactive legacy code. Of these names, 155 match installed November ability keys. The settings file contains 151 matching activation and upkeep pairs. The four remaining direct matches have no base fee in November. They are global WallRun, TrueConnections, PrimalLink and EnergyTransfer. The last of these still moves stamina between players. Counts of matching names are useful for tracing settings. They do not measure gameplay coverage.

| Reference evidence | Treatment |
| --- | --- |
| `EarthAbilities.catalog()` | Follow `blast2()`, `shockwave2()`, `pillars2()` and `MetalClips2Session` for their actual public moves. `columns(false/true)` and `earthDome(false/true)` dispatch to the original column and dome sessions. Keep optional physical terrain for previously configured servers. |
| `OriginalEarthColumns` and `OriginalEarthDome` | Measure the dry mass before moving it. Wait for a clear rider path. Share a wall’s first payment and begin the group duration after its last shift. Once a lift or edit is admitted, a later veto can stop the motion without refunding the activation. |
| `Tremorsense`, `AirAgility` and `Lumen` | Keep the existing PSH names for sensing, sprint and contact. Saved LuminousCorruption binds now load as Lumen. |
| Hidden parts of shipped moves | EarthDomeHidden, both Beam charge helpers, PossessRecoil, Bottlebending, PlantRegrowth and the Whip, Freeze and Spear children remain internal. The disabled November WaterArms2 entry creates no additional move. |
| PSH-specific and inactive entries | Keep ChiAgility, ChiSaturation and Smokescreen under their existing settings. Keep the existing status of PlantTether, the three LavaSurge entries, DarkAlliance and the Dark, Light and Spirit blast helpers. |

## Player controls

- `/elements` and `/b choose` open the server inventory picker. `/elements <element>` opens confirmation. A first `/b choose <element>` on an empty profile applies immediately. Replacing permanent elements or existing bindings opens a review. Both routes use the current profile, eligibility, change events and existing choose permissions. An open confirmation is invalidated by a profile change.
- `/b help` links to the browser. `/b help <move>` includes supported alternate inputs, required binds and numbered mode cards. The shortcuts `h`, `b`, `c`, `d`, `t`, `p`, `pa`, `s`, `cr`, `w` and `rm` are completed only for visible commands. `/b display binds` shows the ordinary loadout underneath a temporary bar. When a chat plugin wraps a command sender, the connected player still owns the bar, mode and active links. Help hides quick binds during a temporary bar.
- Toggle choices survive reconnect and reload. Disabling a parent suppresses the child without erasing its own setting. Clearing a set preflights every slot. A veto or an intervening change aborts replacement. A stale connection cannot take ownership of the replacement profile's hotbar.
- `/b status` reports the selection, resource and running timers. `/b status feedback` opts into throttled session feedback. A live permission, restriction, cooldown or canceled start can give a specific reason. A miss does not imply a failed permission check.
- Flight, WaterArms, SelfScale and LightForm show their actual controls on the sidebar while active. Source, child and primary timers have separate identities. While a Spirit mode bar is active its underlying binds cannot start right-click combos or take mining input. The sidebar yields to a foreign scoreboard and uses the gameplay scoreboard for team membership.

### WaterManipulation, grass and RapidPunch

- **WaterManipulation** uses `Properties.Water.DynamicSourcing`. Tap sneak at a valid source, aim and punch. You can tap sneak during flight to choose a different source. A valid remembered source works when aiming away. On current defaults, a ready punch redirects your moving streams and fires the held shot or draws from a nearby eligible source. The next draw can switch between water, plants, snow, ice and other sources the caster can use. A punch during recovery still steers the moving streams. A rising stream finishes its lift first.
- With empty hands and no active shot, a ready punch can select terrain. Sneak with no valid remembered source or aim clears an unlaunched selection. Selection is free. Each launched terrain shot pays separately. Full water and bendable ice survive a draw in the current source. A finite source supplies one physical unit per shot. An idle punch can prepare a bottle. A second punch launches the selected shot. An eligible hostile stream can be taken over for one activation. Range, world, chunk, ownership, permissions and protection still apply.
- The November release has both recall and multi-shot steering. `BendingEngine.java` sends input to detached shots before the active selection. `SourceShot.java` ignores redirects during lift. The previous PSH path kept source memory but preferred close water in some cases, returned early on a held shot and steered only the newest flight. No reference starts an endless series of free terrain shots from a single selection.

- **RaiseEarth** targets the soil under short grass, tall grass, ferns, passable flowers and layered snow. Left-click for a pillar or tap sneak for a wall. Both halves of a tall plant must be available. The pillar checks region access before moving soil and prevents its selection click from also harvesting the plant.
- **Torrent and OctopusForm** use the same draw of 16 nearby plant blocks. Left-click a source, then hold sneak. With Plantbending, short grass and the grass block underneath are separate sources. A two-block plant counts once. An insufficient draw shows the available count on the caster’s action bar and leaves the patch and stamina intact. WaterManipulation needs only one plant. Tap sneak to select it and then left-click to send the stream.
- **RapidPunch** needs one attack. Stay within range with a clear line of sight. By default it attempts four strikes on successive ticks for two damage each and charges 80 stamina once. Each confirmed impact adds a hit to the action bar, alternates the contact spark and steps up the pitch. Refreshing a Chi block keeps its duration without replaying the opening sound. A target that leaves range can interrupt the sequence. Vanilla may merge multiple arm or hurt animations.

**Why the punches are tick-spaced.** The [original implementation](https://github.com/ProjectKorra/ProjectKorra/blob/982218af901c018fb479eb0ca9f2a3bcef0bd9ab/core/src/com/projectkorra/projectkorra/chiblocking/RapidPunch.java#L24-L66) compares the wall clock with a timestamp fixed at zero. Its declared 500 ms interval never delays a second strike. November's `OriginalRapidPunch` uses four strikes spaced one game tick apart. PSH keeps those defaults, ordinary protection, configured damage and the target's unrelated damage immunity.

## Shared mechanics

| Reference area | PSH implementation |
| --- | --- |
| Input, recipes and loadouts | `BendingListener`, `ComboManager`, `MultiAbilityManager` and the family input helpers distinguish ordinary punches, confirmed contacts, sneak edges, use and a mode selection. A direct melee attack reserves its swing even if another plugin cancels it. For QuickStrike, SwiftKick and RapidPunch, native empty swings hold their first target until the next tick. A matching attack takes priority in either callback order. A slot change or veto discards the held aim. A held AirShield admits the configured AirStream steps without also firing the selected move. An accepted combo consumes its finishing gesture. |
| Source selection and drying | `BlockSource` remembers eligible sources per family and gesture, checks range, world, chunk and access again, and prevents a selection punch from also mining its source. `WaterSourceVolume` and `PlantRegrowth` handle finite draws, temporary sources, containers, exposed cells and staged drying. Sustained payment waits for the draw. Player edits take precedence over regeneration, including a replacement with an identical dry sponge. Earth gestures do not overwrite a water selection with wet mud. Disabling dynamic earth sourcing requires a current aimed source. |
| Damage, restraints and consent | `DamageHandler` observes the native hit, respects changed eligibility and distinguishes a veto from accepted damage. Rapid contacts temporarily lower the native damage threshold for that hit. They preserve explicit invulnerability and restore an unchanged prior threshold on rejection. `FootRestraint` and `MovementHandler` release their own effects at lifecycle boundaries. A denied hit cannot interrupt EarthGrab or Suffocate. |
| Terrain and equipment | `TempBlock`, `EarthAbility`, `TempArmor` and their listeners protect exact owned states, including piston destinations, multi-block placements, buckets, drops, explosions, entity changes, temporary gear, unloads and occupied restoration. A new player placement takes priority even when its material is identical. Bucket pickup, dispensing and piston heads cannot harvest or displace borrowed fluid. |
| Projectile contacts | `CollisionManager` and `CollisionInitializer` register the existing projectile families, handle launched children individually, honor explicit addon pair overrides, and mirror changes to the hit result. A prepared shot has no projectile hitbox. |
| Costs and settings | The pool and per-move charges remain in `config.yml`. A successful exact payment completes before exhaustion, with one recovery deadline. Multi-target upkeep uses a single debit. See the migration table below. |

### December 12 cross-ability review

The comparison followed registration, gesture dispatch, payment, contact and cleanup separately. Of the 178 inventory entries, 164 have individual rows in the family review. The remaining 14 are the separate WaterManipulation dispatch review, Bottlebending, PlantRegrowth, PlantTether, three WaterArms children, two beam charges, PossessRecoil, DarkAlliance and the three legacy Spirit blasts. This inventory includes dormant code and aliases.

| Area | Behavior carried into the Spigot implementation |
| --- | --- |
| Terrain and movement | Resolve permitted grass, flowers and ferns down to soil without tracing through a solid obstruction. Recheck the whole cover and support at use. EarthBlast marks intact ground on sneak and lifts directly from the source on punch. The earlier hovering style is optional. Both use the configured collision volume after launch. A single clearance helper also serves FireManipulation, Combustion and FrostBreath. |
| Earth | EarthPillars pins its original support and rechecks movement after callbacks. Shockwave recognizes a sampled landing without double-triggering from native fall damage. Blind Tremorsense sends limited, protected activity cues to the observer. |
| Water and Ice | Shared source history, denied-plant hints and finite shortfall feedback cover additional consumers. HealingWaters charges finite draws on the first pull. Reusable water and bottles wait until charged. WaterArms checks the full supply before gathering. Finite draws pay on first pull and reusable or portable water waits for overlay approval. Both spent hands start recovery without deleting travelling spears. Existing ice can thaw after OctopusForm ends. Slow recovery belongs to the IceSpike victim. |
| Air and Fire | AirSuction can work on AirSpout. AirBurst requires its release bind. AirSwipe respects harvest vetoes. AirBreath drops denied contacts from its exit push. FireShield admits matching combo gestures while reserving other casts. Blue Fire affects the applicable damage once. Lightning cancels an unlaunched off-slot charge. HeatControl distinguishes a terrain activation from individual cooking costs. |
| Chi, mobility and shared inputs | Preserve actual contact and charge only accepted restraints. Coalesce matching swing and contact callbacks for WallRun. Flight accepts the block-use path. Suppress stale combo patterns after blocked, exhausted, disabled or protected input. Resolve the EarthPillars, FireSpin and FireWheel release recipe before consuming its history. |
| Spirit | A successful Primal merge closes the owners' tethers. Refusal leaves them intact. Immediate Spirit contacts consult Shelter without waiting for the scheduled collision sweep. |
| Commands | Stock help explains alternate controls, prerequisites and recovery. Server-authored text survives exact stock corrections. The combo browser uses live gates. Command menus separate reading status from toggling session feedback. Stamina still has one boss bar. |

### Wave 179 source changes

**December 12, 2026.** Wave 179 built and started on Spigot 26.3. The behaviors below describe the source changes relative to the November Paper plugin. See [verification](#verification) for the limits of the startup check.

#### Thrown Torrent and other moving effects

With the ring ready, **hold sneak, punch and keep looking where the stream should go**. Punch again to arm freezing on impact. Releasing sneak before the throw sends the expanding wave. Releasing during the throw ends it.

The old throw rebuilt the arc up to its first obstruction. A single blocked position could discard the rest of the ring. A look ray could also aim at the cast's own water. Returning to an occupied cell then dropped the tail even when no new head block could be placed. The visible stream could shrink to one block in the middle of a throw.

- `OriginalTorrent` tracks an ordered path. `Torrent` now carries its last ring into the throw, keeping up to 11 samples at the stock 220-degree arc. A sample can share a block with its neighbor or be hidden by terrain. The cast reuses its own visible water and releases only departed cells. Each movement update takes a single step and each victim is considered once per frame. An impact or maximum range can still shorten the stream. Eleven samples do not guarantee eleven distinct blocks.
- `BlockSource` continues a steering ray past the caller's exposed temporary pieces. Ordinary selection still sees the first source. Torrent ignores only its own stream. WaterManipulation redirects past the caster's other moving WaterManipulation shots. IceSpike can steer through and revisit its own short-lived trail. Real blocks and unrelated temporary layers keep their usual rules.
- WaterManipulation keeps fractional movement, ages its three display positions through natural water and reuses a returning segment. TorrentWave budgets distinct cells in the current frame. SurgeWave retains overlapping discs, SurgeWall keeps collision points between movement updates and OctopusForm uses active roots. WaterArms no longer loses a usable tip to a blocked intermediate visual. IceBullet can leave its own shell. IceWave and WaterSpoutWave share one advancement per update.
- Aiming and gusts test the corners actually crossed. A straight north or south aim and zero-radius centers now have defined geometry. AirSwipe loses only touched rays. FireManipulation retains unaffected strands, subject to a clear common launch point. A blocked FireShots preparation leaves launched bolts intact. These independent fire paths deliberately improve on the November behavior.
- EarthArmor accounts for its own lower piece during descent. Optional legacy EarthBlast movement retains fractional steps. The inactive LavaSurge helpers retain valid pieces without gaining any registration. Swap loses only the contacted portal and Intoxicate loses only the contacted pulse. Orb, both Wishes and Pandemonium keep safe pieces visible when an individual display is obstructed.

#### Remaining November controls and behavior

| Area | Source behavior |
| --- | --- |
| IceBlast and IceSpike | IceBlast has one prepared or flying shot. A blue-ice preview uses the existing display option and packed-ice particles pulse every four ticks. The selection expires after 200 ticks. Punch to pay and launch. Recovery follows the paid shot's end. An existing IceSpike flight takes a punch even on a missed redirect. A prepared blast can still launch on that punch, without a second pillar attempt. |
| WaterArms, WaterSpout and IceWave | WaterArms spends 24 finite units at first pull and waits for staged drying. Reusable and portable draws wait for hotbar acceptance. Spent spears finish their own routes. IceWave can attach and pay during a released wave's shrink. Detached ice and pending confirmed cages finish under their original owner. An interrupted ride cannot keep placing new trail cells. |
| Portable water and FastSwim | An idle WaterManipulation punch prepares a bottle. Punch again to launch. A paid Surge can return an eligible bottle on normal completion, including a natural draw with an exposed water endpoint and an ordinary empty bottle. An interruption discards the claim. A new FastSwim press held across a configured recovery can resume when ready. A duration limit still requires release. |
| Fire and Flight | Lightning considers nearby rods even when aiming at an entity. Blaze pays once on the first advancing branch. A normal slot change keeps a held Combustion charge. Editing its bind still interrupts it. Recovery follows the committed shot's end. Flight sends a single invitation with the ten-second acceptance deadline and the sneak-to-leave control. |
| Combos | The dispatcher tries eligible matches on the same input. A refused start leaves later recipes and the ordinary move available. Acceptance consumes the finishing gesture. EarthDome retains actual block-use state and Immobilize uses the real victim when present. Operators can use the debug bind shortcut for eligible shipped combos. Punch to start, with normal gates, source requirements and costs. Automatic links, hidden helpers and passives remain outside that shortcut. |
| Passives and profiles | `/b passive` and `/b display passives` distinguish saved preferences from effective suppression. Disabled rows omit individual toggle links. The typed command can still store a preference. Offline `/b who` shows the last known bending toggle where available. Old rows with no value remain unknown until a login supplies one. |
| Spirit tethers | Wither, Resistance and copied non-regeneration grants can finish their remaining lifetime of up to 60 ticks. Mirrored damage and healing use the current link. A later external monitor that could veto a native event requires deferred confirmation. A broken or replaced link cannot inherit a pending transfer. |
| Primal links | Automatic PrimalLink evaluates every five ticks and uses spectator follow at the companion. Only a live PrimalLink2 offer reserves consent. The two players must come within four blocks and release sneak for acceptance. Either can sneak to leave. PrimalLink2 recovery begins on exit. The follow return record restores the original mode and flight settings. |
| Calling and the rifts | Vexes, Withers and Wardens can pursue valid targets and take damage. Attacks keep owner attribution, protection and target restrictions. Summons cannot farm loot or damage terrain. A Warden darkness event does not reliably identify the source when several Wardens pulse together. |

PSH keeps the existing ability registry, global WallRun, wave-first WaterSpout, reusable ice, layered-snow targeting, owner tuning and protection hooks. No resource pack, new ability, Spirit variant or mod runtime is required. Native AI, plugin event order, restoration under external vetoes and actual client rendering remain unverified.

### Reusable ice and earth under snow

**Historical Wave 178–179 behavior.** The [current ice supply rules](elemental-interactions.md#repeat-draws) supersede the two ice rules below. Only natural ice remains reusable.

- A single ice, packed ice, blue ice or frosted ice block can supply a whole draw, including repeated WaterManipulation shots and the full Torrent or OctopusForm ring. Icebending eligibility, protection, stamina, cooldowns and launch requirements still apply. A finite snow draw cannot spend neighboring ice.
- This is an owner-requested departure from November's ordinary Water costs. Sourcing no longer dries the block, covers the origin with gathering water or mass-thaws a borrowed Torrent formation. A temporary ice layer retains its owner and normal lifetime. Deliberate melting, natural thaw and the original ability's expiry still apply.
- Earth targeting treats Minecraft's `SNOW` layers, including the eight-layer state, as cover over the immediate ground. It does not turn a snow block or powder snow into an Earth source. A side hit and a recalled source also respect the layer's protection. Snow remains available for Water according to its own costs.
- Ground pickup and rising columns account for thick layers without making other snow transparent to launched projectiles. Temporary terrain records the snow depth and supporting block independently. Permanent column movement displaces the layer without harvesting it. Upward movement still checks the rider's entire footprint and headroom.
- Exact stock help for WaterManipulation, Torrent, OctopusForm and RaiseEarth is refreshed on load. Custom instructions are preserved.

### Turning and casting in one tick

On Spigot 26.3 a player can turn and punch before the Bukkit eye location reflects the new horizontal direction. The server accepts the rotation and publishes it in `PlayerMoveEvent.getTo()`. Both feet and eye locations can still use the previous head yaw until the entity updates. With two streams in flight, a punch received in that interval used to steer both down the old line.

- [BendingListener](../src/main/java/com/projectsevenhavens/BendingListener.java) observes move events, including rotations in place. It keeps a turn for the exact player and current game tick. Canceled movement, teleport, respawn, world changes, disconnect and reload discard the turn. Vehicle movement cannot supply it.
- [GeneralMethods](../src/main/java/com/projectsevenhavens/GeneralMethods.java) keeps the live position and pitch. It substitutes the accepted yaw only while the prior head direction remains and the live body-facing quadrant agrees. The input changes no player position, rotation or velocity. The [source helper](../src/main/java/com/projectsevenhavens/util/BlockSource.java) uses one eye sample for the projectile's entity and terrain rays.
- Directional casts use this aim at their existing decision points. Examples include an AirBlast launch, Chi contact selection, EarthBlast and WaterManipulation redirects, FireBlast, IceSpike, WaterArms and Spirit targeting. Existing visibility, range, terrain, teammate and protection checks still decide what the cast can reach.
- Spigot can omit move events for small turns. A punch that arrives before a rotation has no future direction to read. Without an accepted turn, the live Bukkit view remains authoritative. No extra tick is added before a cast.

## Recovery after an interruption

The November plugin tracked temporary blocks and borrowed armor. The Spigot port uses the persistent data saved with the affected chunk or player.

- Each recoverable non-tile terrain cell stores its original and installed block data, its location and an ownership identifier. On startup, reload or chunk load the plugin checks that the saved record still belongs to the cell. Chunk loads queue coordinates for the server tick so recovery cannot recurse into Spigot's spawn ticket processing. Edits can check an individual queued cell before the scan. A guard prevents harvesting borrowed blocks while a profile loads. Once recovery has identified a saved fluid cell, level changes wait for restoration even in a world where bending was disabled. It retries an occupied restoration. A confirmed replacement ends the old claim. A mismatched or invalid record cannot authorize a write.
- Temporary armor uses separate records per slot and verifies the owner, slot and exact substitute. The old item has to round-trip through the Spigot item format before the slot can be taken. On reconnect, respawn or reload, the plugin checks the record and the item that is actually equipped before restoring anything. A conflicting item stays in place.
- These records depend on the last successful Minecraft save. They cannot recover data that the server never wrote. A change to an identical block outside Bukkit events is indistinguishable from the original temporary block. Keep world and player backups together. Block entities, inventory contents inside blocks and permanent earth edits are outside this mechanism.

## Existing abilities

The following groups summarize changes and intentional differences from the November handlers. [Earlier dispositions](avatarwilds-parity.md#source-dispositions) remain useful for unchanged names, helper classes and legacy compatibility.

| Family | Active paths and decisions |
| --- | --- |
| Air | AirBlast, AirSuction, AirBurst, AirSwipe, AirBreath and AirSweep track launched movement, per-ray contacts and accepted wall impacts. AirShield, Tornado, Twister and AirStream distinguish maintained channels from the next allowed recipe step. Suffocate, AirScooter, AirSpout and Flight check movement, mode ownership, fall state and dismounts. The passenger must accept. |
| Chi, Avatar and passives | QuickStrike, SwiftKick and RapidPunch can acquire aimed targets on an empty swing. Actual entity contact takes priority. Paralyze and Immobilize keep their different eligibility paths. AcrobatStance, WarriorStance, HighJump and WallRun retain PSH stance and activation rules with the movement changes. Avatar benefits are scoped to active effects. |
| Earth | EarthBlast marks for free and pays on each direct launch. The stone advances one cell every four ticks by default. A ready punch can take a new permitted source. EarthSmash can board the held boulder by use and checks its route along terrain. EarthGrab, EarthArmor and EarthTunnel recheck ownership. RaiseEarth, Collapse and both EarthDome routes keep a shared payment and restoration deadline per group of columns. A projected dome pays when the trail launches. EarthPillars and Shockwave have separate optional physical terrain settings. Tremorsense shows private terrain cues for visible contacts, including movement, landings and accepted edits. |
| Metal and lava | MetalClips uses swept shots and a single armor owner. Partial marks do not immobilize a target. Extraction retains journaled rewards. Pending Extraction receipts fence the reserved inventory slots against MetalClips transfers and refunds until reconciliation. The keep-inventory decision precedes the settlement of borrowed armor. LavaFlow checks exposed terrain and owner contact damage, with staggered restoration and cooling. The legacy LavaSurge helpers have no new registration. |
| Fire | FireBlast, FireBurst, FireShots, FireShield and Combustion use accepted collision and blast outcomes. Flame attribution follows the exposed fire. When plant damage is enabled, FireBlast and BlazeArc capture the original plant before igniting the cell and wait for the temporary flame to clear before regrowth. HeatControl requires an eligible player. FireJet, FireSki and the existing Jet combos preserve separate boost and flight states. Lightning respects redirection and restraint ownership. |
| Water | WaterManipulation, Surge, Torrent, OctopusForm and WaterSpout distinguish selected sources, paid holds and detached shots. A shrinking WaterBubble no longer holds the new bubble open. IceWave follows the existing wave path. WaterArms keeps both hands, steering, whip contacts, close grapples, cling, grab, freeze, spear costs and final hotbar restoration separate. |
| Ice, blood and healing | IceSpike separates pillar and blast timing. IceBlast uses the selected source. IceBullet takes the finite draw on first pull, builds the shell in steps and keeps fired shots independent. PhaseChange, FrostBreath, Mend and HealingWaters recheck their effects. Bloodbending adds targets on punch. An empty punch keeps the group. The optional aimed throw and Avatar capture are PSH features. |
| Neutral and Primal | Agility and its variants retain independent movement timers. SelfScale, Paint, SpiritStruck, Possess, Vanish, EnergyScreech, MomentumExchange, Skyrocket and conversion check current ownership and valid contact. Calling and the Rift paths each own their charge display and summons. Paid groups can overlap after recovery. Counts include reserved bodies, up to 16 per owner and 64 globally. A zero-warmup CallingRift2 attempts its spawn immediately so a veto is free. Tethers check retargeting, effect ownership and color. TrueConnections and Primal links recheck eligibility and consent. Exchange keeps neutral eligibility for saved binds. |
| Light | LightForm and LightBarrier expose their mode and field settings. Wish and Wish2 keep distinct release thresholds, pay on release and separate the delayed reward from the next charge. Lumen, LightShot, Alleviate, Orb, Shelter, Afterglow, EnergyTransfer and the existing Light combos check their relevant payment, target and cleanup boundaries. Awakening starts recovery at admission. |
| Dark | Strike is a moving caster. Intoxicate holds preparation and allows the release recipes. Corruption and Nightmare detach on release. Overtake pays for controlled mobs together and can release them on repeat input. Hunt, Malice, Predator, dark movement, beams and fields retain separate costs and target restrictions. |

## Server settings

Back up existing settings and profiles before upgrading. Keep `config.yml`, `presets.yml` and `language.yml`. The [maintainer guide](maintainer-guide.md#server-configuration) describes optional server overrides.

- At startup, `ConfigVersion.PlantSources` version 1 adds `GRASS_BLOCK` and `#logs` to the exact previous default `Properties.Water.PlantBlocks` list. A custom list is kept. Edit that list and run `/b reload` to change eligible plants. Drying turns a grass block into dirt and a log into stripped wood on the same axis. Already stripped logs cannot supply a second draw. These solid sources do not count as breakable foliage for other moves.
- `ConfigVersion.TwisterDefaults` version 1 repairs the old duplicate stock Tornado finishes once. Twister can finish with Tornado or AirBlast after the AirShield and Tornado steps. Custom recipes are preserved.
- `Properties.Elements` defaults to a first reminder after 30 seconds, then every 300 seconds, up to three per session. Set `RemindersPerSession` to 0 to disable reminders.
- `Abilities.Earth.RaiseEarth.Duration`, `Abilities.Earth.Collapse.Duration` and `Abilities.Earth.EarthDome.Duration` default to 6,000 ms after movement. `Abilities.Earth.Tremorsense` controls sensing and waves. `Abilities.Earth.Shockwave.MoveTerrain` and `Abilities.Earth.EarthPillars.MoveTerrain` default to false on new installations. Existing configured values are retained.
- `Abilities.Water.IceBullet.SelectRange` defaults to 16. `Abilities.Water.WaterArms.Whip` exposes `Speed` and `Punch.Push`. Set `Abilities.Water.Bloodbending.LaunchHeldTargets` to false for add-only punches.
- `Spirits.ConfigVersion.ReferenceDefaults` version 2 refreshed the stock Calling lifetime and vertical radius and the Awakening interval. Version 3 migrates the former stock `Spirits.Abilities.Spirits.Primal.CallingRift2.SmallDamage` of 4 to `-1` once. This selects native Wither hit damage, capped at 20. Set a positive fixed value after migration, including 4, or 0 to disable the damage. `LargeDamage` still defaults to 8. Other configured amounts are kept.
- `Commands.Passive`, `Commands.Who.BendingOn`, `Commands.Who.BendingOff` and `Commands.Bind.DebugLabel` and `DebugHint` in `language.yml` control the new labels. Only exact former stock help strings are refreshed. See [profile storage and follow recovery](maintainer-guide.md#fresh-player-storage).
- `Stamina.Abilities.FrostBreath.BreathTick` defaults to 0.4 per active tick. EarthTunnel waits for the first excavation, EarthGrab sustains its moving pulse or committed drag and Torrent stops charging on its released wave.
- Missing tether fees now default to 60 on activation and 3 per second for SpiritTether, LightTether, DarkTether and PrimalLightTether. PrimalDarkTether uses 80 and 4. Initial preparation is free. Switching targets keeps the active upkeep and collects the next activation only once the new link forms. Pressing again on the current recipient does not use another target switch. Existing explicit values, including zero, take precedence.
- `ConfigVersion.StaminaDefaults` version 1 refreshes these former stock costs under `Stamina.Abilities`. An exactly matching value cannot be distinguished from an intentionally repeated old default. Once migrated, an owner can set it back without it changing on the next boot. Other settings, including unknown addon keys, are retained.

| Ability | Previous → current |
| --- | --- |
| Agility2 | `Activation` 4 → 20, `PerSecond` 2 → 10 |
| CallingRift2 | `Activation` 12 → 48 |
| EarthArmor | `Wall` 64 → 16 |
| EarthSmash | `Throw` 80 → 20 |
| HighJump | `FollowUp` 60 → 15 |
| HuntStance | `Activation` 4 → 16, `PerSecond` 1 → 4 |
| LightBarrier | `Activation` 10 → 40 |
| LightDome | `Activation` 12 → 36, `PerSecond` 8 → 24 |
| LightForm | `Activation` 8 → 32, `PerSecond` 2 → 8, `Float` 4 → 16 |
| Lumen | `Activation` 5 → 20 |
| MaliceStance | `Activation` 20 → 80, `PerSecond` 1 → 4 |
| MetalClips | `Shot` 8 → 2, `Crush` 8 → 2, `ControlTick` 0.32 → 0.08 |
| Overtake | `Activation` 8 → 24 |
| PredatorStance | `Activation` 4 → 12 |
| PrimalLink2 | `Activation` 15 → 45, `PerSecond` 0.3 → 0.9 |
| Sap | `Activation` 4 → 16, `PerSecond` 4 → 16 |
| Scale | `Activation` 20 → 80 |
| SelfScale | `Activation` 8 → 40, `PerSecond` 2 → 10, `Break` 10 → 50, `Synergize` 4 → 20 |
| Wish2 | `Activation` 8 → 24 |

## Boundaries

These are server-side adaptations. The protections use PSH region hooks and gameplay scoreboard teams. No external relationship provider, pack-specific icon, client renderer or mod API is required. Private Tremorsense particles avoid exposing hidden players through terrain. Server owners still control physical terrain, cooldowns and strength. The non-reverting earth option keeps permanent edits. The legacy moved-earth API uses in-memory rollback for paired moves. Pending plant and dry-source regrowth can wait for chunks to reload while the plugin runs. These pending draws have no on-disk recovery after shutdown. Mob armor is tracked only while loaded. PSH keeps configured plant regrowth, portable water recovery, optional WaterArms spear ice and the existing permission model.

See [isolated Spigot verification](spigot-validation.md) for what the harness observes. Treat player rendering, click ergonomics, cross-plugin integration and large live populations as separate playtests.

## Verification

### Wave 179 build and startup

On December 12, 2026, Maven 3.9.9 and Temurin JDK 25.0.5.1+2 built the plugin offline using a populated Maven repository. The command used local paths for Maven settings, the repository and the build log.

```powershell
mvn.cmd -s "$settings" -o -B -ntp "-Dmaven.repo.local=$repo" -Dmaven.test.skip=true -l "$log" clean package
```

The installed `ProjectSevenHavens-1.0.jar` had SHA-256 `a361078b57251d276d57746d446c144686165c5971c8f261d07ce0bd574450d1`. Spigot `4665-Spigot-bed90fc-227878d` for Minecraft Java 26.3 enabled ProjectSevenHavens and reached `Done` with no startup warnings or errors.

Verification stopped at startup. The isolated suites were skipped and no gameplay results were recorded for Wave 179. The timing and regression results below apply to earlier builds.

### Immediate turn follow-up

When a 90° turn and a punch arrived together, the earlier build received the punch while the player's head still faced north. Its two streams kept travelling north. The comparison repeated seven immediate punches and three punches sent 65 ms after turning east. Each trial first selected a full source and launched two paid shots. An accepted turn required **both** heads to move east after the punch.

| Trial | Previous build | Follow-up |
| --- | ---: | ---: |
| Turn and punch together | 0 / 7 | 7 / 7 |
| Punch 65 ms after turning | 3 / 3 | 3 / 3 |

The same diagnostic archive ran before and after the fix. On all seven immediate follow-up trials, the Bukkit head still read −180° at the punch. Both stream directions changed toward the east. The comparison used one more disposable server, which stopped cleanly.

The follow-up used Temurin 25.0.5.1+2, Java 21 bytecode, Maven 3.9.9, Node.js 24.24.0 and the Spigot API snapshot `26.3-R0.1-20261123.204233-11` on Windows x64. Runtime checks used Minecraft 26.3, Spigot `4665-Spigot-bed90fc-227878d`, protocol 777 and the same BuildTools JAR as the previous run.

| File | SHA-256 |
| --- | --- |
| Shaded `ProjectSevenHavens-1.0.jar` | `bb8c26d00a3ae39b69e4d864b831bdeb1176412770ee0421d4c9c1883cf8dc59` |
| Build inputs, 461 files | `ba8a17a58d5b2ea5decf3d70f849cd8a021a230a5fd5866371cf28abe71a8a93` |
| Regression inputs, 34 files | `8bf041acaab09e2146a39a9d92d406d55215f7878548177fcb692b2c7a1a9bc5` |
| Separate timing diagnostic, 34 files | `f0d43a53e45b9c3ea9660d8e5001f3f4ac501601d579dab3d3b93491b6be46cc` |

```powershell
mvn.cmd -s "$settings" -B -ntp -o "-Dmaven.repo.local=$repo" -l "$log" clean package
node tests/spigot.cjs packet water combat earth projectile mobility spirit fields profile owner stamina recovery storage config
```

The timing diagnostic used `node tests/spigot.cjs packet` with its separate test-only archive in a fresh directory. The regular packet suite contains single immediate-turn checks for AirBlast and WaterManipulation.

All 14 main suites passed on this JAR in one run, including the two-stage owner and recovery suites. All 16 main test boots stopped cleanly. The configuration suite deliberately rejected malformed YAML before applying valid settings. The owner checks preserved a custom plant list across restart and reload.

- On the immediate punch, AirBlast launched east while the Bukkit eye still faced south. Both WaterManipulation streams turned east while the eye still faced north. The second launch used the initial water source, recalled while aiming away during recovery.
- All 118 water stages passed. The new stages used synthetic move and teleport events to check horizontal aim, matching rays, live pitch and eye position, veto handling, teleport reset and expiry. The turn-and-punch checks used network clients.
- RapidPunch again changed the second client's health from 20 to 18, 16, 14 and 12 on one 80-stamina attack. The combat suite observed 13 matching sounds and 13 matching impact bursts across its cases. The Tremorsense observer received four cues and the bystander received none.
- The tests use disposable profiles and worlds. They establish the recorded server behavior. A human assessment of input feel and client rendering, external protection plugins and crowded-server behavior remain outside this run.

### Shared controls and cross-ability review

The December 12, 2026 follow-up uses the local changes after `e51ef39d262953921c9bb404385cab67bd85fe71`, including the grass and plant fixes below. A clean offline Maven build used Temurin 25.0.5.1+2, Maven 3.9.9 and Spigot API snapshot `26.3-R0.1-20261123.204233-11` with Java 21 bytecode. The Windows x64 checks ran on Minecraft 26.3, Spigot `4665-Spigot-bed90fc-227878d`, protocol 777 and Node.js 24.24.0 in disposable loopback worlds.

| File | SHA-256 |
| --- | --- |
| Shaded `ProjectSevenHavens-1.0.jar` | `42e5de5f98a61be44d210e4bc1499b05b6082f67a81a85ddd6b6784e8e9e2cd6` |
| BuildTools `spigot-26.3.jar` | `dfe27886121b411bcb222d4fb5d2adf2b9adc85629db3d3db4474f79a64ee13d` |
| Maven input ZIP, 461 files | `e53de8d42e4c1948f9c0c92101808e91649c0a194d171e2cdbdc34fc8a354a05` |
| Final test ZIP, 34 files | `30a06a96d6004f3c5159110ce316313ceec0428eddb938d447aa16f98f9c369b` |

```powershell
mvn.cmd -s "$settings" -B -ntp -o "-Dmaven.repo.local=$repo" -l "$log" clean package
node tests/spigot.cjs combat water earth packet projectile mobility spirit fields profile owner stamina recovery storage config
node tests/spigot.cjs water packet earth
node tests/spigot.cjs water packet
node tests/spigot.cjs water
```

All 14 suites passed on the same shaded JAR across four runs. All 22 disposable server starts stopped. No production input changed between the runs.

| Run | Passed | Follow-up |
| --- | --- | --- |
| 19 | Combat, projectile, mobility, spirit, fields, profile, owner, stamina, recovery, storage and config | Water needed contact coordinates for a synthetic collision. Earth had a light in the expanded projectile path. The packet client's source ray clipped the stone lip. |
| 20 | Earth | The new plant crossing check needed a horizontal shot above the soil. The packet client observed both streams but did not observe a turn when it sent rotation and punch together. |
| 21 | Packet | The client allowed 65 ms for the turn before punching and logged the two directions. Water passed the plant and collision checks, then failed on an interception attempted through the floor. |
| 22 | Water | The final check exposed both flights above the floor and tested them with and without a stone obstruction. |

Only the affected fixtures changed. Each suite's passing inputs match the corresponding final files. Test results are separate from the manual server startup.

- With **WaterManipulation** the first client selected one full source and launched a stream. The next sneak recalled that source while facing away during its 500 ms cooldown. After the second launch the server observed two distinct heads moving north. A punch to the east redirected both. Exactly two starts and two cooldowns were recorded. Separate checks covered steering during recovery without payment, finite sources, collision and ownership transfer.
- One **RapidPunch** PvP attack debited 80 stamina, sent four counters and changed health from 20 to 18, 16, 14 and 12. Stationary and moving test targets each fell from 40 to 32. Leaving range stopped the next sequence at 38. The combat suite counted 13 contact bursts and 13 matching sounds with their pitch checks.
- The two-client run raised a grass-covered **RaiseEarth** pillar eight blocks and formed **Torrent** and **OctopusForm** from grass. The private Tremorsense check recorded four cues at the observer and none at the bystander. A water stream crossed short grass, left no item and restored the plant. Steering an owned IceSpike was free. Stone blocked a hostile takeover without cost. With clear sight the second shot transferred for one activation.

These checks cover the sampled mechanics, commands and packets. The 178-entry inventory records source comparisons. Only a subset of moves received gameplay checks. Human perceptions of the arm swing, sound, particles and input latency, third-party protection plugins and behavior under server load remain manual checks.

### Grass cover, plant draws and RapidPunch

On December 12, 2026 the shaded JAR from `e51ef39d262953921c9bb404385cab67bd85fe71` raised an exposed column and failed when the first outline was short grass. It accepted 16 leaves for Torrent and 16 short grass plants for OctopusForm. WaterManipulation could select a blade of grass but missed the grass block itself. RapidPunch already landed four blows on stationary and moving targets within range.

The follow-up build used the same Windows x64, Temurin 25.0.5.1+2, Maven 3.9.9, Node 24, Spigot API snapshot `26.3-R0.1-20261123.204233-11` and Minecraft 26.3 Spigot `4665-Spigot-bed90fc-227878d` environment as the initial port below. The SHA-256 of `ProjectSevenHavens-1.0.jar` was `eb8586e75913bc5ef80808e2ed9b3a58e9066720a37ad399597b9c9eedb22ed7`.

```powershell
mvn.cmd -s "$settings" -B -ntp -o "-Dmaven.repo.local=$repo" -l "$log" clean package
node tests/spigot.cjs combat water earth owner
node tests/spigot.cjs packet
node tests/spigot.cjs owner
```

All five targeted suites passed on that JAR. The first owner fixture expected an upgrade during `/b reload` and failed. The revised fixture wrote the previous stock list before shutdown and verified migration on the next boot. It checked custom material choices separately on reload. All disposable servers stopped, including the first owner run.

| Check | Observation |
| --- | --- |
| RaiseEarth | The client raised a grass-covered pillar eight blocks. Direct interaction tests checked bare ground, short grass, the upper half of tall grass with dynamic sourcing disabled, no harvest drops and full restoration. Glass and protected grass blocked the cast. |
| Water | Torrent rejected 1 and 15 eligible cells and formed and launched with 16 leaves or 16 grass blocks. OctopusForm formed with 16 short grass plants or one short grass plant plus 15 grass blocks. WaterManipulation drew from single plants, turf and an oriented log. The caster alone received access and shortage notices. |
| RapidPunch | Stationary and moving targets went from 40 to 32 health. Leaving reach after the first strike stopped at 38. In PvP the second client received 20, 18, 16, 14 and 12 health. One attack spent 80 stamina and sent four consecutive hit counters. |

These checks used two headless protocol clients and isolated Bukkit fixtures. They cover the server behavior and delivered messages. They do not measure graphics or latency on a player's device. The other nine suites were outside that targeted run.

### Initial November behavior port

The December 12, 2026 run used Temurin 25.0.5.1+2, Maven 3.9.9 and Node.js 24.24.0 on Windows x64. The build used the Spigot API snapshot `26.3-R0.1-20261123.204233-11`, Java 21 bytecode and a populated, isolated Maven repository. Runtime checks used Minecraft 26.3 on Spigot `4665-Spigot-bed90fc-227878d`, protocol 777.

| Input or output | SHA-256 |
| --- | --- |
| Shaded `ProjectSevenHavens-1.0.jar` | `1aec0a16a096bf0e9b4f7b03f830ee62e111a75909bd3d32ecea84707748f331` |
| BuildTools `spigot-26.3.jar` | `dfe27886121b411bcb222d4fb5d2adf2b9adc85629db3d3db4474f79a64ee13d` |
| Maven inputs, 461 files in the tested ZIP | `797ceeef007707479baa7252de859d7ab510b1752a11a12074c6c6bfbf3e9eb1` |
| Test inputs, 34 files in the tested ZIP | `dcb262cd7434ebf47d9b65b9aee8d425303aab2b1db5c58f7152e72cd9fd4ce7` |

The input hashes identify the private transfers. ZIP timestamps can change on repackaging. For the harness environment see [isolated checks](spigot-validation.md).

```powershell
mvn.cmd -s "$settings" -B -ntp -o "-Dmaven.repo.local=$repo" -l "$log" clean package
node tests/spigot.cjs combat earth profile packet spirit owner recovery stamina mobility projectile water fields config storage
```

All 14 suites passed. Owner settings and saved terrain and equipment recovery each ran through a restart. All 16 Spigot processes stopped cleanly. The temporary ports were free after shutdown. There were no unexpected errors. The config suite deliberately supplied invalid YAML, observed one error, then restored the file and reloaded. Of 81 warnings, 64 were offline-mode notices on the loopback servers, 16 concerned headless movement and one was the expected rejection of an invalid terrain record.

The profile fixture exercised the help browser, WaterArms access with and without icebending, and wrapped chat commands during the active bar. It continued through reload and reconnect. All 26 combat checks passed, including a veto in either event order and one deferred strike for an unclaimed swing. The earth fixture exercised a saved fluid cell, the final break guard, borrowed equipment and a deliberately damaged marker. The mismatched cell remained untouched.

Two loopback clients used protocol 777 to issue commands, change slots, sneak, punch and attack. They exercised AirBlast, AirShield into AirStream, both Twister finishes, Agility2 Dash and Soar, Float2 and SpiritStruck. The separate Spirit fixture measured both SpiritTether charges at age 30. Retargeting consumed 64.65 stamina by the charge callback and 64.95 by release at age 33. At the default 3 per second, the age-30 callback includes the tick at age zero and the one at age 30. The retarget cost includes one 60-point activation.

The shaded JAR contained the plugin descriptor, main class, licenses and upstream notices. It contained no test classes or duplicate entries. The offline Maven build still reported metadata warnings for the optional RedProtect and Saber-Factions APIs, missing transitive POMs for `bcprov-jdk15on` 1.63 and `spigot-api` 1.16.2, and overlapping resources during shading. Java also reported use of deprecated APIs. These checks used the pinned 26.3 API.

Coverage is limited to the cases in [the suite matrix](spigot-validation.md). The packet clients do not render graphics. A human play session, external protection and addon integrations, production-scale load, MySQL, hard power loss, clean dependency resolution with an empty Maven repository and other Minecraft versions remain unverified.
