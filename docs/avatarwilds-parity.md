# Avatar Wilds behavior parity

The [November 18 Paper plugin](november18-parity.md) is the reference for the latest port of existing abilities. ProjectSevenHavens runs as a standalone Spigot plugin. Earlier waves compared behavior with the maintained Avatar Wilds NeoForge working source for Minecraft 26.3.

For the current EarthBlast controls, repeat sourcing and the newer abilities, see [Elemental interactions and controls](elemental-interactions.md). The wave records below describe the behavior at the time of each comparison.

## Locked scope

- Existing PSH abilities, including their already-shipped combos, passives and hidden child behaviors. No new standalone binds, combinations, progression unlocks or NPC systems.
- Adapt missing internal mechanics when required by an existing ability. Preserve PSH protection, permissions, administrator overrides, storage and server API boundaries. Keep the requested WaterSpout wave-first activation and global WallRun unless the owner says otherwise.
- Record source identity, actual behavior, unit conversion, dependencies, and user-facing help. Similar names are only mapping candidates; registration and gameplay parity are not inferred.
- Existing-only does not imply enabling unavailable moves. New-reference-only IDs are excluded. Do not copy a NeoForge JAR into Spigot.

Historical reference for Waves 1–173 was the Avatar Wilds worktree at base revision `464ddf68d33467d8c5fb8abb5ef09550a12f065d`, catalog SHA-256 `a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c`. The catalog has 343 definitions including non-player and inactive entries. The November comparison uses the active plugin dispatch paths and installed settings.

