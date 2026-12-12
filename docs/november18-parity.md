# November 18 behavior port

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
| `Tremorsense`, `AirAgility` and `LuminousCorruption` | Adapt applicable sensing, sprint and contact behavior to the existing PSH names. Do not register TerraSense, extra flow moves or a replacement for saved LuminousCorruption binds. |
| Hidden parts of shipped moves | EarthDomeHidden, both Beam charge helpers, PossessRecoil, Bottlebending, PlantRegrowth and the Whip, Freeze and Spear children remain internal. The disabled November WaterArms2 entry creates no additional move. |
| PSH-specific and inactive entries | Keep ChiAgility, ChiSaturation and Smokescreen under their existing settings. Keep the existing status of PlantTether, the three LavaSurge entries, DarkAlliance and the Dark, Light and Spirit blast helpers. |

## Player controls

- `/elements` and `/b choose` open the server inventory picker. `/elements <element>` opens confirmation. Direct `/b choose <element>` retains the typed command. Both routes use the current profile, eligibility, change events and existing choose permissions. An open confirmation is invalidated by a profile change.
- `/b help` links to the browser. `/b help <move>` includes supported alternate inputs, required binds and numbered mode cards. The shortcuts `h`, `b`, `c`, `d`, `t`, `p`, `pa`, `s`, `cr`, `w` and `rm` are completed only for visible commands. `/b display binds` shows the ordinary loadout underneath a temporary bar. When a chat plugin wraps a command sender, the connected player still owns the bar, mode and active links. Help hides quick binds during a temporary bar.
- Toggle choices survive reconnect and reload. Disabling a parent suppresses the child without erasing its own setting. Clearing a set preflights every slot. A veto or an intervening change aborts replacement. A stale connection cannot take ownership of the replacement profile's hotbar.
- `/b status` reports the selection, resource and running timers. `/b status feedback` opts into throttled session feedback. A live permission, restriction, cooldown or canceled start can give a specific reason. A miss does not imply a failed permission check.
- Flight, WaterArms, SelfScale and LightForm show their actual controls on the sidebar while active. Source, child and primary timers have separate identities. While a Spirit mode bar is active its underlying binds cannot start right-click combos or take mining input. The sidebar yields to a foreign scoreboard and uses the gameplay scoreboard for team membership.

## Shared mechanics

