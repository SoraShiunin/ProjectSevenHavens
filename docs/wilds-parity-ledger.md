# Wilds → ProjectSevenHavens parity ledger

The [current guide to the 96 new moves](ability-guide.md) lists controls, names, branches and costs. The [Wilds checks](../tests/wilds/) exercise those moves on the packaged plugin. The earlier roster and wave notes below record what was available at each stage of the port.

Scope: registered, executable Wilds prototype abilities across Spirits, Fire, Water, Air, Earth, Chi, and Avatar. Source of truth is each module's active catalog and selected session, not uncalled builders or class names. PSH-only abilities stay available unless removed by the maintainer. Record differences in input, permissions, behavior, tuning, region rules, and help; avoid silently changing administrator-authored settings. Debug-only and disabled entries are tracked separately.

Evidence states: **source-mapped**, **ported**, **registered on Spigot**, **gameplay verified**. A build or startup alone is not gameplay verification.

## Spirits

| Roster | Ported and registered in the current test wave | Present in PSH; compare active selected Wilds behavior | Still missing |
|---|---|---|---|
| Neutral (22) | EnergyScreech, Float2, SpiritTether, Agility2, MomentumExchange, SelfScale, Scale, Vortex and Skyrocket (behavior updates) | SpiritStruck, SpiritualBody, Agility, Float, EnergyVeil, Vanish, Levitation, Phase, Paint, Calling, Possess, Swap | TrueConnections |
| Light (22) | LightDome, Wish2, EnergyTransfer, LightBarrier, Lumen, LightTether, RadiantCorruption (recipe and field update) | LightBeam, Wish, LightAgility, Orb, EphemeralBody, Safeguard, Shelter, LightShot, Alleviate, WishfulThinking, Rejuvenate, Sanctuary, Enlightenment, Awakening, Afterglow | LightForm |
| Dark (20) | PredatorStance, HuntStance, Sap, MaliceStance, Overtake, DarkTether | DarkBeam, DarkAgility, EtherealBody, Shackle, Strike, Intoxicate, SinisterAura, Berserker, Infest, Pandemonium, Nightmare, Shadow, Onslaught, Corruption | No missing names from active catalog; behavioral reconciliation is incomplete |
| Primal (7) | PrimalLightTether, PrimalDarkTether | CallingRift, Exchange | CallingRift2, PrimalLink, PrimalLink2 |

The four roster counts refer to the current source-mapped active names, not necessarily every castable variant on player servers. Legacy implementations and hidden charge phases are not counted as duplicate binds. Vortex vector math and EnergyScreech cone geometry have focused checks; player encounters remain unplayed in the harness.

## Non-Spirit catalogs

Air 52, Earth 64, Chi 26, Avatar 10, Fire 52, Water 68 before disabled/admin filters. Existing comparison CSVs are leads, not proof of parity. FireSki and WallRun retain the owner's original activation and the requested global WallRun behavior; Mend is ported and registered. Alias examples: IceSpikeBlast/IceSpikePillar/IceSpikePillarField are IceSpike implementations; BlazeArc/BlazeRing are Blaze; do not make competing binds just because the filenames differ. Next lightweight Fire ports: FireBreath and FireShots. Rainbending and WaterAffinity/Hydrojet must share a provenance-aware water reserve rather than granting placed blocks or water bottles.

## Next dependency work

- LightForm needs a native mode selector with owned slot overlay and cleanup for all seven phases.
- SelfScale and Scale need bounded transient size modifiers, room to restore the previous body dimensions, retries rather than trapping the player, and cleanup for death, disconnect, world change, reload, and disable.
- PrimalLink and PrimalLink2 need temporary capability grants and ownership/consent restoration, not permanent or global permission changes. TrueConnections must use its narrower basic-element lease.
- CallingRift2 needs event ownership and safe summoned-mob cleanup: no uncontrolled vanilla terrain, projectile, or loot effects.
- Canonical Orb and Intoxicate using selected Wilds variants staged independently; integrate defaults/help with the existing server configuration migration.

## Wave 2 checkpoint