The original PSH inventory started at `61d752b4c8a7a86ed09b126e69ae327af3410dc9`. [Wave 173](#wave-173--spigot-behavior-and-lifecycle-audit) reviewed the working source based on `8371966af837a28c4751d930d33fa60e3865d48c`. See the [178 source dispositions](#source-dispositions) and the [verification record](#verification-record) for the scope of in-server checks.

## Wave 1: prepared fire casts

- **Combustion:** retains the prepared hotbar slot. Moving to a second slot also bound to Combustion counts as unequipping. Undamaged casts below the minimum cancel without spending; an unstable charge waits for expiry or misfires after unequipping in the final quarter. The charge checks current permissions and loaded/protected positions. Preserve the existing steering, configurable cost, PSH cooldown, and other native overlays. Avatar Wilds’ separate `source-cooldown` belongs to **Explode**, a separate combo, not the regular Combustion bind.
- **FireSki:** convert the PSH millisecond duration to a game-tick budget and keep the already-started glide alive after a hotbar change, subject to a valid player/world, permissions, terrain, and cancellation. The existing FireJet gesture, one-time stamina spend and collision checks remain. No new Fire mobility IDs are added.
- **Shared support:** `CastTiming` is an internal, stateless translation of game-tick durations and prepared-charge decisions. It registers no ability.
- This is a source increment; no build, player test, release, or live-server change.

## Wave 2: WaterSpout ownership

- Both existing paths keep the original WaterSpout bind as the owner of the cast. Looking at another hotbar slot no longer cancels preparation by itself; replacing the owning bind, leaving the world, or losing permission closes it. Uncommitted wave source selections time out after the reference’s 200-tick window.
- Wave charge and the optional PSH column lifetime use game ticks; ride slowdown, two-height collision checks, and terrain and stamina APIs remain. Preserve PSH’s wave-first click priority. Gesture reservation against unrelated binds and the full NeoForge terrain lease model remain separate review items.
- No new motion, combo, build, release, or server change.

## Wave 3: event-time fall and hunger passives

- **DensityShift:** retains fall protection on eligible support without turning blocks into sand on small falls. Only loaded, in-height, permitted supported earth can be adjusted. The passive releases its own temporary sand when borrowed or when its owner disconnects, without reverting unrelated abilities’ temporary terrain. Existing per-owner cap and configured revert duration remain.
- **GracefulDescent and AirSaturation:** the current PSH event handlers already use toggle, permission, and stamina eligibility at effect time. AirSaturation’s shipped 0.30 multiplier matches the reference; the shared hunger event now ignores invalid non-finite amounts. Preserve PSH’s independent ChiSaturation path.
- **Acrobatics:** the shipped 55% reduction matches the reference’s 45% remaining damage. Existing administrator override retained. **HydroSink:** current PSH event path already allows airborne falls and qualifying water/ice/snow. Detailed ownership edge cases still need review.
- No new passives, build, release, or server change.

## Wave 4: IceWave ride ownership

- **IceWave:** a player can have one attachment. It freezes a single existing released WaterSpout ride and never migrates to a subsequent ride; only that ride's ice can keep the attachment alive afterward. The existing WaterSpout release plus PhaseChange click recipe still allows the Spigot release transition to settle. The base combo cooldown starts once at attachment rather than restarting after the last enclosure expires.
- The reference's separate source recovery lane, gesture reservation and temporary terrain lease still need review. No IceWave2, build, release, or server change.

## Wave 5: WaterSpout preparation reserves bending punches

- A live WaterSpout wave owns foreign left-click bending while gathering and shrinking. The existing PhaseChange input can complete the shipped IceWave combo during a valid release without separately casting PhaseChange; the same-slot WaterSpout and post-shrink ride controls stay unchanged. Vanilla actions are not canceled. A source merely selected by PSH's wave-first click does not reserve unrelated input before gathering starts.
- Direct addon input and alternate gestures were not changed; finite source and terrain lease parity remain open. No build, test, release, or server change.

## Wave 6: EarthGrab pulse and collection

- EarthGrab punch now uses the caster's horizontal heading even when looking directly up or down. Its pulse checks the permission at the surface it actually reaches. Held Sneak draws loose items only when their next step remains in loaded, permitted space; eligible embedded arrows are replaced only after their matching pickup spawns, leaving the original intact if a listener vetoes the spawn. 
- Harvest only fully grown wheat, carrots, potatoes and beetroots, plus pumpkins and melons. Harvest honors no-drop, cancellation, changed blocks, and temporary terrain; sugar cane is no longer harvested. Empty ground no longer keeps a drag running solely because the caster is present. Existing trap override, speeds and stock tuning remain, with reference reach capped at 80 and speed above 3 skipped.
- Source: `BoundAbility.java:122` and `EarthGrab.java:54–75, 127–151, 179–256` in the maintained AvatarWilds worktree (EarthGrab.java SHA-256 `cf103bce4911fcf1c35b1f44a8519a3c9efab64ef4d888f06f368747f6001b7d`). PSH retains its embedded-arrow-only rule; in-flight arrow and temporary-inventory handling, held-input reservation and source ownership are separate work. No builds or live testing.

## Wave 7: EarthDome shared support and target eligibility

- **EarthDome / EarthDomeOthers:** the rings and projected ripple share the first exposed solid surface. If that support is not bendable or protected, the ripple ends or that branch of the dome is skipped rather than borrowing earth below the obstacle. Source and clearance are checked before using their terrain; the projected path checks chunk and height before reading blocks.
- The active ripple and pending ring cast recheck the player's current combo permissions. The ripple ignores creative, spectator, invulnerable, friendly, and region-protected targets using PSH's own combat/protection hooks. Existing two combo recipes, two ring shapes, configured size/speed, one shared recovery, and PSH's native RaiseEarth columns remain. The NeoForge lease lifetime and NPC/multipart targeting are not ported in this increment.
- Source: maintained AvatarWilds `BendingCombos.java:45–46`, `EarthDome.java:51–59, 78–84, 96–155` (SHA-256 `87f1ae0e9a389e2f64c6e92c30d367d8f60ada9b2362be7237f9fcbcae2eca0a`), `EarthGround.java:20–32` (SHA-256 `e389d029e1141db0afea56994f149c211bbefbe43e9c32f5b9f6f5978c78374f`), `EarthColumns.java:206–221`, and `BendingTargets.java:25–45`. No build, player test, release, or server change.

## Wave 8: WaterSpout terrain boundaries

- **WaterSpoutWave / IceWave:** gathering checks each point for loaded, in-height terrain before reading material or protection. Ring, scheduled trail and ice enclosure skip unavailable blocks, and delayed trail verifies availability again before touching the world. The initial cover and reserved source also recheck bounds. This follows the maintained WaterSpout source's loaded/allowed checks, while keeping PSH's existing 12-unit finite-source draw, stamina, wave-first input and TempBlock cleanup.
- The full cross-ability NeoForge terrain lease/reuse system remains separate. No build, player test, release, or server change.

## Wave 9: WaterBubble ownership and usable air

- **WaterBubble:** a running pocket is owned by the slot that started or refreshed it, not by whatever slot is currently selected. A replaced bind, death, world change, or loss of eligibility releases the pocket. The normal key release and click timeout still shrink it. The optional above-water start checks loaded eye clearance, including waterlogged blocks, and displacement excludes tile states.
- Compared maintained `WaterBubble.java:59–91,143–148,167–207` (SHA-256 `1db8a7c24ac437201bea5b2414871ea26c13dc8100a1db7bf3d34635ae2cc481`) and `BendingBinds.java:447`. PSH still retains its own one-pocket reactivation and temporary-block lifetime; detached overlapping leases and NeoForge recovery lanes were not ported. No build, player test, release, or server change.

## Wave 10: AirSpout support and bind lifetime

- **AirSpout:** a valid active column keeps its original bind; switching slots does not stop it, while replacing that bind or leaving its world does. The optional existing maximum duration uses game ticks. Waterlogged blocks, mud, muddy mangrove roots, wet sponge and water cauldrons count as wet support and cannot be occupied at eye height. Legacy flight mode and controlled-hover inputs are preserved.
- Compared maintained `AirSpout.java:35–116` (SHA-256 `4a8730cbfb7d49f4fe8033475216b134ef2de0a99f4233316b5914254a06d3e1`). Shared NeoForge spout claims, NPC flight and exact mesh particles remain separate. No build, player test, release, or server change.

## Wave 11: AirSuction selection and pull eligibility

- **AirSuction:** a prepared origin belongs to its selected slot and cannot be carried to a second bind. A launched pull rechecks caster eligibility. Affected nonliving entities are limited to loose items and falling blocks; they must remain near the caster and have a loaded, permitted and unobstructed pull path. Existing self-pull, contact radius, strengths, wall impact and mechanisms stay in place.
- Compared maintained `AirGusts.java:50–93,124–201,221–290` (SHA-256 `521781dcecae802ef0c593f6a7315bfe158c2d4270d3d0e52d519ccfd86e1e77`) and `BoundAbility.java:79`. Shared NeoForge projectile registry remains separate; no build, player test, release, or server change.

## Wave 12: AirBlast origin and aim boundaries

- **AirBlast:** a selected origin now expires on a slot change or replacement and is ignored if its chunk is no longer loaded. The aim scan clips at protected or unloaded terrain before tracing cover. The direct projectile and AirBurst child check origin availability before reading fluid state. Preserve the existing tap/aim flow, selection expiry, cooldown and mechanism settings.
- Compared maintained `AirGusts.java:50–93,124–151,177–192` (SHA-256 `521781dcecae802ef0c593f6a7315bfe158c2d4270d3d0e52d519ccfd86e1e77`) and `BoundAbility.java:78`. Shared projectile and terrain leases remain separate. No build, player test, release, or server change.

## Wave 13: Chi sequence ownership and retired IDs

- **RapidPunch:** keeps one active sequence per caster, including when a server owner configures no cooldown. The existing target remains locked across hits; invalid damage/range or ineligible casters cannot begin a sequence. PSH keeps its configured hit gap, damage gate and ChiPassive behavior rather than overwriting them with NeoForge defaults.
- **ChiAgility, ChiSaturation and Smokescreen** are explicitly retired in maintained AvatarWilds, with no mapped replacement IDs. They remain existing PSH abilities and are not removed or conflated with SmokeBomb. Reviewed `BendingStore.java:39–40` (SHA-256 `7cb7182843b34883a7650fc2688a4ecb71be618175d79740042e5c8967987eb2`) and `ChiMelee.java:533–572,621–632` (SHA-256 `37c132906cd27b4ea84bf7ed085ae44aa5f6858b54466ec83a9f0ae82bd41072`). No builds/tests/live changes.

## Wave 14: WarriorStance combat damage

- **WarriorStance:** the stock 1.5× outgoing and 1.2× incoming multipliers now apply only to real, non-canceled entity-attributed combat, including attributed projectiles. Falls, drowning, other unattributed damage, and self-sourced damage don't get a Warrior multiplier. Eligibility is checked when damage lands, not only on the next ability tick. Admin-specified duration uses game ticks; zero still means a toggle. Stock Java defaults now agree with the bundled rules while explicit potion and multiplier overrides stay unchanged.
- Source: maintained AvatarWilds `ChiStances.java:43, 59–62, 98–101, 209–221, 275–285, 313–348` (SHA-256 `5fc077da6c792c1a024112e630ee0502da81b44c3a8b222ac676200a59f8555c`) and `warriorstance` catalog (8 activation, 2/sec, 1.5× outgoing, 1.2× incoming). No NPC stance behavior, native damage-stack synthesis with Berserker/ChiMelee, bind-removal semantics, build, player test, release, or server change.

## Wave 15: FireShield lifetime and contact

- **FireShield:** switching selected hotbar slots no longer collapses an already cast disc or a shield whose Sneak is still held. The original bind and permission are still required to cast; losing eligibility, releasing Sneak, or changing worlds closes the applicable mode. Configured millisecond durations are rounded up to game ticks; the optional nonpositive PSH sphere duration remains unlimited.
- The shield uses one live center for rendering and collision. A native registered fire attack must reach the shield's own geometric radius rather than the sum of both abilities' radii, and the caster, shield and attack contact must be loaded and permitted. Other elements and ordinary projectiles were not added to the shield. Existing attack registry, nearby ignition/drying, cooldown model and admin overrides remain unchanged.
- Source: maintained AvatarWilds `BoundAbility.java:280`, `BendingBinds.java:262`, `FireShield.java:47–76, 97–131, 162–166` (SHA-256 `b2bb239b823740dc61c980f4f77e066a26bb82d1537ae87a080091794fc7b9dc`), `BendingBarriers.java:261–284` (SHA-256 `6e911155bdddcc62fb0edecda35ebda1696e476ad38a0afa4c768af8391ac2d6`), and the catalog's `fireshield` rule. A separate NeoForge barrier registry, NPC logic, and every individual fire family’s projectile cross-check were not ported. No build, player test, release, or server change.

## Wave 16: FireJet independent flight and boost clocks

- **FireJet:** the ordinary jet and its existing JetBlast/JetBlaze boost use separate server-tick deadlines, so a dropped tick no longer consumes the cast's time without moving the player. Ongoing bending eligibility is checked without requiring the same selected slot. If just the boost stops being eligible, the ordinary jet keeps only its remaining original duration; a boost-only carrier closes. Combo effects themselves can no longer treat an expired or unauthorized carrier as active even if they tick first.
- Keep PSH's existing punch-to-cancel, thrust taper, AvatarState and optional gliding behavior, native cooldown/stamina, and existing full-body travel check; FireSki and combo move registrations are unchanged. The maintained reference's separate RagingFire support and NPC propulsion were not introduced.
- Source: maintained AvatarWilds `FirePropulsion.java:70–81, 92–127, 214–229, 279–307` (SHA-256 `6f64d14d95921e182eccdd927970c854ecb5c7c4025272904d5ba7d8cf22bc4a`), plus the `firejet` catalog rule (`cancelOnSlotChange: false`) and `SustainedCast.java:115–123`. The current PSH taper and punch cancel deliberately differ from the maintained reference's constant base thrust and repeated-punch behavior. No build, player test, release, or server change.

## Wave 17: LightBeam and DarkBeam clash order

- **LightBeam / DarkBeam:** prepare both current beam paths, resolve any opposing clash at their permitted contact, then let surviving beams render and hit. The result no longer depends on which ability ticked first or where the other beam was aiming on its previous tick. Both beams use their normal removal/cooldown on clash. Cleared or newly ineligible frames are skipped; resolution failures are isolated to the affected beam, with displays and pending entries cleaned.
- Existing charge and activation gestures, ranges, damage, duration, re-hit interval, particles, and PSH terrain/AirShield/FireShield checks remain; DarkBeam still dispels only after a confirmed hit and rechecks the target's protection. The maintained port's beam bind-slot ownership, game-tick charge/duration and foreign-input reservation remain separate; no NPC/client sync work or additional moves.
- Source: maintained AvatarWilds `BoundAbility.java:164–165`, `SpiritBeams.java:155–218, 242–261` (SHA-256 `96c2dd36debaaa3e1abf858a53c51ab5ceb19cbbdb31dbde1dbb66667c490e5d`) and exact catalog IDs `lightbeam` and `darkbeam`. No build, player test, release, or server change.

## Wave 18: Spirit Beam ownership and game ticks

- **LightBeam / DarkBeam held input:** only one of the two beams can prepare or channel through the normal player dispatcher. Selecting a different hotbar slot no longer cancels the prepared or released beam while its original slot is still bound to that beam. Replacing the original bind, leaving its world, releasing Sneak, or losing eligibility aborts the cast; the punch must still select the matching beam and reach its configured charge.
- Charge and active durations are counted in game ticks using the existing millisecond config keys. The launch rechecks the owner and age at the actual punch rather than using a stale per-tick charged flag. Canceled preparation still uses no activation cost; configured charge/duration, protections, names, rates and clash behavior remain. The existing public direct programmatic constructors remain separate from player-origin slot ownership. The maintained reference's foreign-input reservation and 200-tick default preparation limit are not part of this wave.
- Source: maintained AvatarWilds `SpiritBeams.java:56–69, 110–132, 155–177` (SHA-256 `96c2dd36debaaa3e1abf858a53c51ab5ceb19cbbdb31dbde1dbb66667c490e5d`) and `BoundAbility.java:164–165`, plus `lightbeam` and `darkbeam` catalog entries. No build, player test, release, or server change.

## Wave 19: WaterSpout ring terrain ownership

- **WaterSpoutWave ring ownership:** the formed and shrinking ring now updates only the changed cells each tick. Overlapping cells remain in place while they still expose the wave's own matching TempBlock; protected, unloaded, replaced or no-longer-selected cells are no longer retained. Cleanup releases the wave's exact tracked TempBlock rather than reverting by coordinate or restoring an already detached layer. Ring water lasts for its frame membership; the moving trail keeps its existing configured expiry.
- Scope is limited to the PSH WaterSpout ring's owned cells. Wave-first click priority, gathering, existing IceWave and its trail/enclosures, finite-source tuning, stamina and recovery are unchanged. Cross-ability terrain lease reuse and the remaining gesture/recovery differences were not ported.
- Source: maintained AvatarWilds `WaterSpout.java:396–415, 494–516, 550–587` (SHA-256 `accfeed354711695af47f7499091069c1aaef16e47a6e5644cbe1dc25ac0359d`), particularly the two-phase applyFrame cell retention and release semantics. No build, player test, release, or server change.

## Wave 20: Ordinary FireBlast terrain and knockback boundaries

- **Ordinary FireBlast:** its punch cast and flight now stop at unloaded or out-of-height terrain before block/region inspections or ray tracing, including the corners between substeps. Waterlogged cells, bubble columns, and aquatic plants stop it like liquid water; nearby drying/ignition only inspect loaded terrain. A confirmed hit still damages and ignites as configured, but knockback is skipped if its destination is unavailable or protected. Creative/spectator players are not ordinary FireBlast targets.
- Charged FireBlast, FireBurst children, launch gestures, furnace/campfire behavior, existing range/radius/speed/stamina, and registered shield collisions remain. NeoForge's shared projectile contacts, NPC casts and flavor-specific ground fire leases are not ported by this pass.
- Source: maintained AvatarWilds `BoundAbility.java:265`, `FireBlast.java:88–95, 189–207, 214–264, 274–285` (SHA-256 `a2ca98e4a9f8606ed7299260ff272a2c99f7e8cb23dfe79808458602319c59a9`) and `BendingTargets.java:25–45`. No build, player test, release, or server change.

## Wave 21: Charged FireBlast input and timing

- **Charged FireBlast:** Sneak now captures the exact hotbar slot used to start the charge. An accepted slot change cancels preparation even if another slot also binds FireBlast; an already released projectile does not depend on that slot. Sneak release measures the configured charge in server ticks immediately, so release cannot use a stale cue flag. Stamina and cooldown only commit when the release is charged, still eligible, and has a permitted, loaded, dry eye position.
- Existing millisecond settings, punch fireblast, charge cue, projectile throttle, damage/terrain/knockback, explosions and collision rules are unchanged. The maintenance reference's separate source/session registry and its 1,200-tick default preparation limit are not part of this increment.
- Source: maintained AvatarWilds `FireBlast.java:67–95, 162–176, 189–200` (SHA-256 `a2ca98e4a9f8606ed7299260ff272a2c99f7e8cb23dfe79808458602319c59a9`) and `BendingBinds.java:261`. No build, player test, release, or server change.

## Wave 22: AirScooter mount terrain and immediate dismount

- **AirScooter:** require loaded mount cells and release the ride immediately on accepted Sneak down or world change. Dismount applies one cooldown; optional seating and the underlying ground and protection checks remain.
- Source: maintained AvatarWilds `AirScooter.java:57–79, 121–147, 218–245` (SHA-256 `9e183410845341ed6b95089559629c4d8589ce0522c0ab02728365a32987401b`); `BendingBinds.java:26–35` (SHA-256 `ef7cc802453b527726c151184886a9d0b90d7dab083413b10595757c8688351d`); `BendingMotion.java:16–18, 26–29, 53–67` (SHA-256 `35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20`).
- Existing AirScooter only. Attached AirWheel isn't registered in PSH; no new move, preserving sitting Slime/PSH config. No extra fall immunity, no control/resource/region changes; quit cleanup already exists and running fall-distance reset remains. No builds/tests/live/source-host writes.

## Wave 23: AirAgility split-source mapping and potion ownership

- **AirAgility:** existing Speed or Jump Boost effects are left alone rather than overwritten, including weaker and identical effects. PSH grants its own configured 10-tick pulse only when an effect is absent and lets it expire naturally when no longer eligible.
- Source: maintained AvatarWilds `src/main/resources/data/avatarwilds/ability_catalog.json:18, 27 (airjumpflow rank-3 jump; airspeedflow rank-2 speed; no exact airagility ID)` (SHA-256 `a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c`); `SprintFlow.java:11–25,37–64` (SHA-256 `6ae912b3e762976d1d8e2976c19dcd67a7b0653707ad546d3c2e7b3eb199b5d7`); `BendingBuffs.java:13,30–57,69–84` (SHA-256 `c43693a554a32c01d5ecd17d452573b079ba3af6bfb21a541083714374f2b463`); `AbilityDirectoryCheck.java:20` (SHA-256 `e2b65fb49b590922aaf671e6ab6f28a3e5489b5cc016867c36ff31ce303f4e94`).
- Combined PSH AirAgility remains one registered passive with owner-configured JumpPower/SpeedPower. Leave all currently present potion effects untouched even when weaker, and let PSH's existing 10-tick snapshots expire rather than assume ownership or forcibly remove. Does not recreate exact NeoForge shared lease, 20-tick renewal, independent progression/toggles/permissions, or explicit immediate cleanup. No build, player test, release, or server change.

## Wave 24: AirSwipe charge timing and release

- **AirSwipe:** the held charge and partial punch strength now advance on game ticks. Sneak release or a world change clears only the pending charge, and a valid ordinary punch or normal hotbar switch behaves as before. In-flight arcs/rays/push and local tuning are unchanged.
- Source: maintained AvatarWilds `AirSwipe.java:24–44,48–104,112–118` (SHA-256 `bf70e24d82aa012e1f878f2aa5285fb24aabd8b037980583c55528607072dbc2`); `BendingBinds.java:216–228` (SHA-256 `ef7cc802453b527726c151184886a9d0b90d7dab083413b10595757c8688351d`); `SustainedCast.java:211–220,232–259 (world/cast eligibility at commit)` (SHA-256 `09833f287744dd7173bfcdb3499d395c75fc6267ac4eeae1cd5ad9c973846d55`); `ability_catalog.json:34 (slot change false; charge in ticks)` (SHA-256 `a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c`).
- Scope: existing charge prep/use only. Keeps PSH binding changes via existing ability ownership, prep timeout, max factor override, protection/stamina/cooldown and all in-flight ray mechanics. Does not add reference's 1200-tick preparation timeout, cross-ability gesture reservation or bind-edit broadcast. Slot switches remain possible while charging, including away/back if Sneak is kept held. No build, player test, release, or server change.

## Wave 25: AirBreath duration and immediate release

- **AirBreath:** the existing channel measures duration and growth in game ticks. Accepted release of Sneak or a world change clears the channel and applies the existing cooldown once, without changing damage, recoil, tuning, or terrain behavior.
- Source: maintained AvatarWilds `WindChannels.java:43–49,60–86,111–153,197–216,318–334` (SHA-256 `2fe65d53daf363d1a779d6935760ef14d8f56aa6a54eb76edc8ede39f811d4ce`); `BendingBinds.java:200 (release)` (SHA-256 `ef7cc802453b527726c151184886a9d0b90d7dab083413b10595757c8688351d`); `BoundAbility.java:76 (start)` (SHA-256 `4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702`); `ability_catalog.json:11 (20 ticks, held Sneak, cancelOnSlotChange=false)` (SHA-256 `a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c`).
- AirBreath timing and explicit release only. Retains selected-slot gating until PSH can replicate the maintained engine's exclusive input ownership; permitting off-slot breath without that would permit unintended concurrent casts. Cooldown, costs, partial grow setting, region and other permissions remain PSH policy. Damage, launch/contacts and optional PSH terrain actions untouched; no NeoForge 40-tick retained cooled-terrain lease. No builds/tests/live/source-host writes/new abilities.

## Wave 26: WaterManipulation source preparation

- **WaterManipulation:** only the original slot owns an untouched preparation. It expires after the 200-tick window or an invalid source and verifies the source again before stamina is committed. Abandoned preparations no longer clean up another cast’s water.
- Source: maintained AvatarWilds `WaterManipulation.java:106–155,175–193,214–229` (SHA-256 `405cd87377d2c1403d61d137070dee987d34b111a37cd0c6a5b5bdd4e68ea7b2`); `SustainedCast.java:126–132,257–267` (SHA-256 `09833f287744dd7173bfcdb3499d395c75fc6267ac4eeae1cd5ad9c973846d55`); `ability_catalog.json:332 (200 preparation ticks and recovery selection allowed)` (SHA-256 `a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c`).
- Existing unspent WaterManipulation source preparation only; matches reference's separate preparatory slot even though generic catalog flag is false for paid casts. No change to paid-shot steering/deflection, damage, existing finite-source/portable accounting, contacts, volume ownership after commitment or any new moves. No builds/tests/live/source-host writes. Failed portable preparation explicitly releases its own bookkeeping marker, but its source selection, mount and spend rules otherwise stay local.

## Wave 27: HeatControl held cooking and inventory safety

- **HeatControl (held cooking):** uses game ticks, leaves customized ingredients intact, and reserves ordinary storage for the cooked item before consuming the single input or paying stamina. A full inventory no longer drops the result.
- Source: maintained AvatarWilds `HeatControl.java:37–43,68–71,82–94,122–128,228–253` (SHA-256 `114c812ac66f982f5a3ce10da2616503c229aa5fda9e32bcd4d46b5045b0e712`); `BendingInventory.java:22–38,44–63` (SHA-256 `76b2e81ca61d5436852d3490ef399b8f4519e7b210267efe58a8bb406bef6c37`); `ability_catalog.json:158 (cook interval is game ticks)` (SHA-256 `a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c`).
- Existing held cooking only. Uses PSH stamina, selected bind/protection, owner timing and recipe/blue torch, stable storage snapshots and no writes to equipped/offhand slots. Bukkit-visible ItemMeta is the conservative analogue of components-patch protection; no shared native inventory policy/rollback importer. Does not alter thaw/solidify/extinguish. No builds/tests/live/source-host writes/new abilities.

## Wave 28: HeatControl extinguishing terrain ownership

- **HeatControl (held extinguishing):** only checks loaded, editable cells; a temporary block must match the exposed fire exactly before the ability can remove it. Drying a wet sponge stops if any adjacent cell cannot be inspected safely.
- Source: maintained AvatarWilds `HeatControl.java:130–142,170–191 (loaded/extent/protection/fire/sponge rules)` (SHA-256 `114c812ac66f982f5a3ce10da2616503c229aa5fda9e32bcd4d46b5045b0e712`); `TemporaryTerrain.java:87–92,162–176 (managed exposed state and exact lease identity)` (SHA-256 `0f8f1f86c55f03a0da91ed6ff9a7bc0fba67d177676cef2ab8173ae0b3a9283f`).
- Existing held EXTINGUISH terrain branch only. Keeps existing actor fire clear, radius and processing order, 128-change budget, no additional stamina/cooldown and PSH region hooks. Exact exposed TempBlock data required before retirement; if bordering unobserved/unloaded water, keep sponge wet rather than load or dry. Aimed thaw, solidify, cooking, and a shared terrain manager untouched. No builds/tests/live/source-host writes/new abilities.

## Wave 29: HealingWaters channel and world boundaries

- **HealingWaters:** a caster can hold only one channel. Charge, duration and pulses use game ticks; Sneak release or dimension change closes the effects and does not refund portable water across worlds.
- Source: maintained AvatarWilds `WaterHealing.java:60–91,215–219,271–319,350–383` (SHA-256 `f0a790ea478ef75fbd2bd7b62b4e7badf2dca4c2b7c33cdaad019bd6bbc61e70`); `BendingBinds.java:230 (release)` (SHA-256 `ef7cc802453b527726c151184886a9d0b90d7dab083413b10595757c8688351d`); `ability_catalog.json:157 (charge and duration measured in ticks)` (SHA-256 `a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c`).
- Existing HealingWaters channel lifecycle only. Maintains existing selected-slot gating instead of importing shared foreign-input reservation; keeps PSH configured pulse/charge/duration (normalizes milliseconds onto game ticks), early-release cooldown, Regeneration and Smokescreen behavior and exact existing same-world water source/refund rules. No slot ownership rewrite, portable volume rework, changed targeting, Mend changes, or new moves. No builds/tests/live/source-host writes.

## Wave 30: EarthPillars rise and knock-up boundaries

- **EarthPillars:** require loaded valid footing and continuing rise permission, and check protected vertical cells before rise-assist or final knock-up. Creative and Spectator players are not treated as hostile targets. Existing physical columns, timing, damage, and combo/fall paths remain.
- Source: maintained AvatarWilds `EarthPillars.java:61–70,82–98,108–130` (SHA-256 `a7ac71d0ac78895c85d9bce1aa5e2168f71fe87cc0d7d56afa35a16ff48ffd68`); `EarthCastActor.java:60–62,73–76` (SHA-256 `ea463ffbebc9d0f6d0f86a6197e53c4537248d127c77215eb79674461be1224e`); `BendingTargets.java:25–49` (SHA-256 `9843cc9b5d6c40748881d5a91669c6a9139a2b0ac68033fe0fd70d5066959251`); `BendingMotion.java:16–18,30–45` (SHA-256 `35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20`).
- Existing EarthPillars grounding and motion authorization only. Keeps physical PSH pillars and held duration, grounded hostile selection, damage/knockup amounts, combo/fall paths and cooldown; no client effect replacement, native town entry or new abilities. Uses PSH region hooks for sampled vertical travel. No builds/tests/live/source-host writes.

## Wave 31: Tremorsense maps to TerraSense

- **Tremorsense:** functionally maps to TerraSense without renaming. Grounded, loaded and permitted contact is required for the existing glow/smoke; the scan stops at unavailable or protected cells, and the caster is the only recipient of a marker.
- Source: maintained AvatarWilds `SeismicSense.java:34–40,160–202,317–344,399–411` (SHA-256 `d3baffd918053f9cfc48809f35fc2fd000fc24d3ffe68377147406cfad83b0ee`); `BendingPassive.java:31,51–57` (SHA-256 `ddd75071ba8e7820ac55de8298411dcbfe699d58f9c1e07f45e95e51a585f227`); `ability_catalog.json:307; terrasense PASSIVE; no tremorsense/seismicsense IDs` (SHA-256 `a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c`).
- Functional alias, not a rename or full port. Existing PSH glow and click-smoke only. Preserves earthbendable terrain, darkness, current configured scan depth/radius, grounded sticky range and permissions; blocks scans through unavailable/protected coordinates, requires private output and clears sight when airborne, disabled or changing world. No new contours, outlines, blinded mode, active seismic move or broader hidden information. No builds/tests/live/source-host writes.

## Wave 32: AvatarState closes on world change

- **AvatarState:** the state belongs to the cast’s original world. An accepted world change ends it with ordinary cooldown once, and a delayed low-health boost cannot affect a stale, departed, or offline session.
- Source: Maintained avatarwilds-neoforge working-tree base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/AvatarState.java:77–95,182–186,280–303,356–382 SHA-256 e47de1babfd8b28ede91ab509e22c1578c9dd5e1fe6164d7bbb9ba79f466c63d; src/main/resources/data/avatarwilds/ability_catalog.json:38 exact avatarstate PUNCH/no hotbar cancellation, SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c. PSH global PlayerQuit cleanup is already BendingListener.java:1352–1357.
- Current duration, tuning, permissions, binding behavior and quit cleanup remain local. No build, player test, release, or server change.

## Wave 33: RaiseEarth and wall source capture

- **RaiseEarth and RaiseEarthWall:** capture contiguous dry, loaded, permitted source earth. A valid shorter column can still rise, and upward shifts recheck the terrain without registering unused fringe blocks. Local wall geometry and downward Collapse remain unchanged.
- Source: Maintained AvatarWilds NeoForge working files at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/EarthColumns.java:119–139,147–169,192–201,220–246 SHA-256 942e1a7cbe27059d3026bd0437382c31e94644e3f37503c6d5644365719f0e18; EarthSource.java:103–107,175–186 SHA-256 1ed3512d807d1764f0adda13a9e75b8347018b4e115a4bc50e0d3972b8764b63; catalog src/main/resources/data/avatarwilds/ability_catalog.json:254 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No build, player test, release, or server change.

## Wave 34: IceBlast’s vertical setup

- **IceBlast:** the existing punch now visibly lifts from the source along a checked, permitted vertical path before the shot can collide or fly. Obstruction before launch preparation is checked before paying, and subsequent rise steps recheck it. Steering during the lift sets the outgoing aim. Range, damage, source accounting and cooldown remain local.
- Source: Maintained AvatarWilds NeoForge working files at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/IceBlast.java:89–107,249–275 SHA-256 1f98045e2bc0a8f31349f19a373be426bc9598810eb17a71e5d542b203477430; WaterSource.java:365–370 SHA-256 0af4fa67faf3b71da0f557939d1024fd2f7c3c69ac1dbe11c1703edf325dc31f; exact catalog row 166, SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No build, player test, release, or server change.

## Wave 35: PhaseChange melt recovery

- **PhaseChange (Melt):** releasing Sneak ends the held cast immediately. Recovery and melt progress count only terrain that actually changes; protected, out-of-world, and unloaded cells do not consume melt progress. A world change ends the old session.
- Source: Maintained AvatarWilds NeoForge working files at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/PhaseChange.java:45–47,66–89,146–169,176–204,206–227,245–252 SHA-256 b7f27b8d428501ad383988122c4c009b1da76aed00104e0dea7f91ceb9529aaa; exact catalog row 236 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- Freeze, startup stamina, tuning, and platform-specific aim/lease behavior are retained. No build, player test, release, or server change.

## Wave 36: FastSwim held duration and destination

- **FastSwim:** held Sneak uses game ticks, including time spent suppressed by WaterSpout. An accepted release ends the active hold. The feet destination is checked for protection, loaded chunks and world height, while the existing eye route collision check, passive toggles, speed and other suppression rules are retained.
- Source: Maintained AvatarWilds NeoForge working files at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/WaterPassives.java:21–22,26–36,51–83 SHA-256 636704b86d6cfd88d74fd09a59a375763d20810d094b779338d952f5b3430401; BendingMotion.java:16–18,26–29,53–68 SHA-256 35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20; BendingPassive.java:25,51–57 SHA-256 ddd75071ba8e7820ac55de8298411dcbfe699d58f9c1e07f45e95e51a585f227; exact catalog row 122 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 37: WaterArms Freeze launch ownership and ammo

- **WaterArms Freeze:** a shot checks the current formed arms, Icebending permission, available arm and valid origin/aim before spending one shot and the existing per-arm cooldown. The exact owner keeps the final launched shot alive until it finishes, unless manually dismissed. Rejected starts spend nothing. Spear, Whip and other move behavior and tuning are unchanged.
- Source: Maintained AvatarWilds NeoForge working files at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/water/WaterArms.java:120–138,631–638,861–893,1013–1025,1146–1162 SHA-256 8595fb60fd37b1962604c3152b9b200cc3c7353f13eb063c29014da9c5ad5457; exact WaterArms Freeze mode catalog row 327 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 38: Paralyze held restraint and recovery

- **Paralyze:** an acquired restraint revalidates the caster, exact target and cast world on every tick; invalid or expired holds release their own restraint. Recovery starts once when an acquired hold ends, not when it starts. A failed acquisition or canceled startup has no recovery. Existing melee attribution, configured hold duration, gravity and overlapping restraint behavior are preserved.
- Source: Maintained AvatarWilds NeoForge working files at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/ChiMelee.java:288–333 SHA-256 37c132906cd27b4ea84bf7ed085ae44aa5f6858b54466ec83a9f0ae82bd41072; FootRestraints.java:10,16–39,41–50,62–65 SHA-256 7d59acfe5e0cd4c05e9cee53bdbc2a4b78f01ec2d72c239816427ad5a846460; exact `paralyze` catalog row 234 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 39: AcrobatStance active checks and timing

- **AcrobatStance:** timeout counts game ticks and changing worlds ends the stance. Both existing chi-block chance callers now require the exact active, eligible stance, rather than a stale pointer. Potion ownership, movement tuning, chance math, and cooldown configuration are preserved.
- Source: Maintained AvatarWilds NeoForge working files at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/ChiStances.java:85–101,143–155,209–235,275–289,313–320 SHA-256 5fc077da6c792c1a024112e630ee0502da81b44c3a8b222ac676200a59f8555c; BendingBuffs.java:13–46,61–65 SHA-256 c43693a554a32c01d5ecd17d452573b079ba3af6bfb21a541083714374f2b463; exact catalog row 4 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 40: FerroControl terrain boundary and paired door write

- **FerroControl:** aim stays within the sampled loaded world bounds. Both permanent iron-door halves are verified before charging cooldown, and a partial write rolls back only while its own block data is still exposed. Iron trapdoors, targeting range, protection, Sneak and tuning are retained.
- Source: Maintained AvatarWilds NeoForge working files at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/FerroControl.java:13–18,21–62 SHA-256 e2bf2455decb86b1480e7feb3f9b6800328e3e29375f7d41b62d6410f23db8c0; WaterSource.java:87–113 SHA-256 0af4fa67faf3b71da0f557939d1024fd2f7c3c69ac1dbe11c1703edf325dc31f; exact catalog row 123 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 41: AirBurst held sphere and cone

- **AirBurst:** the single pending held charge uses game ticks. Accepted Sneak release fires a ready sphere or cancels an early charge, and an eligible held punch claims the cone. Stale and cross-world held charges cannot launch. Both existing wave implementations, stamina and cooldown settings, and the landing-triggered burst remain.
- Source: Maintained AvatarWilds NeoForge working files at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/AirBurst.java:36–73,92–104,112–121 SHA-256 67d2ab46b9010c3e776d55e92d601609b257f0eb1c174fce485e419e2ea5ebe2; exact catalog row 12 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 42: OctopusForm ring-strike ownership

- **OctopusForm:** the ring strike must come from the current, formed, held cast. Each eligible target is contacted once per punch and knockback checks the loaded, unprotected destination. Ring geometry, damage, cooldown and source/bottle logic are retained.
- Source: Maintained AvatarWilds NeoForge working files at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/OctopusForm.java:89–101,166–184,372–407 SHA-256 41ab5be36ff395516bff761ae16af87af3a41d8570e524b53672f31887c058a2; exact catalog row 226 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 43: Collapse captured dry terrain only

- **Collapse pillar and wall:** capture bounds now follow contiguous dry, loaded and permitted source mass. Occupied downward destinations are rejected before committing a blocked cast. The affected window covers the actual column rather than its fringe. Existing gestures, config keys and reversal remain.
- Source: Maintained AvatarWilds NeoForge working files at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/EarthColumns.java:119–139,171–200,220–261,335–358 SHA-256 942e1a7cbe27059d3026bd0437382c31e94644e3f37503c6d5644365719f0e18; exact catalog row 61 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 44: IceSpike pillar aim and source

- **IceSpike Pillar:** soft aim selects a visible forward hostile, using solid cover and protected terrain before accepting it. If that target’s floor cannot host a pillar, aim falls back to the first actual terrain hit rather than finding ice through rock. Loaded and legal conditions apply as the pillar grows. Blast, field selection, native contact and recovery remain.
- Source: Maintained AvatarWilds NeoForge working files at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/IceSpike.java:55–77,109–129,238–251 SHA-256 b3ce90faf3d453c17295aec9b5365dad5c051c5e9547950c9915e5d93e0c23e3; BendingTargets.java:87–115 SHA-256 9843cc9b5d6c40748881d5a91669c6a9139a2b0ac68033fe0fd70d5066959251; WaterSource.java:87–113 SHA-256 0af4fa67faf3b71da0f557939d1024fd2f7c3c69ac1dbe11c1703edf325dc31f; exact catalog row 173 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 45: MetalClips held loose iron attraction

- **MetalClips:** ordinary held attraction pulls loose iron toward the caster through a loaded, permitted path, limits speed and candidates, and skips active clip projectiles. Existing named-Magnet extra materials and equipment behavior, shot, restraint and recovery remain.
- Source: Maintained AvatarWilds NeoForge working files at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/MetalBindings.java:110–121,139–147,323–345,365–395 SHA-256 0621b8e8fe6954bf342f0b5d5de1d7191cded09d9cb9a2e170b408d3ca19e774; BendingMotion.java:16–18,30–45,53–76 SHA-256 35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20; exact catalog row 216 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 46: HighJump game-tick follow-up lifecycle

- **HighJump:** refreshes the current maneuver both on input and on ticks, clearing stale state after landing, a world change, or a failed liftoff. The independent lanes use game ticks for the four-tick input gate and discounted follow-up window. The optional shared cooldown, original protections, motion and particles are retained.
- Source: Maintained AvatarWilds NeoForge working files at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/HighJump.java:23–32,35–65,69–83,114–118 SHA-256 eaf08475b6a8300d59cbfa45f249edccfbe8d5b43ce600116b77b383124d017e; exact catalog row 161 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 47: FireKick and pending FireBlast charge hand-off

- **FireKick:** the existing delayed combo reserves the exact pending charged FireBlast and consumes it only after the kick starts. A failed kick allows the previously valid release to proceed only if still legal. Active projectiles, unrelated casts, ribbon geometry, and recipe are untouched.
- Source: Maintained AvatarWilds NeoForge working files at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/FireRibbon.java:52–75,91–106 SHA-256 a843c878fcc41b8cdd40db487e4372a98a71dc3f0f30eb21502f9646eabf1277; FireBlast.java:78–90 SHA-256 a2ca98e4a9f8606ed7299260ff272a2c99f7e8cb23dfe79808458602319c59a9; BendingCombos.java:70 SHA-256 9a4b666d9fc518a1a13b9aeb52189e246f355c5b49e0fd06685969480278e0b2; exact catalog row 132 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 48: AirSweep stream contact and protection

- **AirSweep:** the existing staggered streams now check loaded terrain, cover and barriers before progressing or affecting entities. Protected knockback is refused independently of damage, and wall impacts require actual applied movement. Existing one-hit damage, recipe, geometry and other fire streams remain.
- Source: Maintained AvatarWilds NeoForge working files at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/AirCombos.java:90–101,192–217,220–239,254–273 SHA-256 b3d58fbd30248b95ede058f4e4d42c379e9bf98f3a16726390a1ba40912be723; AirAttackSource.java:219–223,267–270 SHA-256 5af6bbd71aa9dc797a5cd40ad8ca1ae529daeb30c30dbcc08d90957204aa731d; BendingMotion.java:16–18,30–45,53–76 SHA-256 35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20; exact catalog row 33 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 49: Tall Twister ground-following and linger

- **Twister:** the existing tall cyclone rides above nearby loaded ground, maintains height across gaps, stops at its configured destination, and uses game ticks to linger. Loaded and regional checks apply before travel and effects. Existing recipe, lift and tuning are retained.
- Source: Maintained AvatarWilds NeoForge working files at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/AirCyclones.java:53–74,191–240,254–270,283–293 SHA-256 265769539c6ae06bda1c8d1f7f7b01a77a566b5bee901525888810dfe4df10d9; exact catalog row 316 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 50: Illumination carried light ownership

- **Illumination:** active light ends on world change; passive light can relocate without retaining its old cell. The cast checks loaded, allowed air and retains or releases only its own exposed light. Recovery starts after the first real placement. Existing darkness threshold, hand restrictions, passive mode and Tremorsense exclusion remain.
- Source: Maintained AvatarWilds NeoForge working files at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/FireVision.java:171–176,209–211,223–273,286–296 SHA-256 4b8633351f2e9c5982fb637c732668c7d0bb8c8671f4069b9ce91d7165c964cd; exact catalog row 180 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 51: IceBullet held cavern firing window

- **IceBullet:** the existing combo holds its original slot and binding. Shots wait for actual owned ice and a clear muzzle, then use game ticks for alternating and repeated inputs. Cooldown no longer charges when water was never drawn. Existing cavern shape, projectiles, and resource tuning remain.
- Source: Maintained AvatarWilds NeoForge working files at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/IceConstruction.java:51–58,78–96,346–374,445–482,485–520 SHA-256 c4b0f3050d256b35de76b356724794ccbb386d00098a0a7b91f9893c1fc4f46b; exact catalog row 167 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 52: FireBreath checks the swept stream in its original world

- A breath stops after a world change and before crossing unloaded terrain or a shield. Local hit tuning, protected ice scope and native bindings remain unchanged.
- Source: Maintained AvatarWilds NeoForge working files at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/FireBreaths.java:58–69,129–131,150–183,193–209 SHA-256 f632aa07150f26a3eb09d5dcc06f7120c4d631fdca2478f91f50dbdd433163f9; BendingMotion.java:16–18,53–76 (same exact maintained source verified earlier, SHA-256 35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20); exact catalog row 127 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 53: FireSpin checks ring contact and push paths

- FireSpin uses its own live ring to check loaded terrain and shield crossings. Knockback requires accepted damage and a permitted path; FireKick and other FireComboStream users retain their behavior.
- Source: Maintained AvatarWilds NeoForge working Java at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; FireRibbon.java:92–101,162–184,192–205 SHA-256 a843c878fcc41b8cdd40db487e4372a98a71dc3f0f30eb21502f9646eabf1277; BendingMotion.java:16–18,30–45,53–76 SHA-256 35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20; one exact firespin combo row ability_catalog.json:140 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 54: Lightning releases on accepted Sneak-up in its original world

- Release checks the exact charge tick and loaded, permitted cast origins before spending stamina. Crossing worlds ends live bolts and preparations; conduction and existing tuning remain unchanged.
- Source: Maintained AvatarWilds NeoForge working Java at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; Lightning.java:68–89,99–102,123–137,220–234,269–281,425–430,438–443 SHA-256 bda25c85fc3c8773074a02c63434bf8e6b452926c87dc2935445d9b12571e39c; BendingBinds.java:257–261,298–299 SHA-256 ef7cc802453b527726c151184886a9d0b90d7dab083413b10595757c8688351d; SustainedCast.java:257–266 SHA-256 09833f287744dd7173bfcdb3499d395c75fc6267ac4eeae1cd5ad9c973846d55; exact lightning row ability_catalog.json:203 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 55: LavaFlow solidifies only the exposed lava it owns

- Solidify seeks the exact exposed temporary lava and restores through its original owner. Unowned lava can cool temporarily only if its replacement installs; melt, radial spread, and tuning stay unchanged.
- Source: Maintained AvatarWilds NeoForge working Java at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; LavaFlow.java:164–174,181–205,247–255 SHA-256 fedad29a78be19aaf551e31b96ae0b9d3f6eaaaee51285ec0cad013292b27669; LavaTerrain.java:39–55,109–111,153–165 SHA-256 ac023e6c8f6849ff85730b7d384dc5d47a015cab877c3e6a6a9b4290cca8fccb; exact existing lavaflow row ability_catalog.json:193 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 56: WaterArms Spear only traps on eligible ice impacts

- Plain water shots cannot create an ice sphere. Ice Spears require a visible, permitted target and an accepted hit when damage is enabled; launch tuning and Freeze stay unchanged.
- Source: Maintained AvatarWilds NeoForge working Java at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; water/WaterArms.java:46–53,120–137,664–671,922–945,1002–1024,1054–1066,1146–1160 SHA-256 8595fb60fd37b1962604c3152b9b200cc3c7353f13eb063c29014da9c5ad5457; water/IceSpearTrap.java:39–45,63–96 SHA-256 29cae394b8abe8d65b8147480d40891cf7d90722f636f3d55c6473bd1abf4d29; exact waterarms multi catalog row ability_catalog.json:327 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 57: Suffocate honors its original slot and world

- Accepted Sneak release, other hotbar slots and world changes end the same channel immediately. Stopped channels cannot finish applying a pulse through callbacks. Timing and tuning stay unchanged.
- Source: Maintained AvatarWilds NeoForge working Java at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; Suffocate.java:38–42,67–83,95–107,179–209 SHA-256 6dc6537b189fa4cf80f94bba3fbcf90388de6de08be818e6647bb63c272168d5; BendingBinds.java:228,489 SHA-256 ef7cc802453b527726c151184886a9d0b90d7dab083413b10595757c8688351d; exact suffocate row ability_catalog.json:298 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c (cancelOnSlotChange=true).
- No builds, tests, release or server changes.

## Wave 58: SurgeWave checks water contact and push paths

- The wave requires loaded reachable water contact before freezing, extinguishing or pushing a target. Knockback checks loaded and permitted space. SurgeWall and deeper terrain behavior remain pending.
- Source: Maintained AvatarWilds NeoForge working Java at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; WaterSurge.java:154–184 sha-256 042cf67d3cceea8747e930c22f6d80530543730038ad17f86e04c338b937cc96; WaterOffense.java:425–439,450–456 sha-256 af98e7b359b5e7654d5fac24341df806321ef1b56e09e907573256f838bf6b41; BendingMotion.java:30–45 sha-256 35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20; exact surge active row ability_catalog.json:301 sha-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 59: SurgeWall freezes and thaws only its own formed shield

- Only a formed held wall can change material. It updates exposed cells it owns in place, preserving the original terrain and foreign overlays. SurgeWave stays unchanged.
- Source: Maintained AvatarWilds NeoForge working Java at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; WaterSurge.java:41–50,98–107,130–152,192–202 SHA-256 042cf67d3cceea8747e930c22f6d80530543730038ad17f86e04c338b937cc96; WaterOffense.java:479–520,542–564 SHA-256 af98e7b359b5e7654d5fac24341df806321ef1b56e09e907573256f838bf6b41; exact surge active row ability_catalog.json:301 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 60: Extraction revalidates the original ore before debit

- Aim is limited to loaded sections. Ore must stay within reach and retain the same state and authority after block-change callbacks. Rewards, journal, and golem behavior remain unchanged.
- Source: Maintained AvatarWilds NeoForge working Java at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; Extraction.java:178–196,214–237 SHA-256 c8555b81738bc3979123b3d125f49e50d11493bf300d3b452977aac7297e0bf9; BendingMotion.java:53–76 SHA-256 35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20; WaterSource.java:87–113 SHA-256 0af4fa67faf3b71da0f557939d1024fd2f7c3c69ac1dbe11c1703edf325dc31f; exact extraction catalog row ability_catalog.json:121 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Wave 61: FrostBreath respects loaded terrain and its own ice

- The sweep stops at unloaded cells or foreign ice. A live owned ice layer may be renewed without shortening its lifetime. Damage, snow settings, and timing are unchanged.
- Source: Maintained AvatarWilds NeoForge working Java at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; FrostBreath.java:190–202,229–277,280–303 SHA-256 0bd58c80ad8b9f95c475b30b36d8847b79ac5e34285e6c23b473fd66d4339738; exact frostbreath catalog row ability_catalog.json:153 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- No builds, tests, release or server changes.

## Source dispositions

The 178 rows link to 193 distinct Java files. Of these rows, 155 have a direct catalog ID, nine map to a parent, a split behavior or an alias, and 14 have no direct current ID. Rows include technical helpers and disabled legacy code. The loaded registry depends on server settings.

The table maps the original comparison inventory and incorporates the November changes. Catalog IDs refer to the earlier catalog. Earlier waves below remain as change history. For the common dispatch, payment and protection rules, see the [Spigot audit](#wave-173--spigot-behavior-and-lifecycle-audit).

| PSH behavior | Source witness | Avatar Wilds catalog | Disposition |
|---|---|---|---|
| Acrobatics | [Acrobatics.java](../src/main/java/com/projectsevenhavens/chiblocking/passive/Acrobatics.java) | `acrobatics` (chi/passive) | CombatPassives. Use the strongest eligible fall reduction once, including Spirit passives. PSH defaults to 45% damage taken. |
| AcrobatStance | [AcrobatStance.java](../src/main/java/com/projectsevenhavens/chiblocking/AcrobatStance.java) | `acrobatstance` (chi/active) | ChiStances. Own the jump and speed effects, check the stance is still active before boosting Chi block, and release owned effects on exit. |
| Afterglow | [Afterglow.java](../src/main/java/com/projectsevenhavens/spirit/ability/lightspirit/passive/Afterglow.java) | `afterglow` (lightspirit/passive) | CombatPassives and Afterglow. A confirmed death leaves a bounded, independently timed pulse. Check loaded paths, allegiance, cooldown and the original profile before applying one heal or hit. |
| Agility | [Dash.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/Dash.java), [Soar.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/Soar.java) | `agility` (spirit/active) | SpiritMobility. Punch for Dash or hold sneak for Soar with separate recovery, swept clearance and the original slot. Keep PSH movement tuning. |
| Agility2 | [Agility2.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/Agility2.java) | `agility2` (spirit/active) | SpiritMobility. Alternate velocity dash and steerable held flight use distinct timers, route checks and Levitation exclusion. Preserve the Skyrocket recipe. |
| AirAgility | [AirAgility.java](../src/main/java/com/projectsevenhavens/airbending/passive/AirAgility.java) | `airjumpflow` + `airspeedflow` (split air/passives) | SprintFlow and BendingBuffs. Keep combined sprint grants and precedence for external potion effects. PSH has no separate progression track. |
| AirBlast | [AirBlast.java](../src/main/java/com/projectsevenhavens/airbending/AirBlast.java) | `airblast` (air/active) | AirGusts. Protected 600-tick selected origin, immediate slot and rebind cancellation, shared 256 ordinary gust limit. Preserve PSH force, switches and Burst provenance. |
| AirBreath | [AirBreath.java](../src/main/java/com/projectsevenhavens/airbending/AirBreath.java) | `airbreath` (air/active) | WindChannels. Keep the off-slot channel. Check the last visible beam sample, preserve swimmer aid and cancel the exit push when a follow-up contact is denied. |
| AirBurst | [AirBurst.java](../src/main/java/com/projectsevenhavens/airbending/AirBurst.java) | `airburst` (air/active) | AirBurst. Automatic once per fall, held sphere or punch cone lasting up to 1,200 ticks. Keep charge through slot changes. Release on AirBurst to fire. Losing the original bind cancels preparation. |
| AirSaturation | [AirSaturation.java](../src/main/java/com/projectsevenhavens/airbending/passive/AirSaturation.java) | `airsaturation` (air/passive) | AirPassives.hunger. Existing eligibility and owner exhaustion factor retained. |
| AirScooter | [AirScooter.java](../src/main/java/com/projectsevenhavens/airbending/AirScooter.java) | `airscooter` (air/active) | AirScooter. Sprint jump, floor and dismount checks, validated velocity and disposable seat. Failed mounting releases the ride. |
| AirShield | [AirShield.java](../src/main/java/com/projectsevenhavens/airbending/AirShield.java) | `airshield` (air/active) | AirShield. Keep the held sphere across slot switches. Permit the matching AirStream steps during the hold. Release or original bind loss ends the shield. Keep separate Avatar projection and configured recovery. |
| AirSpout | [AirSpout.java](../src/main/java/com/projectsevenhavens/airbending/AirSpout.java) | `airspout` (air/active) | AirSpout. Exclusive with WaterSpout. Recheck saved bindings under overlays and stop on removal. Retain controlled hover and owner flight option. |
| AirStream | [AirStream.java](../src/main/java/com/projectsevenhavens/airbending/combo/AirStream.java) | `airstream` (air/combo) | AirStream. One per owner and 128 total. Follow visible hitboxes, steer toward distant feet, time carry from first capture. Release stops the channel. Uses Spigot entities and particles. |
| AirSuction | [AirSuction.java](../src/main/java/com/projectsevenhavens/airbending/AirSuction.java) | `airsuction` (air/active) | AirGusts. A direct punch can launch during AirSpout. Validate the selected origin, eye range, liquid, world and permissions. Reset fall distance only for an accepted pull. |
| AirSweep | [AirSweep.java](../src/main/java/com/projectsevenhavens/airbending/combo/AirSweep.java) | `airsweep` (air/combo) | AirCombos. Discard pending Burst on success, reserve eight ticks, check impulse before wall-impact tracking. Keep PSH ribbon geometry. |
| AirSwipe | [AirSwipe.java](../src/main/java/com/projectsevenhavens/airbending/AirSwipe.java) | `airswipe` (air/active) | AirSwipe. Hold then punch, release cancels. Respect harvest and drop vetoes. A launched swipe crosses passable water while submerged activation remains blocked. |
| Alleviate | [Alleviate.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/Alleviate.java) | `alleviate` (lightspirit/active) | SpiritHealing. Lock the target during preparation. Pay on the first heal, leave two health for transfers and use one sustained drain. Release or original bind replacement ends it. |
| AvatarState | [AvatarState.java](../src/main/java/com/projectsevenhavens/avatar/AvatarState.java) | `avatarstate` (avatar/active) | AvatarState.toggle and senseHealth. Keep PSH’s manual bind and absolute health threshold. Exact lethal damage can trigger the configured save. Check the owner and world before the delayed boost. |
| Awakening | [Awakening.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/combo/Awakening.java) | `awakening` (lightspirit/combo) | Awakening. Begin recovery on admission to the limited field. Revalidate owned summons, plants, contacts and swept beams. Use Spigot entities and owned terrain. |
| Berserker | [Berserker.java](../src/main/java/com/projectsevenhavens/spirit/ability/dark/Berserker.java) | `berserker` (darkspirit/active) | Berserker. Charge and sacrifice with a two-health reserve and 75% ceiling. Actual sacrifice powers a timed surge. Recover on exit. |
| Blaze | [Blaze.java](../src/main/java/com/projectsevenhavens/firebending/Blaze.java), [BlazeArc.java](../src/main/java/com/projectsevenhavens/firebending/BlazeArc.java), [BlazeRing.java](../src/main/java/com/projectsevenhavens/firebending/BlazeRing.java) | `blaze` (fire/active) | Blaze. Fan and ring advance on ticks with a 1,200-tick bound. Arcs are children of a single paid cast and check loaded ground. |
| Bloodbending | [Bloodbending.java](../src/main/java/com/projectsevenhavens/waterbending/blood/Bloodbending.java) | `bloodbending` (blood/active) | BloodTechniques.Group. Punch to add a target. An empty punch keeps the group. One punch per tick and protected final velocity. PSH keeps Avatar capture and an optional throw when aiming at a held target. |
| Bottlebending | [WaterReturn.java](../src/main/java/com/projectsevenhavens/waterbending/util/WaterReturn.java) | — | WaterReturn and WaterBottles. Hidden portable intake helper. Check containers, inventories and source ownership. Surviving water stays player- and world-scoped for 200 ticks. |
| Calling | [Calling.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/Calling.java) | `calling` (spirit/active) | Calling and SpiritSummons. Sneak-punch opens a portal. Reserve capacity before the start event. Allow overlapping paid portals after recovery. Keep charge separate from the 16-second stock summon lifetime. |
| CallingRift | [CallingRift.java](../src/main/java/com/projectsevenhavens/spirit/ability/primal/CallingRift.java) | `callingrift` (primal/active) | Calling. Punch for small, sneak or sneak-punch for large. Reserve capacity, check health and pay after admission. Each cast owns its guarded pursuit and contacts. Avoid destructive native behavior. |
| CallingRift2 | [CallingRift2.java](../src/main/java/com/projectsevenhavens/spirit/ability/primal/CallingRift2.java) | `callingrift2` (primal/active) | CallingTest. Punch and sneak choose small and large. A zero-warmup portal attempts its spawn immediately so a veto is free. Recheck costs, validate focus and remove only the summons belonging to the cast. |
| Catapult | [Catapult.java](../src/main/java/com/projectsevenhavens/earthbending/Catapult.java) | `catapult` (earth/active) | Catapult. One preparation per caster and 128 total. Release or max stage launches once, check final velocity and permissions before the terrain shift. |
| ChiAgility | [ChiAgility.java](../src/main/java/com/projectsevenhavens/chiblocking/passive/ChiAgility.java) | — | PSH only. BendingStore retires this ID. Keep the existing sprint buffs and config. |
| ChiSaturation | [ChiSaturation.java](../src/main/java/com/projectsevenhavens/chiblocking/passive/ChiSaturation.java) | — | PSH only. BendingStore retires this ID. Keep the existing hunger modifier. |
| Collapse | [Collapse.java](../src/main/java/com/projectsevenhavens/earthbending/Collapse.java), [CollapseWall.java](../src/main/java/com/projectsevenhavens/earthbending/CollapseWall.java) | `collapse` (earth/active) | EarthColumns. Use the same covered-soil selection for pillar and wall. Check occupants, dry mass and temporary terrain ownership on each shift. Keep the single activation. |
| Combustion | [Combustion.java](../src/main/java/com/projectsevenhavens/firebending/combustion/Combustion.java) | `combustion` (combustion/active) | Combustion. Resolve release or changed original binding at current charge age. Reserve foreign inputs during unstable early release. Preserve steering, fuse and configured blast. |
| Corrupt | [Corrupt.java](../src/main/java/com/projectsevenhavens/spirit/ability/water/Corrupt.java) | `corrupt` (water/active) | Spirit conversion. Hold on the original slot and fixed visible recipient. Require permanent eligibility for player changes and safe vanilla mob replacement. Shared exclusion with Purify. |
| Corruption | [Corruption.java](../src/main/java/com/projectsevenhavens/spirit/ability/dark/Corruption.java) | `corruption` (darkspirit/active) | Corruption. A held field releases into a timed fade. Use visual tiles without changing terrain, bounded contacts, tracked spiders and caster-safe targeting. |
| DarkAgility | [DarkDash.java](../src/main/java/com/projectsevenhavens/spirit/ability/dark/DarkDash.java), [DarkSoar.java](../src/main/java/com/projectsevenhavens/spirit/ability/dark/DarkSoar.java) | `darkagility` (darkspirit/active) | SpiritMobility. DarkDash on punch, steering DarkSoar on sneak. Preserve independent recovery, original bind ownership, shared exclusion and dark visuals. |
| DarkAlliance | [DarkAlliance.java](../src/main/java/com/projectsevenhavens/spirit/ability/darkspirit/passive/DarkAlliance.java) | — | PSH-only passive, disabled by default. Honor the correct setting and live permission. Keep the summon-owner targeting exemption separate. |
| DarkBeam | [DarkBeam.java](../src/main/java/com/projectsevenhavens/spirit/ability/dark/DarkBeam.java) | `darkbeam` (darkspirit/active) | SpiritBeams. Hold then punch, grow and trace in substeps. Check opposing beams and barriers before applying damage. Dispel only after confirmed loss. |
| DarkBeamCharge | [DarkBeamCharge.java](../src/main/java/com/projectsevenhavens/spirit/ability/dark/DarkBeamCharge.java) | `darkbeam` (internal helper) | Hidden DarkBeam preparer. Reserve the original bind, enforce the deadline and ready state and cancel unpaid on release. |
| DarkBlast | [DarkBlast.java](../src/main/java/com/projectsevenhavens/spirit/ability/dark/DarkBlast.java) | — | PSH-only, disabled by default. Retain its click projectile and check protected contact, world, duration and first hit. No new input for the legacy helper. |
| DarkTether | [DarkTether.java](../src/main/java/com/projectsevenhavens/spirit/ability/dark/DarkTether.java) | `darktether` (darkspirit/active) | SpiritTethers. Copy permitted benefits and provide Resistance under a tracked lease. Retarget using game ticks and retain original bind ownership. |
| DensityShift | [DensityShift.java](../src/main/java/com/projectsevenhavens/earthbending/passive/DensityShift.java) | `densityshift` (earth/passive) | DensityShift. Keep the protected landing patch and retire only owned layers. Preserve existing passive eligibility. |
| EarthArmor | [EarthArmor.java](../src/main/java/com/projectsevenhavens/earthbending/EarthArmor.java) | `eartharmor` (earth/active) | EarthArmor and AbsorptionPool. Resolve permitted cover before selecting the two dry blocks. Reserve gathering, verify armor and finite ward ownership. Punch can spend armor for a protected wall. |
| EarthBlast | [EarthBlast.java](../src/main/java/com/projectsevenhavens/earthbending/EarthBlast.java) | `earthblast` (earth/active) | EarthBlast. Pay on borrowing the hovering source. Lift out of a recessed cell before approaching the hand. A queued punch launches once. Terrain and entity contacts both use the flight radius. Keep paid and protected takeover and the legacy path. |
| EarthDome | [EarthDomeSelf.java](../src/main/java/com/projectsevenhavens/earthbending/combo/EarthDomeSelf.java) | `earthdome` (earth/combo) | EarthDome. Self combo rechecks the actual clicked source and final target block before dispatch. Shared recovery with the projected recipe. |
| EarthDomeHidden | [EarthDome.java](../src/main/java/com/projectsevenhavens/earthbending/EarthDome.java) | `earthdome` (internal helper) | EarthDome and EarthColumns. Internal two-ring builder only, inherits the parent payment and protected column checks. |
| EarthDomeOthers | [EarthDomeOthers.java](../src/main/java/com/projectsevenhavens/earthbending/combo/EarthDomeOthers.java) | `earthdomeothers` (earth/combo) | EarthDome. Projected RaiseEarth and Shockwave recipe validates source and projected clearance. Share cooldown with self. |
| EarthGrab | [EarthGrab.java](../src/main/java/com/projectsevenhavens/earthbending/EarthGrab.java) | `earthgrab` (earth/active) | EarthGrab. Drag reserves input until release. Rebinding ends the pulse. Optional PSH trap floor is separately owned and restored. |
| EarthPillars | [EarthPillars.java](../src/main/java/com/projectsevenhavens/earthbending/combo/EarthPillars.java) | `earthpillars` (earth/combo) | EarthPillars. Accept the Shockwave and Catapult recipe on release. Capture and recheck the original dry support before payment, damage and movement. Keep the Catapult fall trigger, owner damage and optional physical columns. |
| EarthSmash | [EarthSmash.java](../src/main/java/com/projectsevenhavens/earthbending/EarthSmash.java) | `earthsmash` (earth/active) | EarthSmash. Preserve original-slot preparation, lifting, grab and transfers. Use on the held boulder boards it. Recheck rider permissions, terrain clearance, dismount and block restoration. |
| EarthTunnel | [EarthTunnel.java](../src/main/java/com/projectsevenhavens/earthbending/EarthTunnel.java) | `earthtunnel` (earth/active) | EarthTunnel. Bounded single drill with clipped, loaded aim and fixed-axis fallback. End on release or binding loss. Preserve separate burst cost and recovery. |
| EnergyScreech | [EnergyScreech.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/EnergyScreech.java) | `energyscreech` (spirit/active) | SpiritChannels. Exclude Sap and duplicate starts, require a clear protected route, validate held input and use confirmed outcomes for experience transfers. |
| EnergyTransfer | [EnergyTransfer.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/EnergyTransfer.java) | `energytransfer` (lightspirit/active) | EnergyTransfer. Recheck the visible recipient, capacity and transfer after callbacks. Pay on a useful release. |
| EnergyVeil | [EnergyVeil.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/passive/EnergyVeil.java) | `energyveil` (spirit/passive) | CombatPassives. Floor the configured experience multiplier. Spigot exposes no reward origin on PlayerExpChangeEvent, so source filtering differs. |
| Enlightenment | [Enlightenment.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/Enlightenment.java) | `enlightenment` (lightspirit/active) | LightBlessings. Share the preparation cap and select up to eight visible Spirit players at release. Apply owned effects and guarded field contacts using PSH settings. |
| EphemeralBody | [EphemeralBody.java](../src/main/java/com/projectsevenhavens/spirit/ability/lightspirit/passive/EphemeralBody.java) | `ephemeralbody` (lightspirit/passive) | CombatPassives. Apply the Light fall and magic reductions with live passive gates. Resolve overlapping fall reductions once. |
| EtherealBody | [EtherealBody.java](../src/main/java/com/projectsevenhavens/spirit/ability/darkspirit/passive/EtherealBody.java) | `etherealbody` (darkspirit/passive) | CombatPassives. Apply Dark fall and ordinary melee reductions with live passive gates. Exclude ability hits from ordinary melee. |
| Exchange | [Exchange.java](../src/main/java/com/projectsevenhavens/spirit/ability/primal/Exchange.java) | `exchange` (primal/active) | SpiritExchange. Capture world, storage and offhand and validate both participants before payment. Retain PSH neutral eligibility and the existing Primal configuration. |
| Extraction | [Extraction.java](../src/main/java/com/projectsevenhavens/earthbending/metal/Extraction.java) | `extraction` (metal/active) | Extraction. Loaded ore or golem aim, recheck source at payment and protect in-flight receipts. Retain PSH journal, staff recovery and reward distribution. |
| FastSwim | [FastSwim.java](../src/main/java/com/projectsevenhavens/waterbending/passive/FastSwim.java) | `fastswim` (water/passive) | WaterPassives. Validate final event-adjusted swim routes. A bound Torrent or OctopusForm alone leaves swimming available. Respect a live channel or WaterArms overlay. |
| FerroControl | [FerroControl.java](../src/main/java/com/projectsevenhavens/earthbending/passive/FerroControl.java) | `ferrocontrol` (metal/passive) | FerroControl. Keep timed sneak interaction with paired iron doors and trapdoors. |
| FireBlast | [FireBlast.java](../src/main/java/com/projectsevenhavens/firebending/FireBlast.java), [FireBlastCharged.java](../src/main/java/com/projectsevenhavens/firebending/FireBlastCharged.java) | `fireblast` (fire/active) | FireBlast. Sweep the opening offset and tick movement. Protect push and charged impact, and share capacity with the charged helper. Retain the PSH blast and terrain settings. Retire plugin TNT after detonation or on shutdown. |
| FireBreath | [FireBreath.java](../src/main/java/com/projectsevenhavens/firebending/FireBreath.java) | `firebreath` (fire/active) | FireBreaths. Hold off-slot, reserve foreign gestures and retire on release. Recheck targets after damage. Thaw only owned temporary ice. |
| FireBurst | [FireBurst.java](../src/main/java/com/projectsevenhavens/firebending/FireBurst.java) | `fireburst` (fire/active) | FireBurst. Allow slot changes during preparation. Require matching selection for launch. Charge once. Child rays inherit the parent damage without a second Blue Fire multiplier. |
| FireJet | [FireJet.java](../src/main/java/com/projectsevenhavens/firebending/FireJet.java) | `firejet` (fire/active) | FirePropulsion. Repeated punch preserves flight. Validate initial and adjusted velocity before charging. Ski and combo-only carrier share occupancy. Preserve timing settings. |
| FireKick | [FireKick.java](../src/main/java/com/projectsevenhavens/firebending/combo/FireKick.java) | `firekick` (fire/combo) | FireRibbon. Bounded shared stream count, loaded sweep, tick windup, per-instance hit tracking and recovery on accepted start. |
| FireManipulation | [FireManipulation.java](../src/main/java/com/projectsevenhavens/firebending/FireManipulation.java) | `firemanipulation` (fire/active) | FireManipulation. Draw and gather reserve other input. Release stops preparation or locks stream direction. A change to another slot cancels preparation. |
| FireShield | [FireShield.java](../src/main/java/com/projectsevenhavens/firebending/FireShield.java) | `fireshield` (fire/active) | FireShield. Sphere ends on release. Disc persists. Reserve other standalone casts while keeping shield combos usable. Consume the shield on accepted combo replacement. Retain owner duration and recovery. |
| FireShots | [FireShots.java](../src/main/java/com/projectsevenhavens/firebending/FireShots.java) | `fireshots` (fire/active) | FireBolts. One preparation per caster. Dismissing unfired ammo starts recovery once. Launched shots continue steering and check visible contacts. |
| FireSki | [FireSki.java](../src/main/java/com/projectsevenhavens/firebending/FireSki.java) | `fireski` (fire/active) | FirePropulsion. Hidden airborne sneak-punch branch keeps clearance, direction, ignition and recovery. Canceled start or movement does not start a second jet. |
| FireSpin | [FireSpin.java](../src/main/java/com/projectsevenhavens/firebending/combo/FireSpin.java) | `firespin` (fire/combo) | FireRibbon. Resolve the release combo while the disc is present, then replace it on acceptance. Begin recovery at admission. Check shield and final motion. Share the cap with Kick. |
| FireWheel | [FireWheel.java](../src/main/java/com/projectsevenhavens/firebending/combo/FireWheel.java) | `firewheel` (fire/combo) | FireWheel. Single heading per owner with bounded steering and impact memory. Reject vertical starts, recheck damage callbacks and recover on close. |
| Flight | [FlightMultiAbility.java](../src/main/java/com/projectsevenhavens/airbending/flight/FlightMultiAbility.java) | `flight` (flight/multi) | AirFlight and BendingModes. Install the four-slot overlay before payment. Carry uses right-click in air or on a block. Check mode access, passenger consent and sneak exit. Retry a vetoed dismount only for the original pair. |
| Float | [Float.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/Float.java) | `float` (spirit/active) | SpiritMobility. Keep the original bind, game-tick duration and owned levitation effect. Release only this provider on exit. |
| Float2 | [Float2.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/Float2.java) | `float2` (spirit/active) | SpiritMobility. Punch toggles flight, sneak cancels. Renew a short levitation pulse until expiry and let the last pulse lapse. |
| FrostBreath | [FrostBreath.java](../src/main/java/com/projectsevenhavens/waterbending/ice/FrostBreath.java) | `frostbreath` (ice/active) | FrostBreath. Hold reserves foreign input until release, timeout or world departure. A player receives a bounded frost vignette below the native damage threshold. Eligible mobs can still receive slow and configured damage. |
| GracefulDescent | [GracefulDescent.java](../src/main/java/com/projectsevenhavens/airbending/passive/GracefulDescent.java) | `gracefuldescent` (air/passive) | AirPassives.graceful. Retain event-time fall cancellation with shared fall handling. |
| HealingWaters | [HealingWaters.java](../src/main/java/com/projectsevenhavens/waterbending/healing/HealingWaters.java) | `healingwaters` (healing/active) | WaterHealing. Check a preferred or nearby eligible visible supply. Finite sources pay for two cells on the first pull. A reusable or portable draw waits for arrival and charge. Maintain the starting slot until charged and recheck recipients. |
| HeatControl | [HeatControl.java](../src/main/java/com/projectsevenhavens/firebending/HeatControl.java) | `heatcontrol` (fire/active) | HeatControl. One terrain activation for thaw or solidification. Cooking adds the configured per-item charge. Restore owned, unchanged lava layers. |
| HighJump | [HighJump.java](../src/main/java/com/projectsevenhavens/chiblocking/HighJump.java) | `highjump` (chi/active) | HighJump.launch. Ground jump, horizontal lunge or evade, then one airborne sneak after four ticks. Check the redirected trajectory before paying. Keep PSH costs and optional shared recovery. |
| HuntStance | [HuntStance.java](../src/main/java/com/projectsevenhavens/spirit/ability/dark/HuntStance.java) | `huntstance` (darkspirit/active) | DarkStances. Transient physical modifiers and stamina multipliers end on replacement, invalid bind or world exit. Keep the old stance on veto. |
| HydroSink | [HydroSink.java](../src/main/java/com/projectsevenhavens/waterbending/passive/HydroSink.java) | `hydrosink` (water/passive) | WaterPassives. Preserve local air and ice checks and owned soft landings. |
| IceBlast | [IceBlast.java](../src/main/java/com/projectsevenhavens/waterbending/ice/IceBlast.java) | `iceblast` (ice/active) | IceBlast. Validate source and slot until lift. Fire and steer toward the eye ray, visible opponent or targeted block center from the actual offset position. Keep the single, attached shard. |
| IceBullet | [IceBullet.java](../src/main/java/com/projectsevenhavens/waterbending/combo/IceBullet.java) | `icebullet` (ice/combo) | IceConstruction and IceProjectiles. Spend a finite source at first pull and wait for drying. Validate the cavern before spending a reusable or portable source. Form the shell in stages. Alternate attack and use. Launched pellets survive the end of preparation. |
| IceSpike | [IceSpikeBlast.java](../src/main/java/com/projectsevenhavens/waterbending/ice/IceSpikeBlast.java), [IceSpikePillar.java](../src/main/java/com/projectsevenhavens/waterbending/ice/IceSpikePillar.java), [IceSpikePillarField.java](../src/main/java/com/projectsevenhavens/waterbending/ice/IceSpikePillarField.java) | `icespike` (ice/active) | IceSpike. Three physical units per finite blast. Punch can steer a prior blast before releasing a preparation. Steering owned shots is free. Taking an enemy shot requires payment. The victim owns slow recovery. Keep the fallback field and one charge per pillar group. |
| IceWave | [IceWave.java](../src/main/java/com/projectsevenhavens/waterbending/combo/IceWave.java), [WaterSpoutWave.java](../src/main/java/com/projectsevenhavens/waterbending/WaterSpoutWave.java) | `icewave` (ice/combo) | IceWave. Attach to moving ride or reserve only the current paid shrinking wave for up to 40 ticks. Pay on attachment. Check ride and enclosure ownership. |
| Illumination | [Illumination.java](../src/main/java/com/projectsevenhavens/firebending/Illumination.java) | `illumination` (fire/active) | FireVision. Retain opt-in lamp, protected relocation and existing passive exclusions. Uses PSH temporary light and hand particles. |
| Immobilize | [Immobilize.java](../src/main/java/com/projectsevenhavens/chiblocking/combo/Immobilize.java) | `immobilize` (chi/combo) | ChiMelee. Restrain the final melee victim synchronously and charge only when a hold is acquired. A gesture alternative uses the closest eligible aimed center. |
| Infest | [Infest.java](../src/main/java/com/projectsevenhavens/spirit/ability/dark/combo/Infest.java) | `infest` (darkspirit/combo) | SpiritFields. Existing recipe applies rolled Dark buffs and monster resistance to bounded visible contacts. Use server displays and honor area checks during cleanup. |
| Intoxicate | [Intoxicate.java](../src/main/java/com/projectsevenhavens/spirit/ability/dark/Intoxicate.java) | `intoxicate` (darkspirit/active) | Intoxicate. Hold on the original bind, pay activation on first contact and health per hit with a two-health floor. Strip benefits, apply ailments and waive recovery on a miss. |
| JetBlast | [JetBlast.java](../src/main/java/com/projectsevenhavens/firebending/combo/JetBlast.java) | `jetblast` (fire/combo) | FirePropulsion. Verify and pay for a carrier upgrade once. Wake follows accepted propulsion and remains visual. |
| JetBlaze | [JetBlaze.java](../src/main/java/com/projectsevenhavens/firebending/combo/JetBlaze.java) | `jetblaze` (fire/combo) | FirePropulsion. Validate carrier, velocity, target visibility and shield checks. Ten-tick hit memory and attributed ignition after damage. |
| LavaFlow | [LavaFlow.java](../src/main/java/com/projectsevenhavens/earthbending/lava/LavaFlow.java) | `lavaflow` (lava/active) | LavaFlow. Reserve the held radial phase and recover on release. Check exposed terrain, attribute heat to the caster and restore cooling cells in stages. Keep the separate punch branch. |
| LavaSurge | [LavaSurge.java](../src/main/java/com/projectsevenhavens/earthbending/lava/LavaSurge.java) | — | Legacy hidden controller with no stock initial cast. Preserve existing launch entry point. Native MagmaSurge is a distinct, unshipped move. |
| LavaSurgeWall | [LavaSurgeWall.java](../src/main/java/com/projectsevenhavens/earthbending/lava/LavaSurgeWall.java) | — | Legacy hidden wall helper. Preserve formation and passive protection for externally started walls. No new bind. |
| LavaSurgeWave | [LavaSurgeWave.java](../src/main/java/com/projectsevenhavens/earthbending/lava/LavaSurgeWave.java) | — | Legacy hidden child of LavaSurgeWall. Preserve existing protected terrain behavior. No registered native counterpart. |
| Levitation | [Levitation.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/combo/Levitation.java) | `levitation` (spirit/combo) | SpiritTravel. Use shared flight, guarded rise, area, time and health limits and restore prior speed. Preserve PSH secondary recovery settings. |
| LightAgility | [LightDash.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/LightDash.java), [LightSoar.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/LightSoar.java) | `lightagility` (lightspirit/active) | SpiritMobility. LightDash and LightSoar use separate recovery, guarded movement and shared exclusion. Retain Light cues and original bind checks. |
| LightBarrier | [LightBarrier.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/LightBarrier.java) | `lightbarrier` (lightspirit/active) | LightBlessings. Release on visible Spirits, recalculate companion bonuses on departure and repel hostiles. Stack eligible providers while preserving external effects. |
| LightBeam | [LightBeam.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/LightBeam.java) | `lightbeam` (lightspirit/active) | SpiritBeams. Grow and sweep the beam with terrain, Shelter, shield, SurgeWall and opposite-beam interception. Cap contact history and close owned displays. |
| LightBeamCharge | [LightBeamCharge.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/LightBeamCharge.java) | `lightbeam` (internal helper) | Hidden LightBeam preparer. Preserve free hold, deadline, ready feedback, launch on punch and original-slot cancellation. |
| LightBlast | [LightBlast.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/LightBlast.java) | — | PSH-only, disabled by default. Preserve click damage, optional steering and programmatic healing. Recheck visible contacts and close on target loss. |
| LightDome | [LightDome.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/LightDome.java) | `lightdome` (lightspirit/active) | LightProtection. Follow the caster and cleanse every five ticks. Freeze position on release, recover and fade for twelve ticks under the original bind. |
| LightForm | [LightForm.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/LightForm.java) | `lightform` (lightspirit/multi) | LightForm. Keep four clusters, six modes, fragment recovery, aimed attack and supported healing. Reflect current controls on the sidebar, validate movement and release owned buffs. Use server particles. |
| Lightning | [Lightning.java](../src/main/java/com/projectsevenhavens/firebending/lightning/Lightning.java) | `lightning` (lightning/active) | Lightning. A held charge can catch a bolt off-slot. Require the selected release to fire. Start recovery at commitment. Keep rod pulses and Spigot visuals. |
| LightShot | [LightShot.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/LightShot.java) | `lightshot` (lightspirit/active) | SpiritHealing. Sneak-punch spends health above a two-health floor. Sweep by width, intercept at terrain and shields and bless only exposed recipients. |
| LightTether | [LightTether.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/LightTether.java) | `lighttether` (lightspirit/active) | SpiritTethers. Share eligible benefits and Regeneration under tracked ownership. Retarget after elapsed windup and stop when the original bind changes. |
| Lumen | [Lumen.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/Lumen.java) | `lumen` (lightspirit/active) | SpiritVitality. Prefer real melee over speculative aim. Scale from fractional saturation and convert only benefits actually removed after a landed hit. |
| LuminousCorruption | [Lumen.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/Lumen.java) | — | Retired. Existing hotbars and presets load this slot as Lumen. For RadiantCorruption, punch twice with Lumen and tap Sneak. |
| MaliceStance | [MaliceStance.java](../src/main/java/com/projectsevenhavens/spirit/ability/dark/MaliceStance.java) | `malicestance` (darkspirit/active) | DarkStances. Deter eligible mobs every ten ticks while active. Share guarded replacement and bind cleanup with Hunt and Predator. |
| Mend | [Mend.java](../src/main/java/com/projectsevenhavens/waterbending/healing/Mend.java) | `mend` (healing/active) | WaterHealing. Held charge with original slot and accepted release. Retain configured Hunger cost, duration and self-healing. |
| MetalClips | [MetalClips.java](../src/main/java/com/projectsevenhavens/earthbending/metal/MetalClips.java) | `metalclips` (metal/active) | MetalBindings. Sweep shots, confirm contact and require enough marks for restraint. Track armor ownership, protected control and throw, exact ingot transfers and pending returns. |
| MomentumExchange | [MomentumExchange.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/MomentumExchange.java) | `momentumexchange` (spirit/active) | SpiritExchange. Aim at the first exposed recipient, validate both resulting impulses after velocity events and keep the PSH momentum limits. |
| Nightmare | [Nightmare.java](../src/main/java/com/projectsevenhavens/spirit/ability/dark/combo/Nightmare.java) | `nightmare` (darkspirit/combo) | DarkRush. Keep the four-gesture recipe and held reservation. Track up to 64 confirmed victims, release the alternating curse and recover on finish. |
| OctopusForm | [OctopusForm.java](../src/main/java/com/projectsevenhavens/waterbending/OctopusForm.java) | `octopusform` (water/active) | OctopusForm. Snapshot the source, pay at draw and reserve foreign inputs. Thaw owned footing 1,000 game ticks after exit. Preserve configured travel, rendering and portable fallback. |
| Onslaught | [Onslaught.java](../src/main/java/com/projectsevenhavens/spirit/ability/dark/Onslaught.java) | `onslaught` (darkspirit/active) | DarkRush. Sneak-punch launches along a fixed safe direction. Maintain resistance under the original bind, debuff after a confirmed hit and recover on exit. |
| Orb | [Orb.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/Orb.java) | `orb` (lightspirit/active) | SpiritOrb. Reserve the hold and check quarter-block placement, support and clearance. Planted orbs expand after warmup and attempt each recipient once. |
| Overtake | [Overtake.java](../src/main/java/com/projectsevenhavens/spirit/ability/dark/combo/Overtake.java) | `overtake` (darkspirit/combo) | Overtake. Keep the MaliceStance and DarkTether recipe. Combine upkeep for controlled mobs into a single debit. Repeated input releases control. Restore prior targets where possible. |
| Paint | [Paint.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/Paint.java), [PaintChangeColor.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/PaintChangeColor.java) | `paint` (spirit/active) | Paint. Punch marks, held sneak draws, sneak-punch clears and suppresses until release. Sample only the clicked eligible block. The palette helper is internal. |
| Pandemonium | [Pandemonium.java](../src/main/java/com/projectsevenhavens/spirit/ability/dark/combo/Pandemonium.java) | `pandemonium` (darkspirit/combo) | SpiritFields. Existing recipe creates a contracting ring. Use elapsed ticks, three-tick pulls, protected movement and per-caster and global limits. |
| Paralyze | [Paralyze.java](../src/main/java/com/projectsevenhavens/chiblocking/Paralyze.java) | `paralyze` (chi/active) | ChiMelee. Require a positive uncancelled melee hit. Check the same target on the next tick. First accepted restraint starts recovery. Release owned gravity and Chi restrictions on interruption. |
| Phase | [Phase.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/combo/Phase.java) | `phase` (spirit/combo) | SpiritTravel. Require movement into an obstruction. Check the full body through up to two columns and retain a vulnerable body. Restore shared flight, visibility and resistance. |
| PhaseChange | [PhaseChange.java](../src/main/java/com/projectsevenhavens/waterbending/ice/PhaseChange.java) | `phasechange` (ice/active) | PhaseChange. Free selection and one payment on first eligible edit of the live Freeze or Melt session. Guard owned ice, cooling limits and thaw credit. |
| PlantRegrowth | [PlantRegrowth.java](../src/main/java/com/projectsevenhavens/waterbending/plant/PlantRegrowth.java) | — | FiniteWater. Internal drain and regrowth support. Stage finite draws, paired roots, waterlogged cells and cauldrons. Retire changed layers without overwriting edits. |
| PlantTether | [PlantTether.java](../src/main/java/com/projectsevenhavens/waterbending/plant/PlantTether.java) | — | Disabled legacy helper, no active registration or matching native ID. PlantMovement and PlantProjectiles would add new moves. |
| Possess | [Possess.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/Possess.java) | `possess` (spirit/active) | Possess. Release a steerable projection from the original eye, stop at barriers and require a visible target. Keep the body vulnerable. Handle resistance, confirmed hit and early exit. |
| PossessRecoil | [PossessRecoil.java](../src/main/java/com/projectsevenhavens/spirit/utilities/PossessRecoil.java) | `possess` (internal helper) | Hidden Possess damage label. Recoil belongs to the confirmed possession sequence and has no separate activation or configuration. |
| PredatorStance | [PredatorStance.java](../src/main/java/com/projectsevenhavens/spirit/ability/dark/PredatorStance.java) | `predatorstance` (darkspirit/active) | DarkStances. Feed from eligible direct melee under cancellable food events. Share guarded stance replacement, world and original bind cleanup. |
| PrimalDarkTether | [PrimalDarkTether.java](../src/main/java/com/projectsevenhavens/spirit/ability/primal/PrimalDarkTether.java) | `primaldarktether` (primal/active) | SpiritTethers. Limit area selection to eight permitted hostile contacts. Maintain Wither under owned leases with game-tick windup and release. |
| PrimalLightTether | [PrimalLightTether.java](../src/main/java/com/projectsevenhavens/spirit/ability/primal/PrimalLightTether.java) | `primallighttether` (primal/active) | SpiritTethers. Select up to eight eligible nearby companions. Maintain Regeneration and release only the departing provider. |
| PrimalLink | [PrimalLink.java](../src/main/java/com/projectsevenhavens/spirit/ability/primal/PrimalLink.java) | `primallink` (primal/combo) | PrimalLink. Check shared recipients every five ticks and preserve the passenger combo window. Close owned tethers following successful merges. Retain the physical follow and vulnerable body. |
| PrimalLink2 | [PrimalLink2.java](../src/main/java/com/projectsevenhavens/spirit/ability/primal/PrimalLink2.java) | `primallink2` (primal/combo) | PrimalMerge. Offer a limited, exclusive ride to the exact companion. Require accepted main-hand consent and released sneak. Revoke borrowed access before dismount retries. |
| Purify | [Purify.java](../src/main/java/com/projectsevenhavens/spirit/ability/water/Purify.java) | `purify` (water/active) | SpiritWaterConversion. Share one held session with Corrupt. Lock original slot, world, player and recipient. Require eligible permanent grants and protected, safe conversions. |
| QuickStrike | [QuickStrike.java](../src/main/java/com/projectsevenhavens/chiblocking/QuickStrike.java) | `quickstrike` (chi/active) | ChiMelee. Prefer an actual hit. A missed swing can acquire a visible, eligible target under the crosshair. Keep the victim and recheck reach before the follow-up. Chi blocking requires confirmed contact. |
| RadiantCorruption | [RadiantCorruption.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/combo/RadiantCorruption.java) | `radiantcorruption` (lightspirit/combo) | SpiritFields and SpiritVitality. Keep the Lumen recipe. Apply saturation and Hunger before the damage check, then combine removed effects into Wither on success. |
| RaiseEarth | [RaiseEarth.java](../src/main/java/com/projectsevenhavens/earthbending/RaiseEarth.java), [RaiseEarthWall.java](../src/main/java/com/projectsevenhavens/earthbending/RaiseEarthWall.java) | `raiseearth` (earth/active) | EarthColumns. Pillar and wall share a bind. Target the soil under eligible grass, flowers and ferns. Check both plant halves, dry mass, headroom, riders and event-adjusted movement. Child columns share one payment. |
| RapidPunch | [RapidPunch.java](../src/main/java/com/projectsevenhavens/chiblocking/RapidPunch.java) | `rapidpunch` (chi/active) | ChiMelee. Reserve one aim or contact target and charge once. Check reach and immunity for every strike. Swing on each attempt and send a counter, separate impact and pitched sound on confirmed hits. End when contact fails. |
| Rejuvenate | [Rejuvenate.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/combo/Rejuvenate.java) | `rejuvenate` (lightspirit/combo) | SpiritFields. Keep the Alleviate recipe. Roll per recipient including self. Damage permitted Dark-only and selected monster types and regenerate others. |
| Safeguard | [Safeguard.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/Safeguard.java) | `safeguard` (lightspirit/active) | LightProtection. Maintain five effects, cleanse eight supported debuffs and recover once at expiry. Keep this cast independent of release and rebinding. |
| Sanctuary | [Sanctuary.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/combo/Sanctuary.java) | `sanctuary` (lightspirit/combo) | Sanctuary. Use the fixed expanding wave, contact budget and per-cycle push ownership. Retain the Alleviate to Shelter release and Light priority. |
| Sap | [Sap.java](../src/main/java/com/projectsevenhavens/spirit/ability/dark/Sap.java) | `sap` (darkspirit/active) | SpiritChannels. Exclude EnergyScreech, reserve before the food event and revalidate the held slot and clear route. Limit healing to actual loss. |
| Scale | [Scale.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/Scale.java) | `scale` (spirit/active) | SpiritScale and ChiContact. Punch to grow an eligible mob, sneak-punch to shrink. Prefer actual contact and require visible, permitted space before scaling. |
| SelfScale | [SelfScale.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/SelfScale.java) | `selfscale` (spirit/multi) | SelfScale and SpiritBody. Reflect the seven controls on the sidebar. Keep gradual size, Huge-only actions, guarded impact and charged EnergyRelease. Delay unsafe restoration and block attacks while trapped small. |
| Shackle | [Shackle.java](../src/main/java/com/projectsevenhavens/spirit/ability/dark/Shackle.java) | `shackle` (darkspirit/active) | Shackle. One projectile per caster, up to 256 sessions. Guard the original bind and contact, restrain horizontally, release on teleport and recover on exit. |
| Shadow | [Shadow.java](../src/main/java/com/projectsevenhavens/spirit/ability/dark/Shadow.java) | `shadow` (darkspirit/active) | SpiritTravel. Held cloak uses timed buffs. A real release can blink on a short tap. Interruptions and expiry release cleanly without a forced teleport. |
| Shelter | [Shelter.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/Shelter.java) | `shelter` (lightspirit/active) | Shelter. Sneak protects self. Punch selects and retargets allies on a distinct recovery. Resolve immediate contacts before effects, including beams between collision sweeps. |
| Shockwave | [Shockwave.java](../src/main/java/com/projectsevenhavens/earthbending/Shockwave.java), [Ripple.java](../src/main/java/com/projectsevenhavens/earthbending/Ripple.java) | `shockwave` (earth/active) | Shockwave. Resolve charged cone, release or one landing. A sampled transition covers a fall with no damage event. Ripple checks contacts under the same activation. Physical terrain is optional. |
| SinisterAura | [SinisterAura.java](../src/main/java/com/projectsevenhavens/spirit/ability/darkspirit/passive/SinisterAura.java) | `sinisteraura` (darkspirit/passive) | SpiritReactions. Trigger on confirmed damage subject to the live passive gate and per-proc timer. Use a bounded trail, closest permitted contact and checked debuffs. |
| Skyrocket | [Skyrocket.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/combo/Skyrocket.java) | `skyrocket` (spirit/combo) | Skyrocket. Preserve the Agility2 recipe, delay dive beyond launch, validate redirected impulses and protect landing. Restore owned impact terrain only. |
| Smokescreen | [Smokescreen.java](../src/main/java/com/projectsevenhavens/chiblocking/Smokescreen.java) | — | PSH only. BendingStore retires this ID. Keep the snowball and blindness, retire stale shots and convert seconds to effect ticks. |
| SpiritBlast | [SpiritBlast.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/SpiritBlast.java) | — | PSH-only hidden legacy volley with stock defaults inactive. Count accepted shots, retain redirection and recover once on cap, expiry or final close. |
| SpiritStruck | [SpiritStruck.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/SpiritStruck.java) | `spiritstruck` (spirit/active) | SpiritStruck. Require a real reachable punch. Track that recipient through knockback along a clear path, commit once and release the restraint on interruption or expiry. |
| SpiritTether | [SpiritTether.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/SpiritTether.java) | `spirittether` (spirit/active) | SpiritTethers. Allow helpful links with teammates or PvP disabled. Gate mirrored harm independently. Use committed PSH health changes and best-effort Bukkit observations. |
| SpiritualBody | [SpiritualBody.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/passive/SpiritualBody.java) | `spiritualbody` (spirit/passive) | CombatPassives. Gate the Spirit fall reduction on passive access and choose the strongest eligible reduction once. |
| Strike | [Strike.java](../src/main/java/com/projectsevenhavens/spirit/ability/dark/Strike.java) | `strike` (darkspirit/active) | Strike. Steer for up to 60 ticks, commit on catch and pursue for up to 35 ticks with safe velocity. Reward contact only and cancel on slot change. |
| Suffocate | [Suffocate.java](../src/main/java/com/projectsevenhavens/airbending/Suffocate.java) | `suffocate` (air/active) | Suffocate. Enforce selection, channel interruption, concurrent cap and aim checks. PSH pulse and targeting settings retained. |
| Surge | [SurgeWall.java](../src/main/java/com/projectsevenhavens/waterbending/SurgeWall.java), [SurgeWave.java](../src/main/java/com/projectsevenhavens/waterbending/SurgeWave.java) | `surge` (water/active) | WaterSurge. Punch selects wall, sneak selects wave. Repeat sneak can request freezing. Preserve separate recovery. A frozen remnant cannot claim a fresh selection. |
| Swap | [Swap.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/Swap.java) | `swap` (spirit/active) | SpiritProjectiles. Punch fires once. Sneak-punch supports up to three portals six ticks apart within 100 ticks. Validate both destinations and roll back interrupted exchanges. |
| SwiftKick | [SwiftKick.java](../src/main/java/com/projectsevenhavens/chiblocking/SwiftKick.java) | `swiftkick` (chi/active) | ChiMelee. Use airborne melee contact or a valid aimed target. Resolve once with protected knockback and the configured Chi block chance. |
| Tornado | [Tornado.java](../src/main/java/com/projectsevenhavens/airbending/Tornado.java) | `tornado` (air/active) | AirCyclones. One held funnel with off-slot steering and tick duration. Retain PSH flight ownership and spin. |
| Torrent | [Torrent.java](../src/main/java/com/projectsevenhavens/waterbending/Torrent.java), [TorrentWave.java](../src/main/java/com/projectsevenhavens/waterbending/TorrentWave.java) | `torrent` (water/active) | WaterRings. Punch selects, holding sneak draws 16 physical plant cells or an eligible alternative. Release a formed arc once. Launched waves and frozen aftermath release input. Keep PSH travel and angles. |
| Tremorsense | [Tremorsense.java](../src/main/java/com/projectsevenhavens/earthbending/Tremorsense.java) | `terrasense` (functional earth/passive alias) | SeismicSense. Keep PSH glow and toggle. Private cues include eligible movement, falls and accepted edits. Blind observers can also sense active earth effects. Respect visibility, protection, range and particle limits. |
| TrueConnections | [TrueConnections.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/combo/TrueConnections.java) | `trueconnections` (spirit/combo) | SpiritTethers. Light and Dark may have different casters but require a shared live non-Primal recipient. Renew borrowed access by source and mask. Browsing grants nothing. |
| Twister | [Twister.java](../src/main/java/com/projectsevenhavens/airbending/combo/Twister.java) | `twister` (air/combo) | AirCyclones. Accepted tall Twister consumes Tornado, checks exposed slices and final lift. Stock and saved PSH finish gestures work. No new low variant. |
| Vanish | [Vanish.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/Vanish.java) | `vanish` (spirit/active) | SpiritTravel. Free preparation, paid release, pinned original slot and time-limited visibility. Interruptions leave no delayed blink or stale concealment. |
| Vortex | [Vortex.java](../src/main/java/com/projectsevenhavens/spirit/ability/spirit/Vortex.java) | `vortex` (spirit/active) | SpiritProjectiles. One stationary well per caster, bounded pull and guarded projectile ownership. Include the last tick and recover when the well closes. |
| WallOfFire | [WallOfFire.java](../src/main/java/com/projectsevenhavens/firebending/WallOfFire.java) | `walloffire` (fire/active) | FireWalls.wall. Bounded loaded wall, independent damage and display cadence, guarded stop motion and one recovery. Moving FireWave is outside the shipped set. |
| WallRun | [WallRun.java](../src/main/java/com/projectsevenhavens/ability/passive/WallRun.java) | `wallrun` (chi/passive) | WallRun.punch. Deliberately global and unbound. Respect sprint, wall, loaded route and permissions. Start recovery with sustained motion. One swing and its matching melee callback count as a single punch. |
| WarriorStance | [WarriorStance.java](../src/main/java/com/projectsevenhavens/chiblocking/WarriorStance.java) | `warriorstance` (chi/active) | ChiStances. Scope both damage multipliers to the active stance and original world. Preserve configured potion strengths and duration. |
| WaterArms | [WaterArms.java](../src/main/java/com/projectsevenhavens/waterbending/multiabilities/WaterArms.java) | `waterarms` (water/multi) | WaterArms. Validate both source gestures and the full draw before gathering. Confirm the overlay before billing. Keep independent hand controls and Cling anchors. Dismiss with two crouched punches or use Ending. Spending both hands returns the hotbar and starts recovery without deleting launched shots. |
| WaterArmsFreeze | [WaterArmsFreeze.java](../src/main/java/com/projectsevenhavens/waterbending/multiabilities/WaterArmsFreeze.java) | `waterarms` (internal helper) | WaterArms.Shot. Commit a free hand only after accepted start. Sweep along launch direction, recheck immunity, contacts and confirmed damage before Slowness. Finish last projectile. |
| WaterArmsSpear | [WaterArmsSpear.java](../src/main/java/com/projectsevenhavens/waterbending/multiabilities/WaterArmsSpear.java) | `waterarms` (multi/Spear) | WaterArms.Shot. Commit an arm once, recheck nearest visible target after damage. Preserve configured terrain spear and retire only owned layers. Keep the final shot alive. |
| WaterArmsWhip | [WaterArmsWhip.java](../src/main/java/com/projectsevenhavens/waterbending/multiabilities/WaterArmsWhip.java) | `waterarms` (internal helper) | WaterArms.WaterWhip. Commit each accepted launch once, track hits and held target per hand, throw on first sneak-punch in Grab. Check Grapple anchors and supporting terrain each tick. |
| WaterBubble | [WaterBubble.java](../src/main/java/com/projectsevenhavens/waterbending/WaterBubble.java) | `waterbubble` (water/active) | WaterBubble. Keep shrink and expiry with the original instance. A closing bubble cannot hold a replacement open. Guard protected air cells and end the hold on binding edits. |
| WaterManipulation | [WaterManipulation.java](../src/main/java/com/projectsevenhavens/waterbending/WaterManipulation.java) | `watermanipulation` (water/active) | WaterManipulation. Sneak selects or recalls a validated source, including during recovery. Punch steers all eligible moving streams and can release one ready selection. A free hand can select terrain on an idle punch. Hostile takeover requires a paid, visible target. Keep the reusable source, shot layers and portable return separate. |
| WaterSpout | [WaterSpout.java](../src/main/java/com/projectsevenhavens/waterbending/WaterSpout.java), [WaterSpoutWave.java](../src/main/java/com/projectsevenhavens/waterbending/WaterSpoutWave.java) | `waterspout` (water/active) | WaterSpout. Preserve wave-first selection, held charge, accepted release, column, hop and ride. Protect hop motion, origin, volume and all original bindings. |
| Wish | [Wish.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/Wish.java) | `wish` (lightspirit/active) | SpiritWishes. Wait through the charge boundary. Spend and begin recovery on release. Pin visuals to the release point and follow the caster for the delayed reward and health-deficit shield. |
| Wish2 | [Wish2.java](../src/main/java/com/projectsevenhavens/spirit/ability/light/Wish2.java) | `wish2` (lightspirit/active) | SpiritWishes. Preserve distinct charge timing. Pay and start recovery on release. Heal through Bukkit before buffs and fractional shield. The delayed effect survives rebinds. |
| WishfulThinking | [WishfulThinking.java](../src/main/java/com/projectsevenhavens/spirit/ability/lightspirit/passive/WishfulThinking.java) | `wishfulthinking` (lightspirit/passive) | SpiritReactions. On confirmed loss, recheck the passive and world before regeneration. Preserve the configurable proc interval and avoid duplicate pending rewards. |

### Wave 62: WaterSpout column support

- Maintained AvatarWilds NeoForge working Java at base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; WaterSpout.java:345–356,373–393,418–456,550–576 SHA-256 accfeed354711695af47f7499091069c1aaef16e47a6e5644cbe1dc25ac0359d; exact waterspout active catalog row ability_catalog.json:335 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c.
- The existing vertical column probes loaded, permitted terrain consistently and ignores only its own currently exposed water. It revalidates support when the old base is cleared. Wave-first routing and wave motion remain unchanged.
- Existing vertical WaterSpout column support probe, anchoring and terrain bounds only; does not change wave-first order, WaterSpoutWave, IceWave, finite source amount, config, flight/control, or global TempBlock cleanup/reuse. No tests, builds, deploy, local source/server.

### Wave 63: AirStream carry targets and movement

- Preserves legacy velocity callers. AirStream checks the final approved target and a nonzero impulse before applying it, then clears fall distance only for living entities it moved.
- Uses existing PSH region, player PvP and scoreboard protections instead of porting native relationship/encounter/control providers. Leaves capture geometry, recast/activation, aim, first-capture timer/config, sustain, recovery and origin progression unchanged. Existing callers and void velocity API are unchanged. No build/test/release or source host writes.

### Wave 64: EarthArmor formation path

- The moving frame checks both cells at half-block intervals and suppresses painting when a frame overlaps the caster.
- Intermediate formation cells are sampled ≤.5 blocks but only the final eligible pair per server tick receives PSH TempBlock leases; native temporarily paints each substep. Native includes the Survival caster in non-final paint collisions (null candidate exclusion). This Bukkit adaptation instead keeps partial-fit positions progressing while suppressing/reverting both frame blocks if either overlaps the caster; bystanders still block non-final frames, and exact eye+feet fit places no terrain. Uses Bukkit bounds rather than disguise resolution, and retains PSH’s stricter liquid/tile and temporary-layer restrictions, source borrow/reversion, equipment, shield, wall, timing, tuning and bindings. No tests/build/deployment/remote writes.

### Wave 65: Catapult terrain shift

- Verify exact terrain snapshots and owned temporary placements, with reverse rollback on partial failure.
- Retains PSH’s immediate existing terrain-shift timing, configured TempBlock duration, detached cleanup semantics, existing entity/launch motion, charge stage, binding, stamina, cooldown, geometry and protection. Native post-launch retry up to eight ticks and full native control/lease event lifecycle are not ported. No builds/tests/releases/server or remote writes.

### Wave 66: FireWheel footing and world boundaries

- Require loaded, in-height dry clearance over solid non-container support, and stop on caster world change.
- Keeps Bukkit passability and collision checks, older PSH combo migration, tuning, formation curve/steering/range, damage and fire timing, protections/defenses, start/recovery behavior. Engine-specific collision, disguise support and native actor exclusivity not ported. No tests/builds/releases/server or remote writes.

### Wave 67: Immobilize hold lifecycle

- Apply chi blocking after taking the restraint, keep the target tied to the original cast, and start cooldown on release.
- Retains existing PSH combo steps/selection, range, clamp/units, FootRestraint motion, ChiPassive timer/ownership, stamina activation path and PvP/region policy. Does not port maintained disguise/ChiContact geometry, NPC control-resistance registry, or shared hold limits; no changes to Paralyze or QuickStrike. No tests/builds/releases/server or remote writes.

### Wave 68: QuickStrike contact and cooldown

- Preserve the accepted original target and apply cooldown on release even after a miss.
- Retains existing QuickStrike input/vanilla-hit replacement, stamina activation, damage, chance, duration, permissions, range, cooldown setting and existing PSH health+absorption hit confirmation. Maintained cast accounting, NPC gesture/disguise contact and shared event damage confirmation are not ported. No tests/builds/releases/server or remote writes.

### Wave 69: FireBurst charge input and launch

- Use the accepted release for sphere and a held charged punch for cone. Tie launch to original-world loaded dry terrain.
- Preserves existing PSH selected bind, charge units/settings, stamina/cooldown, cone/sphere angles, child FireBlast mechanics and particle timing. Does not port native detached ray registry, shared contacts, heat/fire ownership, or global active cap. Source-only: no tests/builds/releases/server/remote writes.

### Wave 70: WallOfFire live footprint

- Use the same loaded, permitted and unshielded footprint for visuals and damage, revalidating contact.
- Retains PSH wall geometry, angle, timings, duration, cooldown, stamina, damage and ignition settings, and existing air/fire shield APIs. Bukkit ray tracing plus loaded point sampling adapts native collision sweep; native radius shape, disguise targets, NPC and source recovery lane remain unported. The generic PSH collision registration is unchanged. No builds/tests/releases/server or remote writes.

### Wave 71: EarthTunnel confirmed excavation

- Count actual block changes and grant Burst momentum/recovery only when a planned cell was removed.
- Preserves PSH ore/ignored blocks, PvP/region checks, local terrain restore and optional natural drops, stamina activation and Burst costs, charging, existing 2×2 geometry, cooldown setting, 24-tick boost, cover handling and targeting. Does not port maintained terrain journal, aimed source scan or payment lane internals. No tests/builds/releases/server or remote writes.

### Wave 72: WaterSpout wave accepted-release ownership

- Maintained AvatarWilds NeoForge working tree; HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/WaterSpout.java lines 118–129,291–303,468–495 SHA-256 accfeed354711695af47f7499091069c1aaef16e47a6e5644cbe1dc25ac0359d; src/main/java/com/avatarwilds/bending/BendingBinds.java lines 249 SHA-256 ef7cc802453b527726c151184886a9d0b90d7dab083413b10595757c8688351d; src/main/resources/data/avatarwilds/ability_catalog.json lines 335 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Route launch through the accepted Sneak-up event, preserve wave-first and existing IceWave SHRINK augmentation, and do not start an unpaid draw after lost crouch.
- Existing wave-first click, owning hotbar bind regardless current slot, column/hop flight, existing IceWave selection/window and cooldown, finite 12-unit draw, wave damage/physics, ring/trail cleanup and PSH tuning remain. The native detached multi-lease/preview service and extra augment binds are not ported. Native uses a full look vector; PSH adapts the horizontal look to avoid collapsing the ring near vertical look. Unobserved posture loss cancels rather than implicitly launching. No tests/builds/releases/server or remote writes.

### Wave 73: WaterSpout ride motion and trail ownership

- Maintained AvatarWilds NeoForge working tree; HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/WaterSpout.java lines 344–352,519–548,564–574 SHA-256 accfeed354711695af47f7499091069c1aaef16e47a6e5644cbe1dc25ac0359d; src/main/java/com/avatarwilds/bending/BendingMotion.java lines 53–84 SHA-256 35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20; src/main/resources/data/avatarwilds/ability_catalog.json lines 335 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Require accepted nonzero same-player movement before fall reset or wake terrain, revalidate edited velocity and loaded permitted path, and use only already-loaded trail blocks.
- Existing PSH wave-first, accepted release and IceWave attachment, column/hop, finite volume, stamina, fall behavior outside owned applied movement, particle/damage tuning and existing boundary/ray geometry remain. Reuses the existing Bukkit velocity adapter and refuses cancelled, foreign-retargeted or blocked impulses before fall reset/terrain. Preserves PSH's differently centered footprint and configurable water/ice lease expiry; follows the existing three-block configured cap only in placement, not unrelated IceWave damage. Native separate CAST/MOVE permissions use PSH’s existing local region hook instead; shared lease/journal and NPC modes remain unsupported. No tests/builds/releases/server or remote writes.

### Wave 74: WaterBubble live displacement ownership

- Maintained AvatarWilds NeoForge working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/WaterBubble.java lines 183–205,221–228 SHA-256 1db8a7c24ac437201bea5b2414871ea26c13dc8100a1db7bf3d34635ae2cc481; src/main/java/com/avatarwilds/bending/TemporaryTerrain.java lines 69–74,87–109,241–254 SHA-256 0f8f1f86c55f03a0da91ed6ff9a7bc0fba67d177676cef2ab8173ae0b3a9283f; src/main/resources/data/avatarwilds/ability_catalog.json lines 329 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Recognize only exposed active displacement, drop stale tracking, and leave external edits in place when retiring a lone manual layer; retain existing restoration for shared or timed layers.
- Only WaterBubble opts into the two new TempBlock observations; existing shared revert API and callers remain unchanged. A lone unscheduled no-callback unattached bubble layer can forget an external state edit without reapplying or dropping the old state. Ordinary attached, stacked or unloaded cleanup still uses PSH’s existing restore path, not the maintained detached multi-lease, journal, or deferred chunk recovery. Existing single pocket, stamina timing, waterlogged behavior, permission and binding checks unchanged. No tests/builds, releases, server, or remote changes.

### Wave 75: Blaze verified step propagation

- Maintained AvatarWilds NeoForge working files at base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/Blaze.java lines 23,53–56,142–177 SHA-256 23558c45b46017a8f1f085a3f6274adf92bf31e8aa42cd3665b555b776e95923; src/main/java/com/avatarwilds/bending/GroundFire.java lines 35,49–63 SHA-256 3ba8e2601be69599e66af863cb980e4f2837693fd4bea1b9bdb3b1419d807b01; src/main/resources/data/avatarwilds/ability_catalog.json lines 43 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Use the same loaded, protected-aware terrain probe at branch preflight and during propagation. A branch advances only across an existing or successfully installed flame.
- Preserves current fan/ring binds, lanes, timings, range/arc tuning, Blue Fire appearance, local ignition and PlantRegrowth/fire-grief policy, including checking permissions on any plant companion before use. Native payment on first eligible spread, game-tick window, NPC modes and journal-managed fire ownership are not ported. Source comparisons only; no tests/builds, live server, release, or remote writes.

### Wave 76: FireShots bind-owned volley

- Maintained AvatarWilds NeoForge working files at base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/FireBolts.java lines 37–57,146–200,370–375,392–413 SHA-256 a6ff84fae400e1dae27e1a56b763ac32f5bdd7381ffda215b166b2442e2accc4; src/main/java/com/avatarwilds/bending/BendingBinds.java lines 150–161 SHA-256 ef7cc802453b527726c151184886a9d0b90d7dab083413b10595757c8688351d; src/main/resources/data/avatarwilds/ability_catalog.json lines 138 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Preserve preparation across duplicate FireShots bindings, check the preparation deadline at input and tick, and keep launched bolts steering within the original world and native total lifetime.
- Keeps existing binds/hand switching, stamina/cooldown, configured preparation duration and amount/range/damage, and permits already-launched bolts to track the caster when selecting another ability. Ticking uses the existing PSH server tick clock, and the native 2400-tick maximum is a separate absolute outer bound, not a change to shorter configured preparation windows. Native shared projectile contacts, multipart hitboxes, batching and NPC modes remain unported. No tests/builds/deployment/server/release/remote writes.

### Wave 77: Tornado caster funnel movement

- Maintained AvatarWilds NeoForge working files at base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/AirCyclones.java lines 139–171,180–187 SHA-256 265769539c6ae06bda1c8d1f7f7b01a77a566b5bee901525888810dfe4df10d9; src/main/java/com/avatarwilds/bending/AirAttackSource.java lines 219–223 SHA-256 5af6bbd71aa9dc797a5cd40ad8ca1ae529daeb30c30dbcc08d90957204aa731d; src/main/java/com/avatarwilds/bending/BendingMotion.java lines 30–46,53–76 SHA-256 35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20; src/main/resources/data/avatarwilds/ability_catalog.json lines 309 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Retain core lift and apply the existing spin to the caster inside the outer funnel. Require accepted same-caster movement along a loaded, permitted path before resetting fall distance.
- Self-motion only. Preserves existing timing, growth, caster and enemy configuration, normal controls, general flight lease, and other-target effects. The local swept eye buffer conservatively uses Bukkit block bounding boxes rather than NeoForge collider parts; the existing PSH region hook substitutes for native separate CAST/MOVE and entry checks. Native duplicate/selected-input reservation, caster aim/terrain scan and NPC handling are not part of this wave. No builds/tests/deploy/releases/server or remote writes.

### Wave 78: EarthSmash permitted knock-up and impact

- Maintained AvatarWilds NeoForge working files at base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/EarthSmash.java lines 308–339,609–625 SHA-256 cdb6697173b0793768addd19dc3b7c10dcdec9c9010f2f15e9c28c0940e82332; src/main/java/com/avatarwilds/bending/BendingMotion.java lines 30–46,86–95 SHA-256 35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20; src/main/java/com/avatarwilds/bending/ProjectileSweep.java lines 15–19 SHA-256 f7bf3a2708a4e11ebc60c7de0d5333e63904fc703355729abf7f76be22acbde2; src/main/java/com/avatarwilds/bending/BendingTargets.java lines 25–45 SHA-256 9843cc9b5d6c40748881d5a91669c6a9139a2b0ac68033fe0fd70d5066959251; src/main/resources/data/avatarwilds/ability_catalog.json lines 98 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Sample original-world loaded and permitted displacement for the initial lift and damage-confirmed knockback, before and after the existing velocity event; retain damage and riding behavior.
- Only initial lift and already damage-confirmed shot knockback use this guarded path. Ordinary controls, hit selection/damage, hit-once ordering, riding, terrain/block handling, stamina, cooldown and tuning remain. Uses existing Bukkit region hook and border/height checks instead of NeoForge separate CAST/MOVE/entry nodes. Native modeled hitboxes/control immunity, boulder clash prioritization, and journal/leases are not ported here. No tests/builds/release/server or remote writes.

### Wave 79: JetBlaze wake after accepted propulsion

- Maintained AvatarWilds NeoForge working files at base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/FirePropulsion.java lines 101–159,279–307 SHA-256 6f64d14d95921e182eccdd927970c854ecb5c7c4025272904d5ba7d8cf22bc4a; src/main/java/com/avatarwilds/bending/BendingCombos.java lines 75–76 SHA-256 9a4b666d9fc518a1a13b9aeb52189e246f355c5b49e0fd06685969480278e0b2; src/main/resources/data/avatarwilds/ability_catalog.json lines 187 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Dispatch the owned wake only after the carrier applies eligible same-caster boosted movement and revalidates the final event path. Preserve ordinary FireJet and JetBlast launches.
- Existing JetBlaze wake visuals, damage/friendly/region/shield filters, ten-tick hit pacing, handoff from existing FireJet, and configured boost/cooldown/stamina remain. A fresh wake-owning carrier begins propulsion on its first validated tick; JetBlast and ordinary jet have the unchanged immediate path. No native collider-mask, modeled targets, training/NPC handling, upgrade replacement or exact FireJet input behavior changes. No build, tests, deploy/server or remote writes.

### Wave 80: EarthDomeOthers source acceptance

- Maintained AvatarWilds NeoForge working files at base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/EarthDome.java lines 51–59,78–85 SHA-256 87f1ae0e9a389e2f64c6e92c30d367d8f60ada9b2362be7237f9fcbcae2eca0a; src/main/java/com/avatarwilds/bending/EarthCastActor.java lines 44–47 SHA-256 ea463ffbebc9d0f6d0f86a6197e53c4537248d127c77215eb79674461be1224e; src/main/java/com/avatarwilds/bending/EarthSource.java lines 45–57,103–105,174–186 SHA-256 1ed3512d807d1764f0adda13a9e75b8347018b4e115a4bc50e0d3972b8764b63; src/main/java/com/avatarwilds/bending/EarthColumns.java lines 225–230 SHA-256 942e1a7cbe27059d3026bd0437382c31e94644e3f37503c6d5644365719f0e18; src/main/java/com/avatarwilds/bending/TemporaryTerrain.java lines 162–165 SHA-256 0f8f1f86c55f03a0da91ed6ff9a7bc0fba67d177676cef2ab8173ae0b3a9283f; src/main/resources/data/avatarwilds/ability_catalog.json lines 85 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Revalidate the exact same dry, loaded permitted earth beneath the caster after the start event before charging stamina or starting cooldown. Preserve existing ripple and formation mechanics.
- Successful launches still pay once and start the existing shared EarthDome cooldown, without consuming the source block. Owner's configured bendable blocks remain authoritative; live PSH layers may qualify, stale ones may not. A Bukkit start-event relocation or changed block state aborts conservatively rather than silently using a different source. Leaves ripple targeting, ring formation/terrain, native journal, modeled hitboxes and NPC bindings unchanged. No builds/tests/release/server or remote writes.

### Wave 81: Mend charge and accepted release

- Maintained AvatarWilds NeoForge working files at base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/WaterHealing.java lines 60–92,209–269,271–280,323–333 SHA-256 f0a790ea478ef75fbd2bd7b62b4e7badf2dca4c2b7c33cdaad019bd6bbc61e70; src/main/java/com/avatarwilds/bending/BendingBinds.java lines 230,493 SHA-256 ef7cc802453b527726c151184886a9d0b90d7dab083413b10595757c8688351d; src/main/resources/data/avatarwilds/ability_catalog.json lines 214 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Track the original world and slot, consume only accepted Sneak-up, and require accepted Hunger and live caster checks before Regeneration. Existing tuning and HealingWaters remain unchanged.
- Preserves configured charge threshold, cooldown, stamina, Hunger penalty/Regeneration strengths and durations. Aborted or cancelled casts do not apply effects; genuine paid attempts keep cooldown, including if blocked afterward by a plugin. Native exclusion of simultaneous HealingWaters and shared input reservation, NPC effects, and other healing mechanics are not migrated. Original Spirit mode checks still govern Sneak release. No builds/tests/server/release/remote writes.

### Wave 82: AirSpout applied controlled-hover motion

- Maintained AvatarWilds NeoForge working files at base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/AirSpout.java lines 90–118 SHA-256 4a8730cbfb7d49f4fe8033475216b134ef2de0a99f4233316b5914254a06d3e1; src/main/java/com/avatarwilds/bending/BendingMotion.java lines 16–18,53–84 SHA-256 35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20; src/main/resources/data/avatarwilds/ability_catalog.json lines 29 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Controlled hover validates the route and original caster/bind before and after the velocity event. A rejected move no longer resets fall distance or emits a successful hover pulse; stationary hover and the configured legacy flight fallback remain valid.
- Controlled hover validates loaded, permitted feet and the existing swept eye route both before and after the Bukkit velocity event, rejecting retargets and canceled/blocked impulses; fall reset, sprint/sound/particles only follow successful motion. A stationary control tick may legitimately apply zero velocity. Existing AirSpout tuning, costs/cooldown, anchor handling, permissions and legacy/fallback flight behavior remain; no shared NeoForge claims, NPC modes, or exact mesh changes. No tests/builds/release/live server or remote writes.

### Wave 83: Bloodbending mob target restoration

- Maintained AvatarWilds NeoForge working files at base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/BloodTargets.java lines 221–248 SHA-256 6ef2dc77204f90430a263150ef31aa6d38f8ea7c2f0923722462987acf71e953; src/main/java/com/avatarwilds/bending/BloodTechniques.java lines 227–255,259–269 SHA-256 6840329e89e3ee179a9e5a68e2f4bc3b6aba69c05abdcb166d88b72c75a5e81c; src/main/resources/data/avatarwilds/ability_catalog.json lines 44 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Suppression snapshots the mob's prior target; release restores that target only if still valid, same-world and not superseded by a newer target or hold. Hold eligibility, movement and balance remain unchanged.
- Only Bukkit Creature targeting already suppressed by this cast is eligible to restore. The snapshot is taken before the first owned suppression, and restoration requires an actual clear, released ownership, no replacement target/owner, and two valid same-world entities. Current hold/throw movement, targeting, bloodless options, Avatar State behavior, costs and cooldown remain. Native pooled holds, navigation stops, input reservation, group addition and combat-part systems are not migrated. No builds/tests/live server/release/remote writes.

### Wave 84: Tornado loaded-terrain aim and support

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/AirCyclones.java lines 65–74 (loaded exposed support); 105–126 (bounded loaded aim, direct hit and descent fallback); 133–138 (clear-steered route) SHA-256 265769539c6ae06bda1c8d1f7f7b01a77a566b5bee901525888810dfe4df10d9; src/main/java/com/avatarwilds/bending/BendingMotion.java lines 16–18 (build height and chunk gate) SHA-256 35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20; src/main/resources/data/avatarwilds/ability_catalog.json lines 309 (`tornado`) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Tornado caps aim and cover queries at loaded terrain. If the direct hit is unusable, its existing fallback looks for exposed, dry support without changing flight, knockback, tuning or protection.
- Source only, no build/tests/live/release/repo writes. Local steering, protection, party rules, tuning and W77 caster impulse unchanged. Loaded collision-preflight is conservative at diagonal chunk corners. Native cast ownership and non-caster impulse authorization remain distinct; no expanded ability scope.

### Wave 85: EarthSmash exposed boulder clash

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/EarthSmash.java lines 352–378 (exact owned contact before foreign leases, no redraw on clash), 390–408 (exposed lease identity and broken pieces), 564–606 (single selected clash and distance/overlap order) SHA-256 cdb6697173b0793768addd19dc3b7c10dcdec9c9010f2f15e9c28c0940e82332; src/main/resources/data/avatarwilds/ability_catalog.json lines 98 (`earthsmash`) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- A launched boulder recognizes exact live, exposed cells owned by a qualifying opposing boulder before the ordinary temporary-block obstruction can stop the clash. Both end without redrawing the overlap; unrelated blockers, protections, proximity fallback, tuning and impact remain intact.
- Preserves existing proximity-only fallback and Bukkit entity-hit order; does not import NPC boulder support, native terrain engine, or shot paths. Selection excludes stale and hidden leases and performs final event-time current overlap revalidation. Source only; no build/test/live/release/repo writes.

### Wave 86: Tornado applied target impulse

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/AirCyclones.java lines 151–159 (non-caster funnel motion requires cast.canMove) SHA-256 265769539c6ae06bda1c8d1f7f7b01a77a566b5bee901525888810dfe4df10d9; src/main/java/com/avatarwilds/bending/AirAttackSource.java lines 201–207 and 219–223 (loaded per-cast impulse permission) SHA-256 5af6bbd71aa9dc797a5cd40ad8ca1ae529daeb30c30dbcc08d90957204aa731d; src/main/java/com/avatarwilds/bending/BendingMotion.java lines 16–18,30–46,78–96 (path sampling, exact applied impulse) SHA-256 35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20; src/main/resources/data/avatarwilds/ability_catalog.json lines 309 (`tornado`) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Validate the non-caster target's loaded and permitted push path before and after the Bukkit velocity event. Cancelled or redirected velocity does not clear fall distance or break holds; caster movement, aim, selection and tuning remain unchanged.
- Adapts the native non-caster displacement authorization only. Local victim filtering, funnel dimensions/contact geometry, successful-hit fall/hold effects, and flight unchanged; no native custom guard hooks, projectile ownership exclusions, NPC multipart/resistance, shared cast reservation or engine changes. Source only; no build/test/live/release/repo writes.

### Wave 87: Afterglow recipient order and eligibility

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/Afterglow.java lines 43–57 (live residue and nearest-hitbox ordering/cap/recipient exclusions); 58–84 (permission, one first effective hit and particles); 88–97 (source/hostility check) SHA-256 5414072f548d906400caacb9ca952a5dd252a059496746a4d55f0de1170a062f; src/main/resources/data/avatarwilds/ability_catalog.json lines 5 (`afterglow`) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Use nearest eligible recipient first, skip creative and spectator players in both branches, cap evaluated recipients, and recheck a Light target and live contact before applying accepted healing. Existing trigger, duration, strengths and visuals stay unchanged.
- Adapts candidate ordering, limit, eligibility and live Bukkit heal revalidation; no changes to death trigger, task schedule, tuning, successful damage rules, particles, Spirit registration or cross-platform NPC/multipart behavior. No builds/tests/live/source/remote writes.

### Wave 88: Flight accepted Soar steering and spherical contact

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/AirFlight.java lines 95–107 (applied controlled movement, trail, and above-speed Soar strike); 120–126 (bounded loaded steering geometry); 136–148 (true 1.3-radius hitbox-center eligibility and velocity-derived push) SHA-256 2f313c10a3d70cb7432f9d730bfa8aa50c377350eabdfb37dc0ab357f5fc0058; src/main/resources/data/avatarwilds/ability_catalog.json lines 148 (`flight`) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Flight accepts only same-caster valid applied steering. Soar contact uses above-threshold applied speed and a real hitbox-center sphere. Gliding, ride eligibility, Levitate and tuning remain intact.
- Adapts exact active velocity and local geometric eligibility, not native mounted-player-specific region permissions, offer/accept protocol, mode/world lifecycle, NPC body shapes, or separate target knockback authorization. Existing Levitate and ride admission APIs unchanged. Source only; no build/test/live/source/remote writes.

### Wave 89: WallRun recovery and authorized movement

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/WallRun.java lines 147–169 (airborne sprint, wall, punch, and persisted in-world recovery); 171–187 (age > 1 recovery before allowed endpoint; effects only on applied player movement) SHA-256 d07939eef72fb788e41afbe38f2494c0218306b4a4f9d6051b4b36e730b26f33; src/main/java/com/avatarwilds/bending/BendingProtection.java lines 108–122 (destination includes world border/build height and current cast permission) SHA-256 a4be35c891b188adb148ae450ff79bec471c876cc014145173db31c0b2486bf9; src/main/resources/data/avatarwilds/ability_catalog.json lines 324 (`wallrun`) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Existing global WallRun starts recovery on the second eligible tick before resolving destination permission. It rechecks the final same-player movement and shows particles only when the burst was applied; toggles, conditions, permissions and tuning stay unchanged.
- Adapts the native player burst endpoint and ordering only, preserving PSH’s wall filters, status conditions, cooldown plugin hooks and common velocity packet clamp. Not a swept collision engine change; does not import NPC climbing, region engine, class progression restriction, or any separate move. No tests/builds/live/source/remote writes.

### Wave 90: HydroSink: live soft landing surfaces

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/WaterPassives.java lines 85–105 (event-time eligibility and present-state managed ice/snow, wet terrain vs plants); 108–111 (fall event) SHA-256 636704b86d6cfd88d74fd09a59a375763d20810d094b779338d952f5b3430401; src/main/java/com/avatarwilds/bending/TemporaryTerrain.java lines 69–75,129–134 (actual current state and exposure) SHA-256 0f8f1f86c55f03a0da91ed6ff9a7bc0fba67d177676cef2ab8173ae0b3a9283f; src/main/java/com/avatarwilds/bending/WaterSource.java lines 134–136 (wet sponge, mud, muddy roots, water cauldron; water uses native state) SHA-256 0af4fa67faf3b71da0f557939d1024fd2f7c3c69ac1dbe11c1703edf325dc31f; src/main/resources/data/avatarwilds/ability_catalog.json lines 165 (`hydrosink`) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Temporary ice and snow count only when the managed layer is still exposed and matches the live block. Recognize soft wet sponge, mud, muddy mangrove roots and water cauldron; preserve existing natural-ice and plant rules, event-time eligibility, and bounds.
- Existing local configured material tags, generic water detection, natural-ice permission tests and fallback retained; no native NPC landing, broader water classification, terrain mutation, or listening priority change. No tests/builds/live/source/remote writes.

### Wave 91: FireShield: swept burn contact

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/FireShield.java lines 109–121 (same loaded shield, cuboid candidate collection, only clear 0.1-wide path to target hitbox) SHA-256 b2bb239b823740dc61c980f4f77e066a26bb82d1537ae87a080091794fc7b9dc; src/main/java/com/avatarwilds/bending/BendingMotion.java lines 53–76 (0.2-spaced swept block-collision and loaded clearance) SHA-256 35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20; src/main/resources/data/avatarwilds/ability_catalog.json lines 136 (`fireshield`) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Burn contact follows a loaded, permitted narrow corridor to the target hitbox, retaining the exact center ray as a secondary check. Existing barrier, drying, candidate limits, timing and damage attribution are unchanged.
- Adapts the native contact width with existing PSH Bukkit regional and collision helpers. Engine-specific NPC multipart hitboxes, innate fire immunity handling, global barrier mechanics, and drying unchanged. No builds/tests/live/source/remote writes.

### Wave 92: Shelter: original cast ownership

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/Shelter.java lines 62–75 (captured exact origin level and bind slot); 160–166 (same-world owner and recipient); 267–269 (original bind edit stops active Shelter); 302–306 (owner logout/dimension shutdown) SHA-256 15a91c9c8ff689a77db0540eba7051e7d2f380f11d129531a29d838af0133b98; src/main/java/com/avatarwilds/bending/BendingBinds.java lines 464 (notifies Shelter only on actual bind list change) SHA-256 ef7cc802453b527726c151184886a9d0b90d7dab083413b10595757c8688351d; src/main/resources/data/avatarwilds/ability_catalog.json lines 275 (`shelter`) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Existing Shelter is tied to the caster's original world and underlying original bind slot. Ordinary hotbar changes and temporary multi overlays do not cancel it; changing worlds or replacing the original bind does.
- Checks the real underlying bind at progress/retarget rather than adding a broad bind listener; does not import NPC support, other barrier ownership, retarget aim geometry, or a new Spirit move. No tests/builds/live/source/remote writes.

### Wave 93: AirShield: live projection eligibility

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/AirShield.java lines 33–38 (live held-Sneak intersection), 57–63 (origin world, eye state, duration), 129–139 (removal lifecycle) SHA-256 64cc27ded000f6d60b4877e387b2fa56cfadd91693591e0d4b355a89dedc5918; src/main/java/com/avatarwilds/bending/AirAttackSource.java lines 201–207 (loaded permission), 235–237 (barrier projection) SHA-256 5af6bbd71aa9dc797a5cd40ad8ca1ae529daeb30c30dbcc08d90957204aa731d; src/main/java/com/avatarwilds/bending/BendingBarriers.java lines 71–78 (original level registration), 89–105 (evaluate current projection at hit) SHA-256 6e911155bdddcc62fb0edecda35ebda1696e476ad38a0afa4c768af8391ac2d6; src/main/resources/data/avatarwilds/ability_catalog.json lines 25 (`airshield`) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- AirShield contact checks current Sneak posture, unexpired duration and live dry loaded cast world, preserving the configured AvatarState override; radius, repulsion and cooldown tuning are unchanged.
- Preserves PSH AvatarState behavior, selected-bind rules, cooldown branches and combined-radius collision geometry. Native barrier registry, repulsion endpoint, NPC models and per-ability contacts remain separate. No builds/tests/live/source/remote writes.

### Wave 94: Torrent: immediate full-arc readiness

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/WaterRings.java lines 104–125 (ordinary arc completes at reaching 220° and renders that angle), 147–176 (punch and released wave both require formed ring) SHA-256 319e140b493d67397fb5f4ea28d69d81ef0079c610d6cd6885d822d8eb985a8e; src/main/java/com/avatarwilds/bending/WaterOffense.java lines 179–200 (existing torrent dispatches to non-pulse WaterRings) SHA-256 af98e7b359b5e7654d5fac24341df806321ef1b56e09e907573256f838bf6b41; src/main/resources/data/avatarwilds/ability_catalog.json lines 310 (`torrent`) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Torrent formation accepts punch or release on the growth update when the arc reaches 220 degrees. Source, controls, timings, deflection, and downstream wave behavior are unchanged.
- Adapts only the terminal formation-state boundary, preserving local configurable initial angle and 20° growth. Does not change event routing, source management, current flight/release behavior, derived wave or freeze, tuning, or other abilities. No tests/builds/live/source/remote writes.

### Wave 95: EarthGrab: track original cast bind

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/EarthGrab.java lines 54–75 (captured initiating slot and world), 90–100,127–130 (release/original bind/current eligibility), 206–224 and 241–246 (collection/harvest commit after current validity) SHA-256 cf103bce4911fcf1c35b1f44a8519a3c9efab64ef4d888f06f368747f6001b7d; src/main/java/com/avatarwilds/bending/SustainedCast.java lines 115–123,257–274,317–329 (live eligibility and terminal states) SHA-256 09833f287744dd7173bfcdb3499d395c75fc6267ac4eeae1cd5ad9c973846d55; src/main/java/com/avatarwilds/bending/BendingBinds.java lines 498 (bindingChanged from actual updated slot list) SHA-256 ef7cc802453b527726c151184886a9d0b90d7dab083413b10595757c8688351d; src/main/resources/data/avatarwilds/ability_catalog.json lines 86 (`earthgrab`) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Pulse and drag retain the original underlying bind across normal slot switching and temporary overlays, but expire after replacing that bind or losing eligibility. Optional trap, costs, and harvesting and arrow rules remain.
- Adapts exact bind and action-time ownership for projected/dragging EarthGrab only. Existing loaded/permission checks, embedded-arrow-only collection, terrain classes, stamina accounting, attack gestures and optional legacy trap are retained; no foreign-input reservation, global bind listener, or managed crop portability/NPC behavior. No tests/builds/live/source/remote writes.

### Wave 96: HeatControl: commit only its own cooling layer

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/HeatControl.java lines 193–208 (stores exact original lava and live heat-owned magma layer); 210–223 (expire, validate current exposure, transform permanently only after original source resumed) SHA-256 114c812ac66f982f5a3ce10da2616503c229aa5fda9e32bcd4d46b5045b0e712; src/main/java/com/avatarwilds/bending/TemporaryTerrain.java lines 69–75,87–109,162–176 (exact exposure, close and managed snapshots) SHA-256 0f8f1f86c55f03a0da91ed6ff9a7bc0fba67d177676cef2ab8173ae0b3a9283f; src/main/resources/data/avatarwilds/ability_catalog.json lines 158 (`heatcontrol`) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Permanent ordinary-lava cooling replaces the exact owned active layer atomically rather than overwriting after an asynchronous-capable revert; protection, timing, temporary cooling and LavaFlow remain unchanged.
- Plain-lava permanent branch only. The new TempBlock method is opt-in and rejects changed, stacked, attached or actively scheduled layers; it does not change standard revert, timers, register new terrain rules, source routing, thaw/aim, or the LavaFlow branch. No tests/builds/live/source/remote writes.

### Wave 97: AirShield: validate applied repulsion endpoints

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/AirShield.java lines 103–125 (bounded targets and native player-cast current/destination MOVE check) SHA-256 64cc27ded000f6d60b4877e387b2fa56cfadd91693591e0d4b355a89dedc5918; src/main/java/com/avatarwilds/bending/AirAttackSource.java lines 201–205 (permission requires loaded build-height cell) SHA-256 5af6bbd71aa9dc797a5cd40ad8ca1ae529daeb30c30dbcc08d90957204aa731d; src/main/java/com/avatarwilds/bending/BendingMotion.java lines 16–18 (loaded build-height test); 86–95 (direct authorized impulse) SHA-256 35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20; src/main/resources/data/avatarwilds/ability_catalog.json lines 25 (`airshield` catalog) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Existing repulsion checks loaded and permitted current and applied endpoints, with same live shield and target after the event. Fall reset requires accepted movement. Current force, radius, AvatarState and targeting rules remain.
- Player-authored loaded destination/check only, like the native branch. Bukkit uses PSH's existing RegionProtection permissions (not a separate native MOVE action), same-target checked velocity and existing packet cap. NeoForge NPC sweep/custom body-control and packet handling not ported. No build, test, deploy or remote write.

### Wave 98: Shelter: independently scan flying arrows

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/Shelter.java lines 190–197 (arrows are an independent enabled pass); 229–242 (128 filtered ordinary/spectral candidates, embedded/approach/permission checks) SHA-256 15a91c9c8ff689a77db0540eba7051e7d2f380f11d129531a29d838af0133b98; src/main/java/com/avatarwilds/mixin/ArrowFlightState.java lines 8–11 (native embedded flag is real in-ground state) SHA-256 783b8f1e8f7d8fbeb6f168b0c719e03d9c700c0ba0be3df3a199e412ad318b56; src/main/resources/data/avatarwilds/ability_catalog.json lines 275 (`shelter` catalog) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Existing Shelter checks live ordinary and spectral arrows separately from nearby living contacts, skipping grounded arrows. Shield geometry, friendly-fire, protection and living effects remain unchanged.
- Arrow catch only. No added projectile types or change to hostile damage/levitation/repulsion, aim selection, tuning, bindings or modes. The separate native swept target impulse and NPC behavior remain outside this wave. Existing Bukkit type and method declarations were inspected, not built or runtime tested.

### Wave 99: Flight: clear prior momentum on Levitate entry

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/AirFlight.java lines 75–82 (entering Levitate enables flight, applies speed and zeros inherited momentum); 95–104 (steady Levitate does not zero input repeatedly) SHA-256 2f313c10a3d70cb7432f9d730bfa8aa50c377350eabdfb37dc0ab357f5fc0058; src/main/java/com/avatarwilds/bending/BendingMotion.java lines 78–84 (actual entity motion and client update) SHA-256 35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20; src/main/resources/data/avatarwilds/ability_catalog.json lines 148 (`flight` catalog with Levitate mode) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Entering existing Levitate requests one permitted zero velocity, preserving controlled movement on subsequent ticks and all other flight modes and tuning.
- This is the existing mode-entry transition only. Bukkit may cancel the zero impulse, and modified or redirected velocity is not applied. Does not port native world/passenger lease lifecycle, per-tick fall-distance reset, or any movement mode or tuning. No build, test, deploy or remote write.

### Wave 100: HeatControl: aimed thaw uses actual hit block

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/HeatControl.java lines 130–167 (loaded editable candidate, 32/6 bounds, center on actual aim and then per-cell thaw) SHA-256 114c812ac66f982f5a3ce10da2616503c229aa5fda9e32bcd4d46b5045b0e712; src/main/java/com/avatarwilds/bending/WaterSource.java lines 91–113 (.25 sampling through loaded positions then first outlined block/fluid hit) SHA-256 0af4fa67faf3b71da0f557939d1024fd2f7c3c69ac1dbe11c1703edf325dc31f; src/main/java/com/avatarwilds/bending/TemporaryTerrain.java lines 69–75,162–165 (live exact exposed layer and reusable cell) SHA-256 0f8f1f86c55f03a0da91ed6ff9a7bc0fba67d177676cef2ab8173ae0b3a9283f; src/main/resources/data/avatarwilds/ability_catalog.json lines 158 (`heatcontrol` catalog: melt range/radius) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Existing MELT centers the sphere on the actual struck block, bounds work to loaded and allowed terrain, and rechecks the exact block and layer after payment. Thaw outcomes and timing remain; platform ray shape remains an explicit approximation.
- MELT selection only. Preserves configured values within the native 32-block reach/6-block sphere safety ceilings and the original permission, stamina and thaw branches. Spigot collision shapes approximate native outline clipping; if aim is truncated without a real hit, skips the unknowable far endpoint. Exact melt-water expiry/layer restoration remains separate. No tests/builds/deploy/remote writes.

### Wave 101: IceWave: require a confirmed hit before enclosure

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/IceWave.java lines 121–125,153–181 (six-tick enclosure after successful damage, and one-hit tracking only after success) SHA-256 718b57e31138d029d2e2060bf4da30186403807e5486720bcc2a5e08d4c47db9; src/main/java/com/avatarwilds/bending/BendingDamage.java lines 77–80,95–113 (confirmed engine hit and actual health or absorption loss) SHA-256 d1378fa0db65364492fcdb2ac0e9c7aca0bc1a480f63438b68bdfebd2e949b34; src/main/java/com/avatarwilds/bending/BendingCombos.java lines 62–63 (actual base IceWave handler is distinct from IceWave2) SHA-256 9a4b666d9fc518a1a13b9aeb52189e246f355c5b49e0fd06685969480278e0b2; src/main/resources/data/avatarwilds/ability_catalog.json lines 176 (`icewave` base catalog/controls) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- IceWave schedules the six-tick enclosure only after the actual damage call reduces health or absorption. Failed contacts release their target slot; other damage callers, wave-first and tuning are unchanged.
- Spigot's Bukkit damage call is void; confirmation uses immediate vitality change only after PSH's ability event accepts the hit, unlike NeoForge's explicit hurtServer success flag. External listeners that change vitality within the Bukkit damage call are not independently attributable. Existing DamageHandler callers keep their signatures and behavior, wave/rider modes unchanged, no IceWave2/NPC or new terrain lease mode. No builds/tests/live/deploy/remote writes.

### Wave 102: FireManipulation exact cast slot and world

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/FireManipulation.java lines 35–58 (capture exact actor world and selected slot), 75–97 (existing punch/release), 156–173 (slot/world validated in all stages), 279–288 (tick and logout shutdown) SHA-256 80059c0ff5931f508e00d29ca8cae777006f09ac044c6bb4af4b2cf2841f52e5; src/main/java/com/avatarwilds/bending/BendingBinds.java lines 150–161 (selected exact-slot bind eligibility) SHA-256 ef7cc802453b527726c151184886a9d0b90d7dab083413b10595757c8688351d; src/main/java/com/avatarwilds/bending/BoundAbility.java lines 264 (actual route) SHA-256 4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702; src/main/resources/data/avatarwilds/ability_catalog.json lines 133 (`firemanipulation`, cancels on slot change) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- FireManipulation keeps the original selected slot and dimension for draw, gather and stream. Switching to another slot with the same move, losing the original bind, or leaving the origin world closes the cast through the existing recovery path. No new input or tuning changes.
- Player slot and world ownership only. PSH uses actual current held slot and bind read at action/progress, not an added hotbar listener, so a change and return fully between sampled actions is not logged. Native input reservation and NPC integration remain out of scope. No tests/builds/deploy/remote writes.

### Wave 103: EarthBlast confirmed-hit displacement

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/EarthBlast.java lines 386–406 (successful damaging impact before authorized push), 408–413 (distinct lava ignition not ported) SHA-256 231468861f8071c85799ac900d6abf306269cc601f8e35ffb3868b2f44944266; src/main/java/com/avatarwilds/bending/BendingMotion.java lines 36–46 (0.2 sweep with loaded, allowed cells and native entry checks), 78–84 (actual impulse) SHA-256 35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20; src/main/java/com/avatarwilds/bending/BoundAbility.java lines 120 (actual EarthBlast route) SHA-256 4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702; src/main/resources/data/avatarwilds/ability_catalog.json lines 83 (`earthblast` catalog) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Both existing EarthBlast projectile routes only push after damage applies. The accepted push must stay within loaded, permitted terrain; lava ignition, damage tuning, and termination stay unchanged.
- Successful damaging impacts only. PSH route checks use existing region/build permission and the world border, not native GuardBlocks target-entry actions. No ride/deflection changes, no native zero-damage displacement, no lava ignition/fire-damage changes. Bukkit hit confirmation uses immediate vitality change after cast-event acceptance, not native hurtServer's boolean. No tests/builds/deploy/remote writes.

### Wave 104: Shockwave canonical bind

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/BoundAbility.java lines 54–60 (index requires a unique ID); 223 (sole bind-facing Shockwave prepare/punch mapping) SHA-256 4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702; src/main/java/com/avatarwilds/bending/Shockwave.java lines 28–46 (internal ray under the parent); 62–66 (player preparation), 90–105 (punch and release), 108–118 (fall trigger) SHA-256 1f8dcad6e43a28c1608b3f7615ee7d91022c46c6307307ab346c7cff541c5f6a; src/main/resources/data/avatarwilds/ability_catalog.json lines 276 (`shockwave` public ID, no `ripple` ID) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Shockwave owns the public bind regardless of class discovery order; Ripple remains the optional moving-terrain child and stays available by class. Existing input, damage and settings unchanged.
- This disambiguates only the two built-in representatives. An explicitly installed third-party addon's registration priority and all by-class consumers are unchanged. Existing pack-specific JAR order is not asserted and no runtime failure or fix was tested. Native target displacement, NPC ownership, and terrain systems remain outside this wave. No tests/builds/deploy/remote writes.

### Wave 105: Shockwave protected hit displacement

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/Shockwave.java lines 196–216 (successful damage, separate permitted movement, then independent breath release) SHA-256 1f8dcad6e43a28c1608b3f7615ee7d91022c46c6307307ab346c7cff541c5f6a; src/main/java/com/avatarwilds/bending/EarthCastActor.java lines 73–76 (player cast impulse permission delegation) SHA-256 ea463ffbebc9d0f6d0f86a6197e53c4537248d127c77215eb79674461be1224e; src/main/java/com/avatarwilds/bending/BendingMotion.java lines 30–46 (0.2 sampled loaded permissions with GuardBlocks entry checks) SHA-256 35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20; src/main/java/com/avatarwilds/bending/BendingTargets.java lines 47–50 (movement-control immunity) SHA-256 9843cc9b5d6c40748881d5a91669c6a9139a2b0ac68033fe0fd70d5066959251; src/main/resources/data/avatarwilds/ability_catalog.json lines 276 (`shockwave` public catalog) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Both existing Shockwave routes check the same target and an allowed loaded knockback path before and after the movement callback. Existing damage, terrain, breath release and knockback tuning remain.
- Successful-hit displacement route only; PSH uses its existing region/build permission, world border, and existing BendingMovementImmunity metadata, not native GuardBlocks target-entry or modeled encounter controls. Retains each mode's existing damage confirmation and dedupe policy, and does not change occupied crest evacuation, wave aggregation, or local terrain. No builds/tests/live/deploy/remote writes.

### Wave 106: AirBlast permitted target movement

- Maintained avatarwilds-neoforge Java working files, base HEAD 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/AirGusts.java lines 263–293 (AirBlast target permission separated from damage and extinguish; self, living and nonliving branches) SHA-256 521781dcecae802ef0c593f6a7315bfe158c2d4270d3d0e52d519ccfd86e1e77; src/main/java/com/avatarwilds/bending/AirAttackSource.java lines 219–222 (player cast impulse route authorization) SHA-256 5af6bbd71aa9dc797a5cd40ad8ca1ae529daeb30c30dbcc08d90957204aa731d; src/main/java/com/avatarwilds/bending/BendingMotion.java lines 30–46 (0.2-block sampled loaded routes and target entry permission) SHA-256 35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20; src/main/java/com/avatarwilds/bending/WallImpacts.java lines 28–32,48–57 (route before velocity; wall impact only from actual applied movement) SHA-256 dfa7dfc375cf5fc42067b231f7958ab990a6ca45ad099063d292f6d629110c0f; src/main/java/com/avatarwilds/bending/BoundAbility.java lines 78 (actual AirBlast handler; AirSuction separate at line 79) SHA-256 4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702; src/main/resources/data/avatarwilds/ability_catalog.json lines 10 (`airblast` catalog) SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- A valid gust contact moves only the same target along a loaded, permitted path. Wall impacts use the velocity actually accepted; existing force, utility, and deflection remain.
- Movement authorization for existing AirBlast only. Uses PSH region/build permissions and world border, not native GuardBlocks target-entry, modeled controls or separate nonliving role/collider/cap rules. Existing nonliving multipliers remain before validation, damage/extinguish/breath release remain independent of successful movement, and AirSuction untouched. No builds/tests/live/deploy/remote writes.

### Wave 107: AirSuction permitted pull path

- Maintained AvatarWilds NeoForge working files, base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/AirGusts.java lines 263–293 SHA-256 521781dcecae802ef0c593f6a7315bfe158c2d4270d3d0e52d519ccfd86e1e77; src/main/java/com/avatarwilds/bending/AirAttackSource.java lines 219–222 SHA-256 5af6bbd71aa9dc797a5cd40ad8ca1ae529daeb30c30dbcc08d90957204aa731d; src/main/java/com/avatarwilds/bending/BendingMotion.java lines 30–46 SHA-256 35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20; src/main/java/com/avatarwilds/bending/WallImpacts.java lines 28–32,48–57 SHA-256 dfa7dfc375cf5fc42067b231f7958ab990a6ca45ad099063d292f6d629110c0f; src/main/java/com/avatarwilds/bending/BoundAbility.java lines 79 SHA-256 4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702; src/main/resources/data/avatarwilds/ability_catalog.json lines 32 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- AirSuction validates the same target and a loaded, permitted path after movement callbacks. Item cover and independent fall reset, damage and extinguish stay unchanged.
- Uses PSH region/build policy and world border rather than separate NeoForge MOVE/GuardBlocks target-entry engine.,No native NPC/role/collider or native wall-damage tuning port. No builds/tests/live/deploy/remote writes.

### Wave 108: Vortex verified lineage and movement permissions

- Maintained AvatarWilds NeoForge working files, base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/SpiritProjectiles.java lines 71–77,127–144,330–359,375–408 SHA-256 9b79ae6065cb2f998af1c29943542df94362a8d1ca91a6242d8a623701b8f6a8; src/main/java/com/avatarwilds/bending/BendingMotion.java lines 30–46,86–95 SHA-256 35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20; src/main/java/com/avatarwilds/bending/SustainedCast.java lines 285–312 SHA-256 09833f287744dd7173bfcdb3499d395c75fc6267ac4eeae1cd5ad9c973846d55; src/main/java/com/avatarwilds/bending/BoundAbility.java lines 152 SHA-256 4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702; src/main/java/com/avatarwilds/bending/BendingStore.java lines 40 SHA-256 7cb7182843b34883a7650fc2688a4ecb71be618175d79740042e5c8967987eb2; src/main/resources/data/avatarwilds/ability_catalog.json lines 320 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Existing Vortex validates the same target and a permitted loaded route before applying its approved pull or Slow. Vortex2 is an old save alias and SpiritVortex an old permission name; no new moves or migrations were introduced.
- No separate source Vortex variants beyond legacy migration; nothing registered or enabled.,PSH uses its current region/build policy plus loaded height/world border, not native ArenaDuels/GuardBlocks/ControlResponse or NPC dispatch. Native cooldown-on-close remains distinct; PSH tuning untouched.,No builds/tests/live/deploy/remote writes.

### Wave 109: Spirit beam elemental barrier filter

- Maintained AvatarWilds NeoForge working files, base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/SpiritBeams.java lines 33–34,138–153,174–192 SHA-256 96c2dd36debaaa3e1abf858a53c51ab5ceb19cbbdb31dbde1dbb66667c490e5d; src/main/java/com/avatarwilds/bending/BendingBarriers.java lines 46–55,80–109 SHA-256 6e911155bdddcc62fb0edecda35ebda1696e476ad38a0afa4c768af8391ac2d6; src/main/java/com/avatarwilds/bending/FireShield.java lines 27–30,59–62 SHA-256 b2bb239b823740dc61c980f4f77e066a26bb82d1537ae87a080091794fc7b9dc; src/main/java/com/avatarwilds/bending/AirShield.java lines 33–38 SHA-256 64cc27ded000f6d60b4877e387b2fa56cfadd91693591e0d4b355a89dedc5918; src/main/java/com/avatarwilds/bending/AirAttackSource.java lines 235–237 SHA-256 5af6bbd71aa9dc797a5cd40ad8ca1ae529daeb30c30dbcc08d90957204aa731d; src/main/java/com/avatarwilds/bending/BoundAbility.java lines 164–165,189–190 SHA-256 4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702; src/main/resources/data/avatarwilds/ability_catalog.json lines 72,200 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- LightBeam and DarkBeam no longer stop at an unrelated FireShield radius check. AirShield, terrain, region protection and opposing-beam clashes remain intact.
- Only ordinary LightBeam and DarkBeam common logic; no FireShield global behavior/config changes, NPC casting, separate AvatarSpiritBeams or complete native barrier registry.,No builds/tests/live/deploy/remote writes.

### Wave 110: Vanish original underlying bind

- Maintained AvatarWilds NeoForge working files, base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/SpiritTravel.java lines 32–52,161–173,315–337,361–394,404–430 SHA-256 483d14baa68a059bae20fd6f81283471ab723bd1e635abf42a5792591bc5c56e; src/main/java/com/avatarwilds/bending/BendingBinds.java lines 244,460 SHA-256 ef7cc802453b527726c151184886a9d0b90d7dab083413b10595757c8688351d; src/main/java/com/avatarwilds/bending/BoundAbility.java lines 149–150 SHA-256 4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702; src/main/java/com/avatarwilds/bending/BendingStore.java lines 40 SHA-256 7cb7182843b34883a7650fc2688a4ecb71be618175d79740042e5c8967987eb2; src/main/java/com/avatarwilds/bending/BendingCombos.java lines 81 SHA-256 9a4b666d9fc518a1a13b9aeb52189e246f355c5b49e0fd06685969480278e0b2; src/main/java/com/avatarwilds/bending/Dissipate.java lines 21–45 SHA-256 c96cc9164e02f8875b6049aa6e20b47da534a4a08cfeedff6366aeb193af9183; src/main/resources/data/avatarwilds/ability_catalog.json lines 79,318 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- The existing Vanish cast ends when its originally bound slot no longer contains Vanish. Selecting another hotbar slot or entering a temporary overlay does not cancel it; original blink controls and tuning remain.
- Player-tick cleanup versus native immediate bind-change hook; native foreign-input reservation/travel/duel/client tracking not ported.,No new aliases, other Spirit abilities, builds, tests, local deploys or remote writes.

### Wave 111: LightShot spectator eligibility

- Maintained AvatarWilds NeoForge working files, base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/SpiritHealing.java lines 43–47,95–101,261–268,433–477 SHA-256 ed3fadf262245c24897dda569a50e7ee595d7831ef2bbdbf7f560f1ae391b520; src/main/java/com/avatarwilds/bending/SweptBolt.java lines 35–41,78–89 SHA-256 5d619b56c5152a17195676a4e61686f68edaee24822247b3efa170fc48404ad4; src/main/java/com/avatarwilds/bending/BoundAbility.java lines 145 SHA-256 4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702; src/main/java/com/avatarwilds/bending/BendingStore.java lines 40 SHA-256 7cb7182843b34883a7650fc2688a4ecb71be618175d79740042e5c8967987eb2; src/main/resources/data/avatarwilds/ability_catalog.json lines 205 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Spectators and invalid living bodies neither stop LightShot nor receive its blessing, matching the native contact and nearby-recipient checks. Existing casting and effect tuning remain; no DarkShot registration is added.
- Only ordinary LightShot recipient filtering; native swept terrain, modeled hitboxes, projectile index and NPC behavior not ported.,No new aliases, other Spirit abilities, builds, tests, local deploys or remote writes.

### Wave 112: Shadow active held-defense window

- Maintained AvatarWilds NeoForge working files, base 464ddf68d33467d8c5fb8abb5ef09550a12f065d; src/main/java/com/avatarwilds/bending/SpiritTravel.java lines 32–52,161–173,261–266,315–321,339–359,361–387,433–440 SHA-256 483d14baa68a059bae20fd6f81283471ab723bd1e635abf42a5792591bc5c56e; src/main/java/com/avatarwilds/bending/BendingBarriers.java lines 89–109 SHA-256 6e911155bdddcc62fb0edecda35ebda1696e476ad38a0afa4c768af8391ac2d6; src/main/java/com/avatarwilds/bending/BoundAbility.java lines 149–150 SHA-256 4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702; src/main/java/com/avatarwilds/bending/BendingBinds.java lines 244,460 SHA-256 ef7cc802453b527726c151184886a9d0b90d7dab083413b10595757c8688351d; src/main/java/com/avatarwilds/bending/BendingStore.java lines 39–40 SHA-256 7cb7182843b34883a7650fc2688a4ecb71be618175d79740042e5c8967987eb2; src/main/resources/data/avatarwilds/ability_catalog.json lines 272 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c
- Keep Shadow’s existing barrier and damage immunity active only while a living online caster is holding the unexpired cloak; no new moves or runtime verification.
- Uses existing PSH clock, damage event, collision geometry and routing; native bind ownership, on-release blink timing and contact access checks remain separate gaps.,No new aliases, other Spirit abilities, builds, tests, local deploys or remote writes.

### Wave 113: EnergyVeil platform disposition

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritReactions.java lines 46–51 SHA-256 72ac3e42f3f4d131ff61ae911350b89c278436a985731a86397d77eecabe22c7 and mixin/OrbExperience.java line 45 SHA-256 14d8c38dd9ff110d66738501a30639b1ac0aa1ec5b6921c2dba15c337cde23fe; PSH spirit/listeners/Abilities.java blob baa4c308a30480edb54358b94d6cd2a27bc9a936 lines 164–174.
- Verified one player passive. AvatarWilds floors the configured multiplier in its orb pickup mixin; PSH applies its existing rounded calculation to positive Bukkit XP-change events. Preserve the established listener and local XP economy instead of pretending its event scope is identical.
- No new move, runtime behavior change, build, test, or deployment. Exact orb-only event mapping was not introduced.

### Wave 114: Spirit movement dispatch across three forms

- Maintained AvatarWilds NeoForge working files at base 464ddf68: BoundAbility.java lines 200–210 SHA-256 4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702; SpiritMobility.java lines 38–47, 57–64 SHA-256 15b8e84e5b672f42da673df4c696cecd91c53f4e4ee71151978a0e21873fdd32. Each of agility, lightagility and darkagility dispatches separate dash and soar operations under one form-specific bind.
- Pinned PSH Abilities.java blob baa4c308a30480edb54358b94d6cd2a27bc9a936 lines 337–362, 445–457 maps punch and sneak to the corresponding existing Dash and Soar classes. Neutral, light and dark form names are separate. The separately implemented Agility2 follows its own pre-existing listener paths, not a confirmed alias, and its behavior review remains open.
- Retain the PSH gesture names and carriers. This is a dispatch disposition only; mode duration, movement resolution, availability and cancellation are not asserted equivalent. No runtime edits, build, test, or deployment.

### Wave 115: Float and Float2 original bind lifetime

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritMobility.java lines 107–116, 152–174, 336–362 SHA-256 15b8e84e5b672f42da673df4c696cecd91c53f4e4ee71151978a0e21873fdd32; BoundAbility.java lines 208–210 SHA-256 4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702.
- Both existing player Float variants now follow their original slot’s saved bind and cast world. Ordinary hotbar changes and temporary mode overlays leave the cast alone. Removing or replacing that actual bind or changing worlds ends its existing effect lease and applies its existing recovery.
- PSH already routes Float2’s distinct click toggle and sneak cancellation. Keep its temporary effect policy, current input, tuning, and shared potion ownership; retain next-tick detection rather than introducing immediate dispatch. No new ability, build, test, or deployment.

### Wave 116: Agility2 steerable soar ownership

- Maintained AvatarWilds NeoForge working files at base 464ddf68: BoundAbility.java lines 202–203 SHA-256 4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702; SpiritMobility.java lines 57–65, 159–173, 293–315 SHA-256 15b8e84e5b672f42da673df4c696cecd91c53f4e4ee71151978a0e21873fdd32. Unlike base Agility, active Agility2 soar does not end on ordinary selected-slot changes. Replacing the actual original bind, changing world, releasing Sneak or failed movement ends its session.
- Existing PSH Agility2 soar follows its original permanent bind and world; ordinary hotbar movement and a temporary overlay do not end it. Existing bending, protection, route, stamina, release, duration and recovery gates remain. Keep the separately dispatched dash and its established Skyrocket combo arbitration and timing; do not merge forms or add moves. No build, test, or deployment.

### Wave 117: Light and dark soar lifetime

- Maintained AvatarWilds NeoForge working files at base 464ddf68: BoundAbility.java lines 204–207 SHA-256 4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702; SpiritMobility.java lines 57–65, 159–173, 293–315 SHA-256 15b8e84e5b672f42da673df4c696cecd91c53f4e4ee71151978a0e21873fdd32. For the light and dark forms, ordinary selection changes do not terminate native soar; losing its original bind or world does. The neutral base Agility's selected-slot policy is distinct and untouched.
- Both existing PSH form-specific soars use that original-bind/world ownership, preserving normal eligibility, held sneak, lifetime, existing route checks, power, recovery and local visual/effect policy. No changes to either dash or LightSoar resistance handling. No new ability, runtime verification, build, test, or deployment.

### Wave 118: LightSoar resistance lease

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritMobility.java lines 293–315 and 325–328 SHA-256 15b8e84e5b672f42da673df4c696cecd91c53f4e4ee71151978a0e21873fdd32. Active light soar maintains Resistance I via the named cast lease and releases it on close.
- Existing PSH LightSoar uses its existing temporary-effect helper so it refreshes Resistance I while active and only releases its own effect on exit. An unrelated matching or stronger effect is left alone. No change to potency, steering, input, recovery, dash, or other forms. The platform-specific potion refresh and displacement mechanics remain local. No build, test, or deployment.

### Wave 119: Neutral Agility original selected slot

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritMobility.java lines 57–65, 159–173 and 293–315 SHA-256 15b8e84e5b672f42da673df4c696cecd91c53f4e4ee71151978a0e21873fdd32. Unlike the alternate forms, changing the selected slot ends base Agility; same-name duplicate binds do not let an active cast survive a slot change.
- Both existing neutral PSH carriers preserve this selected-slot rule and end on actual original bind/world loss. An overlay does not replace the original permanent bind if the selected slot has not changed. Existing activation, separate cooldowns, speed, route checks and effects remain; no new move, build, test, or deployment.

### Wave 120: Wish and Wish2 preparation ownership

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritWishes.java lines 30–65, 83–103, 119–149 SHA-256 1a783c9e4a6cb793168da32028e357af32f314803ac3a825e57f6763fba4a736; BoundAbility.java lines 166–167 SHA-256 4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702. They are distinct enabled routes. Maintained preparation is tied to the original bind, not selected slot, and only the origin world can pay out.
- Both existing PSH variants cancel before committing on original bind loss or failed existing bend eligibility. Paid and released wishes may outlast ordinary binding edits but end through existing cleanup on world loss. Preserve separate charge thresholds, rewards, absorption, visuals and recovery. No new ability, prepare slot listener, wider NPC mechanisms, build, test, or deployment.

### Wave 121: Wish preparation exclusivity

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritWishes.java lines 30–34, 60–80, 92–104 SHA-256 1a783c9e4a6cb793168da32028e357af32f314803ac3a825e57f6763fba4a736. The two Wish forms share one preparation per caster, and a pending same-form reward prevents duplication. A different form may begin charging after the first form releases.
- Both existing PSH variants reject starting while the other form is still charging or their own session is active. Keep different-form delayed reward coexistence, each form’s timings, stamina, cooldown, and reward rules. Additional hard global caps were not introduced. No build, test, or deployment.

### Wave 122: Wish delayed payout eligibility

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritWishes.java lines 119–151 SHA-256 1a783c9e4a6cb793168da32028e357af32f314803AC3A825E57F6763FBA4A736; SustainedCast.java lines 249–261 SHA-256 09833f287744dd7173bfcdb3499d395c75fc6267ac4eeae1cd5ad9c973846d55. Delayed reward checks current cast eligibility before applying effects.
- Both existing PSH variants recheck current ability-use eligibility at payout in addition to the preexisting region check. Ignore selected bind and the already-paid cast's own recovery at this stage; do not make a second resource transaction. Preserve prepare/release, configured timing, distinct reward values and effects. No build, test, or deployment.

### Wave 123: Light blessing original bind ownership

- Maintained AvatarWilds NeoForge working files at base 464ddf68: LightBlessings.java lines 42–46, 72–87, 251–270, 362–371 SHA-256 e1baf4139a60095f046e246661e3c7ef95a61cf564ee68cc74efd01c3d81e45b; BoundAbility.java lines 159–160 SHA-256 4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702; BendingStore.java lines 39–40 SHA-256 7cb7182843b34883a7650fc2688a4ecb71be618175d79740042e5c8967987eb2. Enlightenment and LightBarrier are separate routes. Native enlightenment2 is only a saved-ID migration to LightBarrier; no new name registered.
- Both existing PSH sessions end on actual original bind loss, not an ordinary hotbar selection or an overlay. Preserve release thresholds, pre-existing world gates, leases, local effects/rewards, and permissions. No shared preparatory arbitration, direct input migration, build, test, or deployment.

### Wave 124: Light blessing preparation exclusivity

- Maintained AvatarWilds NeoForge working files at base 464ddf68: LightBlessings.java lines 42–46, 82–88, 141–148 and 251–269 SHA-256 e1baf4139a60095f046e246661e3c7ef95a61cf564ee68cc74efd01c3d81e45b. One preparation per caster spans both forms; same-form active duplication is rejected while different committed forms may overlap.
- Both existing PSH sessions reject starting while the other form is still charging or their same form remains active. Distinct committed effects can overlap. Do not copy native caps, alter release timing or configure additional abilities. No build, test, or deployment.

### Wave 125: Light blessing recipient eligibility

- Maintained AvatarWilds NeoForge working files at base 464ddf68: LightBlessings.java lines 145–175 and 190–216 SHA-256 e1baf4139a60095f046e246661e3c7ef95a61cf564ee68cc74efd01c3d81e45b. Player sharing excludes spectators and creative recipients on activation, honors clear sight, and takes the nearest eight; an active barrier also releases recipients becoming spectators.
- Both existing PSH forms apply those player checks. LightBarrier now requires Bukkit line-of-sight for sharing and drops spectator recipients through existing lease cleanup. Enlightenment selects nearest compatible recipients rather than server iteration order and intentionally retains its existing Sheep compatibility. No change to caster reward, strengths, range configuration, targeting models, build, test, or deployment.

### Wave 126: Orb preparation and lifecycle ownership

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritOrb.java lines 38–71, 112–125 and 178–199 SHA-256 1ce662f1293bafa38241a1556dcdb3919fe310bf942e75243a73b1e9276350a4; BoundAbility.java line 168 SHA-256 4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702; BendingStore.java lines 39–40 SHA-256 7cb7182843b34883a7650fc2688a4ecb71be618175d79740042e5c8967987eb2. Native orb2 is an old saved-ID migration only.
- Existing PSH Orb now owns at most one waiting or planted cast per player, pins its original world for the whole lifecycle and its permanent bind only while preparing. Normal slot changes or temporary overlays do not cancel, and a planted orb keeps its original release behavior. Preserve all placement, effects, damage, cooldowns and timing. No builds, tests, new moves or deployment.

### Wave 127: Orb loaded terrain and ground support

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritOrb.java lines 133–176 and 178–196 SHA-256 1ce662f1293bafa38241a1556dcdb3919fe310bf942e75243a73b1e9276350a4. Plant traces stop at disallowed terrain; optional matching ground search samples only loaded in-height cells, skips block entities, and requires free dry space above the support.
- Existing PSH Orb now checks loaded coordinates before direct preview, planting and ground block reads. Optional ground placement excludes tile-state supports, liquid/waterlogged or blocked air; active planted orb stops if its center unloads. Preserve ray behavior, filters, range, charge, stamina, effects, and recovery. No build, test, or deployment.

### Wave 128: Orb eligible player contact

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritOrb.java lines 198–227 and 242–263 SHA-256 1ce662f1293bafa38241a1556dcdb3919fe310bf942e75243a73b1e9276350a4; SpiritVitality.java lines 86–94 SHA-256 b0cb47be5969ad8183c2eae73714ff580156ebe0160d77452d0182ef7aee6536; BendingTargets.java lines 25–45 SHA-256 9843cc9b5d6c40748881d5a91669c6a9139a2b0ac68033fe0fd70d5066959251. Only hostile, eligible visible bodies qualify during contact; spectators, creative players and protected targets do not.
- Existing PSH Orb excludes offline, spectator and creative players for placement contact, triggering, and pulses, and checks both target feet and hit center against existing protection. Retain sight, ally/team, invisibility, pet, barrier and damage acceptance rules. Native modeled hitboxes and local zero-damage effect policy are not changed. No build, test, or deployment.

### Wave 129: CallingRift2 spawn terrain

- Maintained AvatarWilds NeoForge working files at base 464ddf68: Calling.java lines 41–44, 82–109 and 269–298 SHA-256 2c8e09aaf368c6d6beb94ba900d48de55ac7984f434f102978d527032f9e03bf; BoundAbility.java lines 184–186 SHA-256 4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702; pinned ability catalog line 55 SHA-256 a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c. Calling, CallingRift and CallingRift2 are distinct; the existing CallingRift2 default portal charge is zero in the maintained catalog.
- The existing PSH charged-variant summoning validates loaded in-height origin, a spawn inside the world border and two passable cells. It checks before starting and before materializing the terror, while preserving the previous no-liquid spawn and protected terrain policy. Invalid spawn still does not debit health. Preserve delay, cast distance, summon types, inputs, recovery, and combat tuning. No build, test, new move, or deployment.

### Wave 130: Calling gate and summon terrain

- Maintained AvatarWilds NeoForge working files at base 464ddf68: Calling.java lines 82–109 and 269–298 SHA-256 2c8e09aaf368c6d6beb94ba900d48de55ac7984f434f102978d527032f9e03bf; BoundAbility.java line 184 SHA-256 4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702. This is the neutral sneak-punch cast, not either primal route.
- Existing PSH Calling checks loaded, in-height origin before its first portal terrain read and closes on origin unload. Each summon needs two passable protected cells, the world border and prior ray clearance. Preserve configured summon count, cast delay, health debit timing, target/damage and recovery behavior. No build, test, or deployment.

### Wave 131: CallingRift original summon clearance

- Maintained AvatarWilds NeoForge working files at base 464ddf68: Calling.java lines 82–109 and 269–298 SHA-256 2c8e09aaf368c6d6beb94ba900d48de55ac7984f434f102978d527032f9e03bf; BoundAbility.java line 185 SHA-256 4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702. Native original rift keeps its random near-owner spawns but checks loaded cells, height, border and two-cell clearance.
- Existing PSH original CallingRift now validates its loaded origin and each candidate's loaded, protected, two-cell spawn space within the border. Keep spawn randomization, owner-centered targeting, health costs, time and effects as configured. No build, test, new move, or deployment.

### Wave 132: CallingRift current-health commitment

- Maintained AvatarWilds NeoForge working files at base 464ddf68: Calling.java lines 86–105 SHA-256 2c8e09aaf368c6d6beb94ba900d48de55ac7984f434f102978d527032f9e03bf. Original primal summoning sees current health and uses the appropriate small/large threshold before deducting its current cost.
- Existing PSH CallingRift fires a cancellable AbilityStartEvent before applying its health payment. Re-read health, max health, and valid cast world after that callback so a stale pre-event snapshot cannot heal the caster or permit a cast whose health is now below its threshold. Preserve current local stamina lifecycle, cooldown rules, and all summon actions. No build, test, or deployment.

### Wave 133: Calling family player target eligibility

- Maintained AvatarWilds NeoForge working files at base 464ddf68: Calling.java lines 310–328 SHA-256 2c8e09aaf368c6d6beb94ba900d48de55ac7984f434f102978d527032f9e03bf; SpiritVitality.java lines 86–94 SHA-256 b0cb47be5969ad8183c2eae73714ff580156ebe0160d77452d0182ef7aee6536; BendingTargets.java lines 25–45 SHA-256 9843cc9b5d6c40748881d5a91669c6a9139a2b0ac68033fe0fd70d5066959251. Valid player summon targets exclude creative and spectator modes before focus selection, in addition to the local hostility checks.
- The three existing Calling forms exclude offline, spectator and creative players from target selection; the original CallingRift also checks at its delayed strike. Keep old team/PvP/protection, local summon characteristics, existing ally policy and targeting geometry. This is not a shared policy rewrite. No build, test, or deployment.

### Wave 134: Alleviate channel ownership

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritHealing.java lines 59–63, 213–219, 261–290, 316–330 and 348–389 SHA-256 ed3fadf262245c24897dda569a50e7ee595d7831ef2bbdbf7f560f1ae391b520; BoundAbility.java line 144 SHA-256 4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702; BendingStore.java lines 39–40 SHA-256 7cb7182843b34883a7650fc2688a4ecb71be618175d79740042e5c8967987eb2. Native alleviate2 is a saved-ID migration only.
- Existing PSH Alleviate pins its original permanent bind and world throughout charge and treatment; switching hotbar slots does not end a still-held channel. Losing the original bind, changing world or target becoming a spectator ends the existing channel. Keep local healing, cleanse, protection/LOS, payer minimum and recovery. No new move, build, test, or deployment.

### Wave 135: Alleviate treatment endpoints

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritHealing.java lines 261–290, 348–378 SHA-256 ed3fadf262245c24897dda569a50e7ee595d7831ef2bbdbf7f560f1ae391b520. Recipient reach requires a loaded, permitted contact; ongoing treatment requires the live caster/target in the original world.
- Existing PSH Alleviate checks loaded, in-height contact and ray endpoints before treating, and rechecks original channel ownership after Bukkit's regain-health callback. Existing line-of-sight, modern potion list, effect caps and health payment remain. No modeled hitbox import, build, test, or deployment.

### Wave 136: Spirit body damage disposition

- Maintained AvatarWilds NeoForge working files at base 464ddf68: CombatPassives.java lines 171–184, 206–242 SHA-256 c63069243a00650d4cd60536690917ce9e8580da8aa61fe44516564cf096c1cc; BendingPassive.java lines 32–34 SHA-256 ddd75071ba8e7820ac55de8298411dcbfe699d58f9c1e07f45e95e51a585f227; catalog lines 115–116 and 293. Each named passive has a real runtime route.
- Pinned PSH Passives.java blob 73e3520efeda5bb55b506e28ccd09b95483432fa lines 27–71 already checks registered enablement and bending/use availability, selects the strongest eligible body fall reduction, and handles light magic and dark ordinary melee separately. Retain owner tuning and Bukkit event cause/order; the native NPC pathway and timing versus non-Spirit fall modifiers are not equivalent by assertion. No code change, build, test, or deployment.

### Wave 137: Damage reaction event stage

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritReactions.java lines 58–89 and 116–136 SHA-256 72ac3e42f3f4d131ff61ae911350b89c278436a985731a86397d77eecabe22c7; BendingPassive.java lines 36–37 SHA-256 ddd75071ba8e7820ac55de8298411dcbfe699d58f9c1e07f45e95e51a585f227. Both react after accepted positive health damage, not raw premitigation values.
- Existing Bukkit prevention (Skyrocket and Shadow) stays on its current mutable damage listener. WishfulThinking and SinisterAura now use a later ignore-cancelled listener and Bukkit final damage for thresholds; only their passive actions start there. Acknowledge Bukkit final damage is not a native post-damage callback. Keep configured chance, effects, and local recovery. No build, test, or deployment.

### Wave 152: Corrupt and Purify held-gesture ownership

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritWaterConversion.java lines 63, 72–102, 180–187 and 202–206, SHA-256 dc5c374ccf22c09524039dbead616403c04f943cf30dc394c0d4352b7588e674. It maintains one conversion session per owner, pins world and selected slot, rejects temporary inventories, and excludes spectator recipients before aim and release.
- Existing PSH Corrupt and Purify now share an exclusive charge session, pin world/slot and original permanent bind, cancel when a temporary multi-bind takes over, and exclude offline/spectator recipients. Retain the current protection, range, conversion and stamina behavior. Native contact details, exact release dispatch and transformations are separate parity work; the two land variants and NPC routes are out of scope. No build, test, or deployment.

### Wave 153: Corrupt and Purify loaded contact

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritWaterConversion.java lines 188–232 and 246–257, SHA-256 dc5c374ccf22c09524039dbead616403c04f943cf30dc394c0d4352b7588e674. It uses loaded, permitted contact and visibility before locking or releasing, and checks loaded particle endpoints.
- Existing PSH Corrupt/Purify now require loaded, in-height caster eye, recipient feet and bounding-box contact before acquiring or maintaining a target. Their preview skips unloaded endpoints. Keep Bukkit LOS/protection and targeting range; disguise hitbox traversal and exact conversion/damage outcome remain separate. No build, test, or deployment.

### Wave 154: Corrupt accepted fallback damage

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritWaterConversion.java, `apply` fallback, lines 258–280, SHA-256 dc5c374ccf22c09524039dbead616403c04f943cf30dc394c0d4352b7588e674. It requires positive, accepted direct damage before Corrupt's fallback slowness or success particles.
- Existing PSH Corrupt now uses the established confirmed-hit pipeline and applies fallback slowness only to a surviving target. Keep the existing payment, recovery, conversion, protection and Purify buff behavior; no new moves, build, test, or deployment.

### Wave 155: Water conversion transformation gate

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritWaterConversion.java `apply`, SHA-256 dc5c374ccf22c09524039dbead616403c04f943cf30dc394c0d4352b7588e674; SpiritWaterTransforms.java, player and ordinary mob permission and callback gates, SHA-256 e844b6ac9d277b4e548751082e48a8665baa6ce5264dd75ea555868494db6e57.
- Existing PSH Corrupt/Purify now use the same configured maximum-health ratio and hostile-target gate for both player polarity mutation and mob replacement. Check gesture, eligibility, health and hostility again after the Bukkit spawn callback before removing the original. Purify's ordinary beneficial fallback still permits eligible non-hostile targets. Distinct NeoForge fake-player, profile revision, modeled spirit, and named mob-spawn policy remain platform-specific; no new feature, build, test, or deployment.

### Wave 156: Water conversion cast-origin and creative eligibility

- Maintained AvatarWilds NeoForge working files at base 464ddf68: BendingTargets.java lines 25–45, SHA-256 9843cc9b5d6c40748881d5a91669c6a9139a2b0ac68033fe0fd70d5066959251; SpiritWaterConversion.java `valid`, `harmful`, and `validRecipient`, SHA-256 dc5c374ccf22c09524039dbead616403c04f943cf30dc394c0d4352b7588e674. It protects the origin and excludes creative players from hostile conversion while distinguishing permitted positive effects.
- Existing PSH Corrupt/Purify now cancel in protected caster origins and exclude creative recipients from hostile effects and permanent polarity mutations. A loaded and otherwise eligible creative recipient may still receive Purify’s positive fallback. Preserve local relation and target-protection checks; no new native training/town rule emulation, build, test, or deployment.

### Wave 157: Corrupt and Purify command help

- Refresh stock descriptions and inputs for the verified held lock, conditional player polarity/mob transformation, and normal fallback effects. Migrate only exact old stock values; preserve administrator customization. Mark both reviewed with explicit platform differences, not full parity. No build, test, or deployment.

### Wave 158: Existing Spirit tether recipient contact

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritTethers.java lines 245–299 and 348–377, SHA-256 987c63d492b555c52efc98955347fc6f22a359b405736fb38f58f1414359d41e. Existing linked recipients must remain visible to the caster and have a loaded, permitted contact point.
- Existing PSH tether recipient checks now reject another world, unloaded or protected body contact, and hidden ordinary players throughout acquisition and ongoing links. Preserve existing local NPC handling, harmful/health-sharing rules and special permissions. This does not port modeled hitboxes, new variants or unrelated NPC behavior. No build, test, or deployment.

### Wave 159: Existing Spirit tether world ownership

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritTethers.java lines 324–342 and 417–431, SHA-256 987c63d492b555c52efc98955347fc6f22a359b405736FB38F58F1414359D41E. Each owner and link remain pinned to their original level, not just to each other's current level.
- Existing PSH tether sessions now pin the original world. Simultaneous world changes cannot preserve a link, and event-time link queries reject it before the next progress cleanup. Keep local bindings, leases, slot rules and current NPC behavior; no new moves, testing, build, or deployment.

### Wave 160: Existing Spirit tether repeat input

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritTethers.java lines 306–322 and 348–369, SHA-256 987c63d492b555c52efc98955347fc6f22a359b405736fb38f58f1414359d41e. Pending charge ignores repeat input. Activation and same-recipient taps each protect the link for ten ticks.
- PSH now uses the shared ability tick for that guard across all five existing tethers. Same-target taps keep the original link and do not restart recovery. Preserve PSH’s configured cooldown gate, area disconnect and replacement routes; activation/sustain payment timing and retarget count are separate follow-ups. No build, test or deployment.

### Wave 161: Existing Spirit tether activation and sustain payment

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritTethers.java lines 324–342 and 348–369, SHA-256 987c63d492b555c52efc98955347fc6f22a359b405736fb38f58f1414359d41e. Existing tethers pay for activation after the hold and target checks complete; sustain applies after the link is active.
- The five existing PSH tethers now defer any configured activation cost until a valid charge completes and pay sustain only while charged. If activation payment fails, no link becomes active and no completion cooldown is added. Existing input, retarget, lease, resource defaults and recovery rules are otherwise unchanged. No build, test, or deployment.

### Wave 162: Existing Spirit tether retarget limit

- Maintained AvatarWilds NeoForge working files at base `464ddf68`: `SpiritTethers.java` lines 306–322, SHA-256 `987c63d492b555c52efc98955347fc6f22a359b405736fb38f58f1414359d41e`. Area reinput cancels after the existing guard. A single-target chain permits 64 changes, then the next eligible tap disconnects before target selection; a same-target tap does not spend a retarget before the cap.
- Existing PSH single-target tethers now carry the count across same-world replacement instances; fresh casts start at zero. Keep the existing area and no-target cancellation, repeat guard, permissions, configured cooldown gate and PSH cancellation cooldown. Activation/sustain, target rules and leases are unchanged. No build, test, or deployment.

### Wave 163: Existing Primal tether recipient selection

- Maintained AvatarWilds NeoForge working files at base `464ddf68`: `SpiritTethers.java` lines 245–260 and 348–351, SHA-256 `987c63d492b555c52efc98955347fc6f22a359b405736fb38f58f1414359d41e`. Primal casts select up to eight visible recipients, ordered by contact-center distance from the caster’s eye. Area links do not recheck line of sight during charge.
- Existing PSH PrimalLightTether and PrimalDarkTether now use the same acquisition limit and nearest-first ordering with Bukkit body centers and line of sight. Preserve configured search radius, existing protected/hidden-target checks, charge and active-link rules, other tethers, and effect defaults. This does not port modeled hitboxes. No build, test, or deployment.

### Wave 164: Existing Spirit tether hotbar preparation

- Maintained AvatarWilds NeoForge working files at base `464ddf68`: `SpiritTethers.java` lines 90–104, 306–322 and 625–629, SHA-256 `987c63d492b555c52efc98955347fc6f22a359b405736fb38f58f1414359d41e`. Initial and replacement preparations pin the selected hotbar slot. An accepted slot change interrupts preparation, but not a formed link.
- Existing PSH tethers now capture the starting slot, cancel windup when a different slot is selected even if it carries the same ability, and recheck the held slot before payment. Keep the existing bound-name check, retarget and release behavior, recovery, and active-link rules; cancellation on editing the original bind after activation is separate. No build, test, or deployment.

### Wave 165: Existing Spirit tether original binding

- Maintained AvatarWilds NeoForge working files at base `464ddf68`: `SpiritTethers.java` lines 631–635, SHA-256 `987c63d492b555c52efc98955347fc6f22a359b405736fb38f58f1414359d41e`, and `BendingBinds.java` lines 438–455. Changing or clearing the pinned bind ends both pending and formed tethers, even when the same ability is still bound elsewhere.
- Existing PSH tethers now end on an accepted edit to their original slot. Preset and other bulk edits are covered when links are queried, sustained or next progressed. Merely switching held slots after formation or using a temporary multi-ability overlay does not replace the original permanent bind. Preserve current protections, payment, cooldown, retarget and lease rules. No build, test, or deployment.

### Wave 166: Existing Spirit tether charge particle boundaries

- Maintained AvatarWilds NeoForge working files at base `464ddf68`: `SpiritTethers.java` lines 296–304 and 381–415, SHA-256 `987c63d492b555c52efc98955347fc6f22a359b405736fb38f58f1414359d41e`. Each windup trail and hoop point is clipped to a loaded location where the cast is permitted.
- Existing PSH tether windup particles now stay in the original world and skip unloaded, out-of-height or locally protected points. Keep the existing particles, timing, recipient rules, active links and visuals; this does not add native particle networking or modeled hitboxes. No build, test, or deployment.

### Wave 167: Existing Spirit tether departure cleanup

- Maintained AvatarWilds NeoForge working files at base `464ddf68`: `SpiritTethers.java` lines 641–645 and 664–669, SHA-256 `987c63d492b555c52efc98955347fc6f22a359b405736fb38f58f1414359d41e`. Owner dimension changes immediately stop their pending and formed tethers.
- Existing PSH tethers pinned to the caster’s departed world now close on the committed world-change event, even if the player returns before the next progress tick. This covers all five existing tethers without changing same-world moves, links owned by another caster, combo-specific cleanup, or existing resource and effect rules. Existing tick/query world guards and logout cleanup are retained. No build, test, or deployment.

### Wave 168: Existing aimed Spirit tether target acquisition

- Maintained AvatarWilds NeoForge working files at base `464ddf68`: `SpiritTethers.java` lines 245–280 and 306–312, SHA-256 `987c63d492b555c52efc98955347fc6f22a359b405736fb38f58f1414359d41e`. Aimed tethers require an in-range, visible recipient before beginning or retargeting the charge.
- Existing PSH SpiritTether, LightTether and DarkTether now check recipient position range and Bukkit line of sight as part of the targeting ray, not only on a later windup tick. Preserve the existing configured range, blocking ray, cancellation and retarget rules, Primal area selection and active links. This does not port modeled hitboxes or native hit ordering. No build, test, or deployment.

### Wave 169: Existing Light and Dark tether shared effects

- Maintained AvatarWilds NeoForge working files at base `464ddf68`: `SpiritTethers.java` lines 53–56 and 437–444, SHA-256 `987c63d492b555c52efc98955347fc6f22a359b405736fb38f58f1414359d41e`. Light and Dark auto-copy only the reference’s 17 selected vanilla benefits, separate from configured tether effects.
- Existing PSH LightTether and DarkTether now use that same Minecraft effect list for automatic copying, and their help distinguishes eligible buffs. Preserve owner-configured effects, current anti-loop checks, durations, potency and health/Primal behavior. Regeneration ownership and removal are not changed. No build, test, or deployment.

### Wave 170: Existing Spirit tether owner capacity

- Maintained AvatarWilds NeoForge working files at base `464ddf68`: `SpiritTethers.java` lines 62–63, 157–176 and 595–603, SHA-256 `987c63d492b555c52efc98955347fc6f22a359b405736fb38f58f1414359d41e`. At 256 simultaneous owners new owners cannot start tether sessions; an owner already represented can still cast a different tether or retarget.
- Existing PSH tethers now apply the same capacity across pending and formed sessions, counted once per caster UUID instead of once per ability or link. Owner capacity frees when the final session closes. No new resource defaults, permissions, effects, or NPC casting behavior. No build, test, or deployment.

### Wave 171: Existing Spirit tether windup clock

- Maintained AvatarWilds NeoForge working files at base 464ddf68: SpiritTethers.java lines 97–104, 313–321, 343–355 and 381–396, SHA-256 987c63d492b555c52efc98955347fc6f22a359b405736fb38f58f1414359d41e. Both initial and retarget windups age in world ticks, and charge-visual timing comes from the same clock.
- Existing PSH tethers now advance preparation and its visual phase using elapsed ability ticks at the nominal 50 ms conversion. Keep the owner’s millisecond ChargeTime values and bounds, permission and target checks, same-target/area behavior, resource rules and existing configured cooldown/recovery. The default 1500 ms corresponds to 30 ticks; lag no longer consumes windup time between ticks. No build, test, or deployment.

### Wave 172 — Spirit tethers, connections, movement and beams

Compared private PSH main `02902c3784d7339698bba6f7e5fae944ce9acb09` with the maintained Avatar Wilds 26.3 working files on base `464ddf68d33467d8c5fb8abb5ef09550a12f065d`. The reference checkout has local changes. The hashes below identify the actual files used. All changes here use PSH and Spigot/Bukkit server APIs. This batch adds no registrations, client mods, resource packs, permissions or stored data.

#### Active paths and decisions

- **Tethers.** `BoundAbility.java` 211–215 and `SpiritTethers.java` 245–280, 306–378, 437–497 and 619–663 correspond to PSH `spirit/listeners/Abilities.onSneak` and `spirit/ability/api/TetherAbility`. The five existing binds reserve other gestures during preparation only. A second start during a callback cannot replace an existing session. Primal selection keeps the configured search box and checks the full link distance before sorting by eye-to-center distance and keeping eight. Light and Dark copy eligible effects for 60 ticks even when the source has fewer left. The borrowed-effect check covers up to 100 ticks. Configured effects, instant-once behavior, cooldowns and the Wave 171 windup clock stay in place.
- **Shared effects.** `BendingBuffs.java` 14–83 informs `spirit/ability/api/SpiritBuffs` and the existing Bukkit potion monitor in `BendingListener`. Each recipient and effect tracks live owners. The strongest request wins, an outside effect takes precedence, and ending one cast releases only its request. Regeneration lasts 100 ticks and refreshes at one tick or less on a tether pulse. Glow, Float levitation and LightSoar resistance last 20 ticks and refresh at ten or less. Bukkit gives snapshots, so PSH checks the accepted change event, effect flags and expected remaining duration. An indistinguishable replacement inside another plugin's callback remains a risk.
- **Health and connections.** `SpiritTethers.java` 466–482, 504–580 and 637–646, `BendingDamage.java` 77–112 and `PrimalLink.java` 128–145 inform `TetherHealthListener`, `TrueConnections` and `TetherAbility.endOwned`. A queued mirror remembers the exact cast and partner, including each direction of reciprocal links. Damage uses the caster through PSH's DamageHandler so immunity, cancellation and mitigation apply. Healing keeps a cancellable regain event. Spigot provides pre-commit values at MONITOR. PSH caps the proposed amount, defers one tick and checks the link again. Death, disconnect, intervening hits, absorption and other plugins can therefore produce different results from a committed health callback.
- **TrueConnections and Primal.** Both live Light and Dark links must reach the same eligible registered recipient. Access and glow share 128 recipient slots, including checks between pulses. Disabled lending, an empty element list, a Primal host or a lost link end eligibility. Glow and slot cleanup run on the next four-tick pulse or module cleanup. PSH checks live membership and per-ability permissions directly. The reference's source-specific temporary-access renewal, owner HUD and follower teleport are still separate. Ending automatic PrimalLink closes the caster's area and single-target tethers. PrimalLink2 retains its existing offer, consent and passenger behavior.
- **Agility and Float.** `BoundAbility.java` 200–210 and `SpiritMobility.java` 57–65, 107–116, 152–174, 211–245 and 258–379 map to the existing seven dash/soar implementations and two Float classes. One agility movement can run per owner, with 256 owners across forms. Float and Float2 share a separate 256-owner budget and may coexist. Aimed alternate dashes launch at dispatch. Neutral keeps its delayed horizontal launch, vertical 0.2, speed and trail. Only neutral and dark dashes play the paired sounds. The former extra Light and Dark dash potion packages are removed. A blocked dash does not start recovery. Soar uses elapsed ticks, converting at 50 ms for millisecond settings. Neutral ends on slot change. Alternate soar keeps the original bind, a two-tick trail cadence and the form's sound pitch. Float2 applies three-tick levitation pulses and stops refreshing on punch or sneak. Float uses the shared effect owner. PSH keeps its protection and loaded-block checks, tuning and two-tick Agility2 punch delay for Skyrocket. The lower Spigot collision sample starts just over 0.3 blocks above the feet. This deliberately differs from the 0.2 center in the reference because a 0.3 radius at that height overlaps solid ground on level takeoff.
- **Light and Dark beams.** `BoundAbility.java` 164–165, `SpiritBeams.java` 110–132, 155–232 and 242–261, `SustainedCast.java` 257–266 and the catalog give a shared 256-owner preparation/channel limit, a preparation window through tick 200 and at most 128 successful targets per beam in a ten-tick re-hit window. PSH gives long custom charges at least 20 ticks to punch after charging. Opposing beams can clash even if a segment ends at its origin. A zero-length segment deals no damage. PSH keeps original-slot checks, hit confirmation, center clearance, local barriers and both protection checks at the clash point.
- **Controls and help.** `BendingBinds.java` 26–51, 58–98, 128–141 and 238–290 and `AvatarWilds.java` 1361, 1365 and 1381 were compared with `BendingListener`, `SpiritModule.registerListeners`, `spirit/listeners/Abilities` and the separate Scale, SelfScale, LightForm and CallingRift2 listeners. Ordinary gestures honor held beam, preparing tether and mobility reservations. Accepted sneak release ends beams and soars, leaving release combos available. Existing active mode controls, wave-first WaterSpout, global WallRun, vanilla use and protection gates stay in place. The stock help migration in `spirit/config/Config.java` replaces only matching defaults. Custom wording remains untouched.

#### Remaining work and verification

- Review remaining Spirit channel and travel reservations, including MomentumExchange, and compare the Primal follow and passenger lifecycles in detail. Queued combos, independent add-on events and programmatic casts can bypass player input dispatch. Original-bind changes for some moves are still observed on progress. Do not infer full coverage from a catalog match.
- Spigot uses ordinary entity hitboxes, server particles and display entities. Modeled contact ordering, reference-only NPC behavior, the mod barrier registry and synchronized client views are outside this batch. The PSH tether range ceiling and owner-tuned settings are unchanged.
- Source comparison only. No build, test harness, gameplay session, server installation or release. Runtime behavior, especially rapid input changes, external potion replacement, reciprocal health links, high concurrency and event cancellation, remains unverified.

#### Reference working-file SHA-256

| File | SHA-256 |
| --- | --- |
| `SpiritTethers.java` | `987c63d492b555c52efc98955347fc6f22a359b405736fb38f58f1414359d41e` |
| `BendingBuffs.java` | `c43693a554a32c01d5ecd17d452573b079ba3af6bfb21a541083714374f2b463` |
| `BendingDamage.java` | `d1378fa0db65364492fcdb2ac0e9c7aca0bc1a480f63438b68bdfebd2e949b34` |
| `PrimalLink.java` | `7b77100c4d95023d5d79db1998789f61190e361072b2b0fbf49fe5405733dce6` |
| `SpiritMobility.java` | `15b8e84e5b672f42da673df4c696cecd91c53f4e4ee71151978a0e21873fdd32` |
| `BendingMotion.java` | `35b3c5809599c86e6b63005a99bd72889482f9a720ecb58a753f6648e0328d20` |
| `SpiritBeams.java` | `96c2dd36debaaa3e1abf858a53c51ab5ceb19cbbdb31dbde1dbb66667c490e5d` |
| `SustainedCast.java` | `09833f287744dd7173bfcdb3499d395c75fc6267ac4eeae1cd5ad9c973846d55` |
| `BoundAbility.java` | `4e8ee1d04cfd31cb9b5faa633c93a9a872248f31f8854ca59245fe916f693702` |
| `BendingBinds.java` | `ef7cc802453b527726c151184886a9d0b90d7dab083413b10595757c8688351d` |
| `AvatarWilds.java` | `7e480cd012f218404fea87f73abd969444e712e6e1eceaf81271e10fb460c129` |
| `ability_catalog.json` | `a38f301c642bdc670f5915154b9e779cd77b57b482a7f071376eab77064f569c` |

### Wave 173 — Spigot behavior and lifecycle audit

The baseline is private main at `8371966af837a28c4751d930d33fa60e3865d48c`. The maintained Minecraft 26.3 reference is the working source at base `464ddf68d33467d8c5fb8abb5ef09550a12f065d`, including working files outside that commit. The catalog hash above still applies. Read `AvatarWilds.java`, `BendingBinds`, `BendingPresets`, `BenderProfile`, `BoundAbility`, `BendingCombos`, the catalog and the implementations named in the table together. A catalog entry alone does not establish a player route.

#### Dispatch and player controls

- PSH remains a standalone Spigot plugin. Only existing moves and the support they need are in scope. No additional moves, Spirit variants, mod libraries, client patches or resource packs are required. Owner-tuned damage, stamina, cooldowns and server overrides remain in control. Game-tick comparisons use 50 ms per tick for settings expressed in milliseconds. Existing stored cooldown deadlines remain wall-clock times.
- `BendingListener`, `ComboManager`, the element input handlers and `SpiritInputs` separate a normal swing, a confirmed hit, main-hand use, held input and release. A reserved gesture cannot also launch a different ordinary move. A successful ending gesture consumes its input. Actual contact wins over guessed aim. Switching a slot and replacing the original binding are distinct operations. Death, disconnect and world change cancel holds without producing release rewards.
- `CoreAbility` keeps 15 same-name implementations accessible by class. CollapseWall, RaiseEarthWall and Ripple serve Collapse, RaiseEarth and Shockwave. BlazeArc, BlazeRing and FireBlastCharged serve Blaze and FireBlast. Soar, DarkSoar and LightSoar serve their Agility families. PaintChangeColor serves Paint. SurgeWave, TorrentWave and WaterSpoutWave serve their parent moves. IceSpikePillar and IceSpikePillarField serve IceSpike. These helpers cannot take over a parent’s registry name. EarthDomeOthers remains the projected recipe under EarthDome.
- Use `/b`, `/b help <ability>`, `/b list`, `/b status` and `/b status feedback`. Feedback is opt-in per session and uses observable restrictions, matching accepted starts and cancellations. It cannot infer every invalid aim or move-specific refusal. Combo hints use distinct required bindings, including alternates, and browsing cannot grant borrowed access. Keep WaterSpout wave-first and WallRun global. Stamina stays on the boss bar. The sidebar preserves other scoreboards, gameplay teams and separate cooldowns. Changes to a child timer update its bound slot and timer rows immediately, even when it lasts less than the ten-tick refresh period. Manual cooldown edits use the same path. Timer-only updates reuse the last region label.
- `BendingPresets` and `BenderProfile.presetNames` reserve the first set for the swap-hands key and validate the entire incoming set. PSH keeps its permission nodes and owner cap. An unavailable move, an intervening bind edit or a reduced limit stops a named load before replacement. The reserved set exchanges the saved hotbar underneath WaterArms or Flight in a single transaction. Successful swaps interrupt the outgoing PSH casts, including WallRun, and leave the vanilla hand event alone. A canceled exchange changes neither set.

#### Shared Spigot behavior

- Water selection checks the first loaded, visible source and its ownership. Finite intake, portable containers, temporary layers and borrowed sources are checked again at use. Ice fields and WaterArms commit at the owning action. Arm anchors, held targets and launched shots have independent lifetimes. Dried blocks and temporary earth track the exact layer or block state before restoring it. Permanent player edits take precedence.
- Movement and damage use Bukkit events. Check adjusted velocities, protected positions, teams and current recipients. Resolve PSH damage from actual health and absorption changes. Attribute deaths at the death event and refund canceled ward charges. Viewer lighting runs on the server thread. Stop owned flight, overlays, projectiles, effects, displays and tasks on exit, reload or disable.
- The five tethers use one owner limit, phased selection and source-aware effects. Support can reach teammates even with PvP off. Permission to share damage is separate. TrueConnections requires both influences on one live recipient. A Primal pair has exclusive ownership, finite lifetime and a distinct consent path. The automatic path leaves a vulnerable body. A denied dismount revokes borrowed access and retries cleanup.
- PSH uses server hitboxes, block shapes, loaded path checks, Bukkit potion events, particles and displays. The native NPC and disguise hitbox systems, arena and relationship services, synchronized client camera, renderer and exact cross-projectile arbitration have no full Spigot equivalent. Scripted summons avoid uncontrolled block destruction and unrestricted AI. A conventional Bukkit event does not reliably expose the final health delta from unrelated plugins. Tether and reactive effects use the closest available observation in those cases. External buffs take precedence when ownership cannot be established.
- Profile reads build detached records. Publish to the current session on the server thread and drain ordered writes before closing storage. Save permanent access separately from temporary grants and borrowed access. Bind saves queue before end callbacks so later edits win. Preserve unknown addon names during automatic cleanup. Compare table and column names literally within the selected database because an underscore in a JDBC metadata query matches any character. A subelement schema upgrade adds a nullable column without rewriting existing profiles. Prefer the current MySQL driver with a fallback for older drivers. Preflight YAML before teardown and report reload success only after completion.

#### Remaining playtests

The automated coverage below leaves these checks for a disposable environment with the intended clients and integrations.

1. Inspect rendered HUD layout, translation wrapping, clickable help, missing-bind hints, animations and the boss bar. Repeat with restricted permissions, disabled worlds and a second scoreboard plugin.
2. Exercise every mode of WaterArms, Flight, SelfScale and LightForm, including interrupted casts, blocked size restoration and a full inventory. Compare motion, steering and effects with a real client.
3. Stress overlapping temporary terrain and potions, long-lived summons at chunk borders, simultaneous tethers, retargeting at capacity and vetoed dismounts. Include reconnects and world changes.
4. Check external protection, damage and addon hooks. Verify MySQL, offline edits, preset imports from other versions and failure recovery with representative disposable data. Verify dependency resolution on a clean machine before release.

#### Verification record

The December 12, 2026 run used Windows 11 x64, Temurin 25.0.5.1+2 LTS, Apache Maven 3.9.9, Node.js 24.24.0 and the Spigot API snapshot `26.3-R0.1-20261123.204233-11`. The plugin targets Java 21 bytecode. The server was Minecraft 26.3 on Spigot `4665-Spigot-bed90fc-227878d`, protocol 777. The Java target and descriptor API level do not establish support for any other server.

| Artifact | SHA-256 |
| --- | --- |
| `ProjectSevenHavens-1.0.jar` | `b42c7b442d8998f1ed3eac529c2226b9ab0afc9d36cbd89fe7f481ceed3a951a` |
| BuildTools `spigot-26.3.jar` | `dfe27886121b411bcb222d4fb5d2adf2b9adc85629db3d3db4474f79a64ee13d` |

The build used a populated, isolated repository and a Maven settings file with no custom repositories. The paths in these commands identify local inputs. See [isolated checks](spigot-validation.md) for the environment and assertions.

```powershell
mvn.cmd -s "$settings" -B -ntp -o "-Dmaven.repo.local=$repo" -l "$log" clean package
node tests/spigot.cjs storage profile
node tests/spigot.cjs owner stamina config packet mobility combat earth projectile water spirit fields
node tests/spigot.cjs profile
```

All 13 suites passed on that JAR. The first 14 runs included a second owner-settings boot. An expanded profile check on the same JAR verified imports across different elements, copying the saved binds beneath a temporary hotbar, and handling a large page number. All 15 server processes stopped cleanly. The config check deliberately produced one malformed-YAML error and recovered. There were no unexpected server errors. Of 76 server warnings, 60 were offline-mode notices on the loopback servers and 16 came from headless player movement. No other server warnings were observed.

Maven reported invalid metadata for the provided Saber-Factions 2.4.0-RC and RedProtect-Spigot 7.7.2 APIs. The isolated cache lacked transitive POMs for `bcprov-jdk15on` 1.63 and `spigot-api` 1.16.2. The build used the pinned 26.3 API. Java also warned about Maven’s use of `sun.misc.Unsafe`. Verify a cold build and the live integrations separately.

- The short source timer previously failed to appear when it was added. The same assertion now passes, including overlapping timers and immediate removal. The packet clients checked `/b` commands, help, board contents, the stamina boss packet, AirBlast, Agility2 Dash and Soar, a rejected repeat Dash, Float2 and SpiritStruck.
- A saved set with one forbidden slot previously replaced the other binds. It now leaves the bar intact. Profile checks cover a nested edit, the offhand set, a lowered limit, stored deadlines, reload and reconnect. A separate SQLite upgrade retained an existing row and its grants, created `psh_board` and `psh_presets` even with similarly named tables present and preserved those tables.
- The Spirit fixture observed initial and retarget recovery on tick 30 at the default 1,500 ms. It checked the old endpoint during retargeting, removal on bind loss, friendly healing, damage restrictions, temporary access and both Primal link modes. This fixture uses Bukkit events and PSH calls with two connected players.
- The shaded JAR contained the descriptor, notices and licenses. No test classes were packaged. The remaining playtests above still apply.

### Wave 174 — November 18 plugin behavior

This pass starts at `bd955636b17b0b99a3c6ed0be083e008d85d7fdd`. The [November port record](november18-parity.md) identifies the installed plugin, summarizes the changed paths by family and lists the defaults refreshed on upgrade. Shipped moves, the public command, player saves and existing permission and protection hooks remain the boundaries. The [verification section](november18-parity.md#verification) separates the results on the new artifact from the Wave 173 baseline.

### Waves 175 and 176 — shared sourcing and ability review

The [player controls](november18-parity.md#watermanipulation-grass-and-rapidpunch) and [cross-ability review](november18-parity.md#december-12-cross-ability-review) describe selection under grass, finite plant costs, prepared and moving shots, counted hits, and corrections to the existing families, commands and support code. The comparison follows the dispatched sessions in the November plugin. An entry in the source inventory does not imply a playtest.

### Wave 177 — immediate turns on Spigot

Use the last accepted turn from this tick for directional casts when the player's head still faces the previous direction. The [Spigot input notes](november18-parity.md#turning-and-casting-in-one-tick) explain the live eye, body-facing check and limitations. The [verification record](november18-parity.md#verification) separates the first release candidate, immediate-turn reproducer and follow-up checks.

### Wave 178 — reusable ice and layered snow in Spigot source

December 12, 2026. The owner requested reusable ice for all eligible Water draws, overriding the ordinary finite cost in the November Paper reference. `WaterSourceVolume` keeps physical ice out of the dry-cell plan. The casting paths keep ownership and explicit thaw separate from gathering. `BlockSource`, `EarthLayers`, the terrain movers and the affected ground abilities now distinguish snow layers from snow blocks and powder snow. See [the controls and terrain rules](november18-parity.md#reusable-ice-and-earth-under-snow).

The Wave 179 build includes these ice and snow changes. Their regression scenarios have yet to run.

### Wave 179 — November controls and moving effects

December 12, 2026. See [Wave 179 source changes](november18-parity.md#wave-179-source-changes) for controls, settings, owner overrides and remaining Spigot differences. The reference is the November 18 Paper plugin. All implementation is in the existing Spigot project.

- Follow `OriginalTorrent` through launch, steering and contact. Keep ordered samples independent of the visible blocks in `Torrent`, count each cell once in `TorrentWave` and let steering ignore the shot's own water. Apply the same ownership principle to WaterManipulation and IceSpike. Separate independently blocked rays, strands, volley members and displays in the other affected families.
- Follow the November source and timing changes for IceBlast, IceSpike, WaterArms, WaterSpout, IceWave, WaterManipulation, Surge, FastSwim, Lightning, Blaze, Combustion and Flight. Keep reusable ice and layered-snow earth from Wave 178.
- Route combo acceptance through the current input. Include the operator shortcut for eligible recipes, effective passive status and the saved offline bending toggle. Keep automatic tether links outside manual slots.
- Carry over tether effect duration, mirrored health timing, automatic spectator follow, exit recovery for the consent link and damageable pursuing summons. Preserve server protections, caster restoration and cleanup. External monitor vetoes can still defer mirroring. Simultaneous Warden darkness pulses can lack an unambiguous source on Spigot.

The [Wave 179 build and startup record](november18-parity.md#wave-179-build-and-startup) covers packaging and plugin enablement on Spigot 26.3. Isolated checks and gameplay verification remain outstanding for this build.