| Reference area | PSH implementation |
| --- | --- |
| Input, recipes and loadouts | `BendingListener`, `ComboManager`, `MultiAbilityManager` and the family input helpers distinguish ordinary punches, confirmed contacts, sneak edges, use and a mode selection. A direct melee attack reserves its swing even if another plugin cancels it. For QuickStrike, SwiftKick and RapidPunch, native empty swings hold their first target until the next tick. A matching attack takes priority in either callback order. A slot change or veto discards the held aim. A held AirShield admits the configured AirStream steps without also firing the selected move. Accepted Spirit combos consume their finishing gesture. |
| Source selection and drying | `BlockSource` remembers eligible sources per family and gesture, checks range, world, chunk and access again, and prevents a selection punch from also mining its source. `WaterSourceVolume` and `PlantRegrowth` handle finite draws, temporary sources, containers, exposed cells and staged drying. Sustained payment waits for the draw. Player edits take precedence over regeneration, including a replacement with an identical dry sponge. Earth gestures do not overwrite a water selection with wet mud. Disabling dynamic earth sourcing requires a current aimed source. |
| Damage, restraints and consent | `DamageHandler` observes the native hit, respects changed eligibility and distinguishes a veto from accepted damage. Rapid contacts temporarily lower the native damage threshold for that hit. They preserve explicit invulnerability and restore an unchanged prior threshold on rejection. `FootRestraint` and `MovementHandler` release their own effects at lifecycle boundaries. A denied hit cannot interrupt EarthGrab or Suffocate. |
| Terrain and equipment | `TempBlock`, `EarthAbility`, `TempArmor` and their listeners protect exact owned states, including piston destinations, multi-block placements, buckets, drops, explosions, entity changes, temporary gear, unloads and occupied restoration. A new player placement takes priority even when its material is identical. Bucket pickup, dispensing and piston heads cannot harvest or displace borrowed fluid. |
| Projectile contacts | `CollisionManager` and `CollisionInitializer` register the existing projectile families, handle launched children individually, honor explicit addon pair overrides, and mirror changes to the hit result. A prepared shot has no projectile hitbox. |
| Costs and settings | The pool and per-move charges remain in `config.yml`. A successful exact payment completes before exhaustion, with one recovery deadline. Multi-target upkeep uses a single debit. See the migration table below. |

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
| Earth | EarthBlast pays when it takes the source and launches once. EarthSmash can board the held boulder by use and checks its route along terrain. EarthGrab, EarthArmor and EarthTunnel recheck ownership. RaiseEarth, Collapse and both EarthDome routes keep a shared payment and restoration deadline per group of columns. A projected dome pays when the trail launches. EarthPillars and Shockwave have separate optional physical terrain settings. Tremorsense shows private terrain cues for visible contacts, including movement, landings and accepted edits. |
| Metal and lava | MetalClips uses swept shots and a single armor owner. Partial marks do not immobilize a target. Extraction retains journaled rewards. Pending Extraction receipts fence the reserved inventory slots against MetalClips transfers and refunds until reconciliation. The keep-inventory decision precedes the settlement of borrowed armor. LavaFlow checks exposed terrain and owner contact damage, with staggered restoration and cooling. The legacy LavaSurge helpers have no new registration. |
| Fire | FireBlast, FireBurst, FireShots, FireShield and Combustion use accepted collision and blast outcomes. Flame attribution follows the exposed fire. When plant damage is enabled, FireBlast and BlazeArc capture the original plant before igniting the cell and wait for the temporary flame to clear before regrowth. HeatControl requires an eligible player. FireJet, FireSki and the existing Jet combos preserve separate boost and flight states. Lightning respects redirection and restraint ownership. |
| Water | WaterManipulation, Surge, Torrent, OctopusForm and WaterSpout distinguish selected sources, paid holds and detached shots. A shrinking WaterBubble no longer holds the new bubble open. IceWave follows the existing wave path. WaterArms keeps both hands, steering, whip contacts, close grapples, cling, grab, freeze, spear costs and final hotbar restoration separate. |
| Ice, blood and healing | IceSpike separates pillar and blast timing. IceBlast uses the selected source. IceBullet takes the finite draw on first pull, builds the shell in steps and keeps fired shots independent. PhaseChange, FrostBreath, Mend and HealingWaters recheck their effects. Bloodbending adds targets on punch. An empty punch keeps the group. The optional aimed throw and Avatar capture are PSH features. |
| Neutral and Primal | Agility and its variants retain independent movement timers. SelfScale, Paint, SpiritStruck, Possess, Vanish, EnergyScreech, MomentumExchange, Skyrocket and conversion check current ownership and valid contact. Calling and the Rift paths each own their charge display and summons. Paid groups can overlap after recovery. Counts include reserved bodies, up to 16 per owner and 64 globally. A zero-warmup CallingRift2 attempts its spawn immediately so a veto is free. Tethers check retargeting, effect ownership and color. TrueConnections and Primal links recheck eligibility and consent. Exchange keeps neutral eligibility for saved binds. |
| Light | LightForm and LightBarrier expose their mode and field settings. Wish and Wish2 keep distinct release thresholds, pay on release and separate the delayed reward from the next charge. Lumen, LightShot, Alleviate, Orb, Shelter, Afterglow, EnergyTransfer and the existing Light combos check their relevant payment, target and cleanup boundaries. Awakening starts recovery at admission. |
| Dark | Strike is a moving caster. Intoxicate holds preparation and allows the release recipes. Corruption and Nightmare detach on release. Overtake pays for controlled mobs together and can release them on repeat input. Hunt, Malice, Predator, dark movement, beams and fields retain separate costs and target restrictions. |

## Server settings

Back up existing settings and profiles before upgrading. Keep `config.yml`, `presets.yml` and `language.yml`. The [maintainer guide](maintainer-guide.md#server-configuration) describes optional server overrides.

- `ConfigVersion.TwisterDefaults` version 1 repairs the old duplicate stock Tornado finishes once. Twister can finish with Tornado or AirBlast after the AirShield and Tornado steps. Custom recipes are preserved.
- `Properties.Elements` defaults to a first reminder after 30 seconds, then every 300 seconds, up to three per session. Set `RemindersPerSession` to 0 to disable reminders.
- `Abilities.Earth.RaiseEarth.Duration`, `Abilities.Earth.Collapse.Duration` and `Abilities.Earth.EarthDome.Duration` default to 6,000 ms after movement. `Abilities.Earth.Tremorsense` controls sensing and waves. `Abilities.Earth.Shockwave.MoveTerrain` and `Abilities.Earth.EarthPillars.MoveTerrain` default to false on new installations. Existing configured values are retained.
- `Abilities.Water.IceBullet.SelectRange` defaults to 16. `Abilities.Water.WaterArms.Whip` exposes `Speed` and `Punch.Push`. Set `Abilities.Water.Bloodbending.LaunchHeldTargets` to false for add-only punches.
- `Spirits.ConfigVersion.ReferenceDefaults` version 2 refreshes previous stock Calling lifetime and vertical radius and the Awakening interval. Configured values that differ from the old stock values are retained.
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