Registered and documented on isolated Spigot 26.3: FireBreath, FireShots and MomentumExchange. Canonical existing moves updated to their active Wilds sessions: Orb (enemy proximity only), Intoxicate (aimed repeating pulses), Alleviate (aimed health exchange or self), and Shackle (short through-cover movement restraint). Removed MomentumExchange from the missing queue. All Wave 1 registration/help checks still pass. Exact cooked JAR SHA-256 is listed in the delivery manifest. Still need player casts, timings, effect cleanup, movement, damage and permissions behavior tests. Native Shackle mob damping and FireShots shield integration differ from the Wilds server's dedicated mob-movement and projectile-reflection APIs.

## Wave 3 checkpoint

RadiantCorruption now uses the selected Wilds Lumen recipe (punch twice, tap Sneak), its growing stationary field and tick-based duration, with updated help and target checks. Retains administrator-tuned cooldown, damage, duration, and radius. Bukkit damage handling and product-wide Stamina remain integration differences; no player casts verified yet.

Agility2 now separately registers with Wilds punch dash and sustained hold-Sneak flight, distinct recovery clocks and documented neutral Spirit permission. Agility stays registered. Both new checks (Agility2 help/permission and actual RadiantCorruption recipe) plus earlier regression assertions pass on isolated Spigot 26.3. Skyrocket still needs its separate selected Skyrocket2 session: vertical launch, unbound dive input, downward steering and protected earth-only landing impact.

Skyrocket now uses the active Wilds Agility2 double sneak-tap then punch recipe. It launches vertically, responds to unbound punch/sneak once airborne, automatically dives after 12 ticks, and only ruptures eligible temporary earth on landing. Replaced the old forward jump and indiscriminate block loop. The recipe and horizontal vector helper checks pass; player casting, landing damage, terrain restoration and fall cancellation in live gameplay are still unverified.

## Wave 4: size abilities

Integrated TemporarySpiritSize without registering or enabling SelfScale. Live disposable Spigot 26.3 mob probe verified extension of native scale, shrink after growth, exact restoration of another modifier and the base, refusal to grow into a solid overhead block, protection rejection, rollback from beneath a low slab, and absence of PSH's modifier in the native serialized entity snapshot. This is not a player logout/rejoin test. Keep activation unavailable until ownership/recovery lifecycle and all seven controls are integrated.

Added and wired UUID-scoped SelfScale size ownership with guarded restore, retry, death, quit, rejoin, world-change and disable listeners. Still no SelfScale cast exposed. Build and earlier isolated Spigot registration checks pass; live client lifecycle needs direct coverage.

SelfScale registered in the candidate with the seven equivalent slot controls (action bar instead of replacing actual binds). Exit and EnergyRelease wait for a successful body restore; movement and health are transient owned attributes. The exact seven-slot order, permissions, help and cleanup listener registration passed on isolated Spigot 26.3. No connected-player casting, relog, or multiplayer impacts verified yet.

Scale can permanently grow or shrink ordinary mobs (0.5x to 2x), one step per hit, with health, food and Stamina costs. Real mob checks verify both kinds of resize, ability-owned modifiers, base and unrelated modifier preservation, stale update rejection, lower clamp, boss exclusion, and serializing a permanently scaled mob vs a temporary change. Spigot confirms both new abilities have separate names, permissions and help. Player-originated aim/attack, relog/restart recovery, and multiplayer damage still need client testing.

## Wave 5 staging: Shelter and LightShot

- Shelter follows the registered Shelter2 session: immediate aim and bounded retargeting, separate self and recipient recovery, recipient damage checks, and directional vanilla arrow interception. The isolated Spigot 26.3 proof covered help, the listener, and four arrow trajectories. Player casts remain unverified.
- LightShot follows the registered LightShot2 session: sneak then punch, eye-height launch, health cost with a two-health reserve, and an exposed spherical burst on impact or range expiry, even for the caster. Grants Regeneration, Resistance, and Health Boost at level I. Bukkit swept block ray and AirShield integration remain native approximations. Exact-server proof covered stock help, registration, and the health-cost boundary; effect delivery and impact still need live-client coverage.

- Awakening: canonical Alleviate double tap-sneak/punch recipe verified in isolated Spigot 26.3. Replaced instantaneous multi-hit scanning with one swept finite beam at a time per fire interval, rotating shooters, first-hit damage/healing, Bukkit heal cancellation, and cleanup of the owned plant snapshots and stationary summons. Added deterministic bounded summon placement on the Wilds cadence, protected line-of-sight plant sampling, and paired plant restoration. The isolated proof checked all 64 possible placement coordinates and all configured native summon classes, not actual player casts or physical plant restoration.

## Wave 6: LightForm

- Implemented the selected LightFormSession in the Bukkit candidate: four independently returning fragments and the seven hotbar modes, with saved binds untouched, stamina and recovery controls, bounded native shot collision, and caster effect cleanup. Uses protected particle visuals in place of Wilds display entities, Bukkit potion effects, and native healing/damage events. This source increment was not built or tested at the owner's request.

- TrueConnections: source-ported the automatic two-link condition. Both charged tethers must reach the same live recipient (their owners need not be the same, like the current Wilds registry). Only basic active moves the recipient already has server permission for can pass the temporary element check; no stored element, permission, spectator override, or subelement is granted. Native checks still decide whether the move can run. Primal avatars still need separate merge and precedence work. No build or test run per owner.

- CallingRift2: independently ported beside the original CallingRift. Small punch and large sneak entry, large 75% health threshold and 60%-or-base cost, two-health reserve, one owned terror, protected target selection and teardown. Bukkit adapter uses a stationary native body with no vanilla attack AI or loot, using protected caster-attributed attacks rather than uncontrolled native Wither/Warden effects. No build or test run per owner.

- PrimalLink / PrimalLink2 in progress: staged shared, transient body and capability ownership in the isolated candidate. Not wired or enabled yet. Next: separate automatic/consent admission, exact triple-target validity, caster interaction restrictions, target grants, and both participants' cleanup lifecycle.

- PrimalLink and PrimalLink2 wired as distinct casts: same-owner triple tether auto-follow vs explicit gesture offer and exact recipient right-click. Owned gameplay-only element admission follows existing server ability permissions. Cleanup covers expiry, either participant sneaking, disconnect/death, world changes, teleport and passenger dismount. Native follow does not cross solids or protected locations and remains close-range; switching off a tether slot reserves a choice between modes. The Primal link does not create permanent permissions or grant abilities not registered in PSH. No build or test run per owner.

- Calling canonical overlap: applied Calling2's coordinated focus, a 15-tick portal and tick-based summon lifetime, two-health reserve, no loot, and caster-attributed controlled strikes. Native Vex display bodies use bounded local pursuit with region/terrain checks rather than vanilla AI. Kept owner-tuned existing ability costs and settings. This increment was not built or tested.

- Rejuvenate and Infest: completed the selected OriginalSpiritFields targeting, including exact hostile classes, cube intersection, protected visible recipients and an independent caster pulse. Retained the correct full sneak-tap recipes and configured effects. Infest roots are hidden when endpoints are disallowed; the help now distinguishes monster resistance from Dark Spirit offensive buffs. Not built or tested.

## Wave 12: existing fire abilities

- FireJet: the standard jet now tapers from full to half configured thrust over its normal duration, as in the selected Wilds session. JetBlast and JetBlaze keep full configured combo thrust. The existing Bukkit swept-body checks already cover terrain clearance and were retained, along with duration and Avatar State extension, flight ownership and region gates. This is a thrust port, not a change to FireSki or combo gestures.
- Illumination: source match for the core free-hand light lease, darkness threshold, movement refresh, finite duration and active punch toggle; no edit. Keep the optional PSH passive mode and owner settings.
- No new moves, build, test, or deployment in this increment.

## Wave 13: existing water abilities

- WaterBubble: punch and sneak now refresh the same bubble in the same world, even while it shrinks. Punch duration uses game ticks while honoring the existing millisecond setting. Old-world leases are released before a new cast, and the expanding bubble does not load neighboring chunks. Retained the existing permission checks, source protection, and owned restoration.
- FastSwim: no change to the matching player behavior (hold sneak in water, avoid overriding other movement and sneak casts, check clearance, gate speed and per-hold recovery). The Bukkit passive remains input-driven rather than keeping an idle session.
- No roster changes, build, test, or deployment.

## Wave 14: existing air abilities

- Tornado follows the selected Tornado2 behavior for the 20-tick ramp, wider funnel at its base, inward spiral and upward carry. Standing close to the base lifts the caster vertically rather than pushing them toward their crosshair. Kept configured dimensions, steering and the Bukkit protection and ceiling checks; kept the native eligible-projectile filter and visuals.
- No roster changes, build, test, or deployment.

## Wave 15: existing earth abilities

- EarthArmor: selected Wilds timing for armor expiry and wall recovery now follows game ticks while honoring existing millisecond config. The wall rejects footprints outside loaded terrain before charging stamina. Preserved the finite shield, two-block formation, wall lease, and sneak-punch dismissal.
- Extraction: selected original metal/quartz and golem-nugget behavior is already present; keep the native inventory/terrain journal and permission hooks.
- No roster changes, build, test, or deployment.

## Wave 16: existing chi abilities

- SwiftKick uses the selected SwiftKick2 airborne strike condition on input and impact, replacing the older air-block-underfoot heuristic. It is an attack, not a sneak cast. Existing damage, chi-block settings, range protections and optional native knockback remain.
- QuickStrike already follows the selected single-target impact behavior and only rolls chi block after damage connects. HighJump already has the four maneuvers and separate recovery mode; the configured shared-cooldown compatibility mode stays.
- No roster changes, build, test, or deployment.

## Wave 17: existing Avatar ability

- AvatarState uses the selected Wilds session's tick-based lifetime. The optional native proportional cooldown now uses the same elapsed-time basis, while preserving the player's existing toggle, messages, effects, and server settings.
- No roster changes, build, test, or deployment.

## Wave 18: existing AirShield

- AirShield uses tick-based held duration and calculates its optional early-release cooldown on the same basis. Extinguishing is restricted to loaded cells with current permission; it respects the native block-break veto and does not edit temporary blocks owned by another effect. The established Avatar toggle, growing barrier, projectile rules, and spiral push remain.
- No roster changes, build, test, or deployment.

## Wave 19: existing WaterSpout hop

- WaterSpout's existing sneak-and-punch hop now uses the selected Wilds motion cap and checks the head and feet travel path before applying velocity. An obstructed hop ends the spout as before, but does not spend the hop-specific cooldown. The wave's click priority, steering, and speed taper stay unchanged.
- No roster changes, build, test, or deployment.

## Wave 20: existing AirScooter

- AirScooter now samples ahead from the center of the supporting block, as in the selected Wilds ride. The initial speed grace and optional duration use game ticks; ground probes stop at world bounds and never load a neighboring chunk. The existing takeoff, optional sitting, fall protection, and ending gestures stay.
- No roster changes, build, test, or deployment.

## Wave 21: existing FireJet cancel

- Punching again cancels an active regular FireJet. The existing FireSki handoff has first refusal, and cancellation waits for the already queued combo so a newly attached JetBlast or JetBlaze is not cut off. Combo-only carriers keep their own lifecycle. No bind or recipe changed.
- No roster changes, build, test, or deployment.

## Wave 22: existing AirSpout

- AirSpout now shares a single bounded solid-or-water ground sample across each tick and ends when the caster enters a protected location, as in the selected Wilds AirMobility ride. Ground and eye probes stay in loaded chunks and within world height. The punch toggle, jump/sneak height controls, legacy flight fallback, cooldowns and server settings remain. Wilds' custom sprite still uses native particles on PSH.
- No roster changes, build, test, or deployment.

## Wave 23: existing Shockwave

- The selected Wilds Shockwave uses game-tick charge timing, 32 ring rays or seven cone rays, and hits only targets close to the earth surface vertically. The matching PSH ability now follows that behavior in the native display mode. Ground checks use loaded, permitted earth before stamina is spent and along the wave. Kept configured cone angle, damage, fall threshold, protections and the optional legacy real-terrain emitter.
- Selected FireWheel already has the growing ring, bounded steer, acceleration and one-hit behavior; keeps native permission and ignition settings. No FireWheel change.
- No roster changes, build, test, or deployment.

## Wave 24: existing FireManipulation

- FireManipulation follows the selected drawing session's tick-timed ribbon and 20-tick locked stream after releasing Sneak. Stream movement checks defenses along quarter-block steps, and snow and sponge checks share the reference 128-cell budget per tick within loaded terrain. Retained the existing native drying protections, costs, tunable values, and cooldown ownership.
- Wilds' InnerWarmth, SuperHeat, FieryCalm, FieryRage, Boil, and Evaporate are not implicitly part of PSH HeatControl; no new binds or effects from those distinct definitions were added.
- No roster changes, build, test, or deployment.

## Wave 25: existing EarthSmash

- EarthSmash now counts charge time, the lifted boulder's age, and riding time in game ticks, matching the selected Wilds session and preserving the existing millisecond settings. Taking a boulder over keeps its age; a new ride starts its own timer. Caster permissions, movement and terrain ownership stay unchanged.
- No roster changes, build, test, or deployment.

## Wave 26: existing LightBeam and DarkBeam

- The selected LightBeam and DarkBeam now sweep for terrain and shield defenses, require a clear line to each target, and ignore released, offline, or empty opposing beams during clashes. DarkBeam dispels only when damage lands, rather than stripping effects on an immune or cancelled hit. Kept native range, controls, damage settings, and clash presentation.
- No roster changes, build, test, or deployment.

## Wave 27: existing HealingWaters

- HealingWaters maintains its owned regeneration on the current recipient even at full health, like the selected Wilds session. Its cleanse uses the same permission and protection rules for the caster and someone they target; active Smokescreen blindness is preserved without skipping other harmful effects. Kept natural and portable water rules, cost, existing effect ownership and configurable pulse timing. Did not add a Rainbending reserve producer.
- No roster changes, build, test, or deployment.

## Wave 28: Chi source overlap

- RapidPunch already keeps its initial target, checks melee reach and visibility for each strike, swings before each hit, stops if damage is denied, and applies Chi blocking only after a hit. It has a one-tick default strike cadence with a native configurable interval. No port change.
- The selected WarriorStance is the damage-multiplier variant, not the original potion stance. PSH's default already uses 1.5× outgoing and 1.2× incoming damage with punch-to-toggle and mutual stance replacement. The optional native potion setting and independent stamina balance stay intact.
- The selected Wilds Smokebomb, NinjaStance, Camouflage and Dodging are distinct IDs, not alternate names to enable through existing Smokescreen, WarriorStance or AcrobatStance. No move was added or renamed. No builds or tests were run.

## Wave 29: existing Torrent

- Torrent's launch counts only landed hits and uses tick-based per-target spacing without overwriting vanilla damage immunity. The forming arc applies its reference angled horizontal deflection only after damage lands; both horizontal axes now work, and same-column contact cannot produce invalid movement. Kept configured damage, Avatar scaling, water source and freeze rules, and the original gestures.
- The separately defined Surge2 and selected WaterPulse names are not substitutes for the existing Surge and Torrent. No new moves, build, test, or deployment.

## Wave 30: existing Vanish

- Vanish now drifts along the player's aim while hidden, within the configured maximum radius and permitted body clearance. Releasing Sneak or reaching the charge window's duration attempts a clear-path blink. The configured low-health distance reduction is evaluated when blinking, and fire resistance is owned by the active concealment instead of a separate lingering potion. The existing controls and fire-extinguish setting stay in place.
- No roster changes, build, test, or deployment.

## Wave 31: existing Swap portal contact

- Swap's portal starts at eye height and sweeps through loaded terrain. Blocks and applicable shields stop it. The closest eligible contact on the segment is resolved immediately, without a delayed target latch. Existing clear-destination, vehicle/passenger and teleport rollback guards stay. The selected same-bind volley is not in this increment.
- No roster changes, build, test, or deployment.

## Wave 32: existing Catapult

- Catapult charge stages now run on game ticks while honoring the existing StageTimeMult setting. The launch affects entities whose hitboxes intersect the selected two-block cube. Earth source and chain probes reject out-of-bounds, unloaded or protected terrain. Maintained the native launch sweep, angle, cooldown, terrain restoration and configured costs.
- The separate sneak-and-punch Swap volley remains excluded as a newly exposed alternate mode. The normal single portal stays ported.
- No roster changes, build, test, or deployment.

## Wave 33: existing EarthTunnel

- The fixed-axis drill and existing two-by-two punch burst remain. Drill interval and the 24-tick stacking burst boost now use game ticks; a successful burst makes the next drill step immediately eligible. The tunnel starts from the aimed block's center and skips ores and protected utility blocks. Excavation verifies world height and loaded chunks before inspecting drill, burst or plant-cover blocks. Kept native stamina costs, restoration, and configurable loot options.
- No roster changes, build, test, or deployment.

## Wave 34: existing EarthGrab

- EarthGrab's fixed-heading pulse follows the selected two-block ground profile and uses hitbox contact within a one-block cube. Terrain and target support must be loaded and permitted. Releasing Sneak ends drag even while airborne; crop and loose-item scans stay in loaded terrain. The existing default Slowness, optional native movement trap, crop caps, configured values and pickup-arrow restrictions remain. The separately defined EarthGrab2 was not added.
- No roster changes, build, test, or deployment.

## Wave 35: existing LavaFlow

- The sneaking pool expands once per game tick, not once per scanned row. Integer cells keep the pool centered and its safe platform intact. The punch-to-melt front grows outward after the configured warmup; melt and cooling timing follow game ticks. Loaded terrain probes stay within world height. Native cleanup, owned lava contact, cooldown settings and the optional natural-flow setting are preserved. No LavaFlow2 bind was added.
- No roster changes, build, test, or deployment.

## Wave 36: existing AirBlast

- The selected original gust now uses bounded hitbox contact, exits at its configured reach, and checks loaded terrain before movement and contact traces. Zero push no longer attempts a vector angle, and throwing from a selected origin does not extinguish the caster. Direct targets retain extinguish and existing wall-impact attribution. Kept native cooling, switch settings and the AirBurst adapter; AirSuction is a separate comparison.
- No roster changes, build, test, or deployment.

## Wave 37: existing AirSuction

- AirSuction's original aimed pull now stops at the selected point's one-block arrival zone and cannot sample beyond unloaded terrain or pull through solid cover. The pull uses hitbox contact, ignores non-gameplay display entities, and avoids invalid vectors when momentum cancels. It retains fall-distance relief and extinguishes targets without extinguishing the caster. Existing door-only utility, stamina settings and wall-impact behavior stay.
- No roster changes, build, test, or deployment.

## Wave 38: existing WaterManipulation

- The original stream checks a bounded hitbox on its damaging flight, not during the initial lift. Each potential target still needs hostile contact, a clear path and permission. Travel stops at unloaded or out-of-height terrain before reading the destination block. Retained existing water sourcing, redirect input, cooldown, damage attribution, recovery and temporary trail mechanics. WaterManipulation2 and NPC adjunct sequences were not added.
- No roster changes, build, test, or deployment.

## Wave 39: existing EarthBlast

- The selected Wilds catalog uses the hover-source implementation under the same EarthBlast ID. Its flight now checks permitted, loaded terrain and shields along each movement step and stops at the remaining configured range. The existing hit still applies directional knockback and lava burn on accepted damage. Retained the native source restoration, costs, visual toggle, and opt-out legacy rising path. No new bind or variant was enabled.
- No roster changes, build, test, or deployment.

## Wave 40: shared EarthDome ring construction

- EarthDome and EarthDomeOthers already use the selected two staggered rings, exposed ground and the existing shared cooldown. Their shared ring builder now rejects unloaded candidate columns before block lookup and bounds height and source depth to the world limits. Existing safe-shift validation, permissions, live combo IDs and stamina handling stay in place.
- SandBlast, SandBlast2, EarthLine and EarthShard were not present in the frozen roster and were not added. No builds, tests, or deployments.

## Wave 41: existing FireShield

- The selected FireShield already has the eye-centered sphere and forward disc, fire-only blocking, visible ignition and drying. Bounded the target scan and aligned terrain drying with the loaded spherical footprint. Shield interception now skips protected or unloaded centers. Preserved native gestures, ignite setting, cooldown and FireShield2 exclusion.
- No roster changes, build, test, or deployment.

## Wave 42: existing Suffocate

- The selected channel already matches the nearest visible target, Avatar multi-target, independent pulses and interruption recovery. Charge now follows game ticks while respecting the native millisecond setting. Initial aim stops at unloaded or out-of-height terrain. Existing stamina, immunity, bind and target-loss rules stay. Suffocate2 was not added.
- No roster changes, build, test, or deployment.

## Maintainer handoff: frozen-roster behavior pass

- The later behavior-only scope supersedes the earlier missing-ability table and dependency wishlist above. Separate IDs, inactive variants, new bindings and mechanics that require them were excluded. Existing legacy toggles, player data and the live server were not replaced.
- This is a source handoff, not certification of every mechanic or a new release. Build and playtest private main before distributing a new JAR. Start with Combustion activation on Spigot 26.3, the WaterSpout left-click wave, passive off/on, and the changed projectiles against cover and protected terrain. Then try Spirit combos and interrupted/long-running casts under normal player permissions. Reuse earlier gameplay findings only for the snapshots they covered.
