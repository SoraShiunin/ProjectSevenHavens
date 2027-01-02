# Isolated Spigot checks

Use the [simulation runner](../tests/spigot.cjs) to check a local ProjectSevenHavens **2.0.1** JAR on a private test machine. Each run checks one host platform and one Spigot build. Linux x64 with glibc remains untested.

Each suite gets a new directory under `target/spigot-checks-*`, a distinct loopback port and a disposable flat world. The checks can change inventories, permissions, terrain, health and SQLite records. Never point them at a live server or copy in real profiles or worlds.

## Prerequisites

- Use **Windows x64 or Linux x64 with glibc**, an x64 JDK 25 with `java`, `javac` and `jar`, and x64 Node.js 24 with the built-in `node:sqlite` module.
- Place the packaged plugin at `target/ProjectSevenHavens-2.0.1.jar`. Both native libraries must be in the JAR even if you run the checks on just one OS.
- Supply an existing test `eula.txt` from an operator who has accepted the Minecraft EULA. Its only nonblank, noncomment line must be `eula=true`. The runner copies the file unchanged.
- Supply one of the following trusted Spigot **server JARs**. The runner matches the SHA-256 of the entire distribution before starting a server, selects the client protocol automatically and checks the Spigot banner at startup. A different build of the same Minecraft version can have a different hash.

| Minecraft | Spigot build | Protocol | Server JAR SHA-256 |
| --- | --- | --- | --- |
| 26.3 | `4665-Spigot-bed90fc-227878d` | 777 | `dfe27886121b411bcb222d4fb5d2adf2b9adc85629db3d3db4474f79a64ee13d` |
| 26.4.1 | `4682-Spigot-1e5f116-0b284fe` | 779 | `0e63d4b974baeb30238d8db9aecba9249b0d5066e2917359b62575621cb5c8af` |

### Packaging from source

If you already have the packaged JAR, skip to [Run](#run). Otherwise follow the [build guide](maintainer-guide.md#build) to set up Python, Blood 0.0.30 and Maven 3.9.9.

1. Run `python build.py native` from the repository root on Windows and Linux at the same revision.
2. Collect `target/native/havens.dll` from Windows and `target/native/libhavens.so` from Linux in the same `target/native/` directory on the packaging machine.
3. Run `python build.py package` there to produce `target/ProjectSevenHavens-2.0.1.jar`.

## Run

From the repository root, set these three environment variables in the shell that will run Node. This PowerShell example uses 26.4.1.

```powershell
$env:JAVA_HOME = '<path to JDK 25>'
$env:PSH_TEST_SPIGOT = '<path to spigot-26.4.1.jar>'
$env:PSH_TEST_EULA = '<path to accepted test eula.txt>'
node tests/spigot.cjs
```

In a Linux shell, use `export` for the same variables.

```sh
export JAVA_HOME='/path/to/jdk-25'
export PSH_TEST_SPIGOT='/path/to/spigot-26.4.1.jar'
export PSH_TEST_EULA='/path/to/accepted/test/eula.txt'
node tests/spigot.cjs
```

A complete run schedules **19 suites and 21 server starts** for one OS and one server JAR. Only `owner` and `recovery` restart, each in its original directory on the same port. To check another Spigot build, change `PSH_TEST_SPIGOT` and run again. To check the other native library, use the same plugin JAR on the other OS.

| Command | Scope |
| --- | --- |
| `node tests/spigot.cjs packet water elements` | Run just the three named suites. |
| `node tests/spigot.cjs wilds extended` | Run the two ability groups separately, each in its own world. |
| `node tests/spigot.cjs badsettings blockedlibrary` | Verify explicit startup refusals. |
| `node tests/spigot.cjs projectile earth full` | Queue the two named suites first and run every other suite once. |

### What the runner sets up

Before booting, the runner inspects both native file headers and prints SHA-256 hashes for Spigot, the plugin and the host library. It compiles the selected Java fixtures separately with `javac --release 21` against PSH and the libraries in the supplied Spigot JAR.

Use the [default Java 25 native access policy](maintainer-guide.md#runtime) for ordinary startup checks. A native access warning alone is expected and does not indicate a failed load. On a normal boot the runner requires the Blood integration **0.5.1** to report the host platform and a positive gameplay function count. It checks that the plugin extracted exactly one native library and that its filename and bytes match the host library from the JAR.

The server listens on `127.0.0.1` with two allowlisted synthetic identities in offline mode. RCON, query, server status and transfers are disabled. The runner grants operator status only where a fixture requires it. Suites that need players connect two local protocol clients. No Minecraft account, graphical client, mod loader or resource pack is required.

The default is one server at a time. Set `PSH_TEST_WORKERS` to a positive integer to queue independent suites in parallel. The runner caps concurrency at six, allows two logical processors and 2 GiB of free memory per worker and reserves 4 GiB for other programs. A single worker still runs on smaller machines. Use one worker for timing investigations.

Set `PSH_TEST_DISPLAY_COVERAGE=1` to attach the [display observer](../tests/display/) to suites with a Java fixture. This adds `COVERAGE` and `VISIBILITY` output and checks the observer’s completion marker and display durations. It does not add a server start.

## Coverage

| Suite | What a pass establishes |
| --- | --- |
| [wilds](../tests/wilds/) | Check the [ability roster](ability-guide.md) of 96 moves across six families, including registration, branch access, prices, help, 20 combo recipes and five temporary hotbars. Exercise scouting, fish and animal recall, shaping and undo, item accounting, protected terrain, close misses, temporary spirit conversion, BloodControl escapes, Energy restrictions, beam clashes and cleanup. Observe SonicBlast sounds, Combustion particles and private ChiReading feedback on the clients. |
| [extended](../tests/wilds/WildsCheck.java) | Run the second group of Wilds checks in a fresh arena. Exercise 15 team recipes, UndertowRescue and additional Air, Chi, Earth, Fire, Water, Dark, Light, Primal and Spirit cases. Verify that only the caster receives the Ground Listening direction, and that plant sounds follow default, custom and disabled settings. The AirNation recipe runs in `elements`. |
| [owner](../tests/owner/) | Fresh generation and a restart verify unified settings, migration of the stock plant list, custom plant choices on reload, reminder and terrain defaults, independent interaction switches in the main settings and server overrides, and retaining an owner’s explicit choice of earlier costs after migration. |
| [recovery](../tests/recovery/) | Save in-flight armor and terrain records without retaining active casts. Restart Spigot, reconnect both clients and observe the automatic restoration of the matching records, including published ice and earth layers, custom metadata, and the survival of later edits. No forced process exit. |
| [stamina](../tests/stamina/) | Synthetic players exercise the generated values, partial migration, custom and zero costs, addon settings, single-debit groups, exact depletion, bypass, sprint delay, exhaustion and rejoin. |
| [config](../tests/protocol/config.cjs) | Load PSH from a JAR name containing `+`. Reject a malformed `config.yml` on reload without disabling the plugin or changing the file. Restore the original and reload successfully. |
| [badsettings](../tests/spigot.cjs) | Start with a malformed `presets.yml`. Require PSH to disable itself before Blood activation, leave the file unchanged and create no other plugin data. |
| [blockedlibrary](../tests/spigot.cjs) | Put an empty directory at the exact native library destination. Require PSH to reject the conflict and disable itself without starting gameplay, replacing the directory or creating other plugin data. |
| [storage](../tests/protocol/storage.cjs) | Upgrade a synthetic SQLite profile that lacks a subelement column. Keep existing binds and grants, create the exact missing tables and leave similarly named tables untouched. |
| [profile](../tests/profile/) | Check the blank row between menu controls and clickable abilities, element menus, reminders, typed replacement reviews, bulk grants, permissions and command help for both roles. Verify operator-only global toggling, preset privacy, explicit timer resets, temporary grants, exact statistics lookup, Paint permissions and a debug report without optional plugins. Check cancellation, offhand exchange, links, timers, foreign sidebar ownership, wrapped command senders during WaterArms, saved binds and SQLite reload/reconnect. Check Spirit restoration on death and logout, a recipient-only permanent choice and its exact bindings after reload. |
| [packet](../tests/protocol/packet.cjs) | Two clients issue commands and shortcuts, change slots, punch, sneak and make melee contact. Turn east and immediately punch to check the AirBlast launch direction. Observe AirShield into AirStream, both Twister finishes, Agility2 Dash and Soar, Float2, SpiritStruck, feedback, help, board rows and the stamina boss packet. The clients also acquire the Plant grant through Water, raise a covered column, form Torrent and OctopusForm from grass, and measure RapidPunch damage and hit counters in PvP. Select a water source, recall it while aiming away during recovery, launch twice and redirect both original streams by turning and punching without an artificial wait. Track both streams by ID and verify that the next paid shot is distinct, whether launched on that turn or afterward. Record the four separate two-point losses from one default RapidPunch. |
| [mobility](../tests/mobility/) | AirBlast, AirSuction, stances, HighJump, FireJet, FireShots and Flight cover steering, spending, vetoes, boost transfer, mode permissions, selection and cleanup. An incomplete motion check fails the suite. Check AirSuction on an active AirSpout and AirBurst release after a slot change. |
| [combat](../tests/combat/) | Team protection, vetoes, both orders of a native swing and canceled melee, deferred Chi aim, scheduled RapidPunch health changes and private hit counts on stationary, moving and escaping targets, overlapping restraints, MetalClips marks and control, teleport release, death attribution, terrain stacks, MetalClips pending refunds and EarthArmor shield rollback. Count the impact sounds and CRIT bursts per accepted strike and verify the pitch sequence. |
| [earth](../tests/earth/) | Tremorsense denial, optional hovering EarthBlast admission and source cost, lava display, EarthSmash boarding and dismount, protection, competing layers, player edits, occupancy, queued terrain recovery, the break guard before a profile is available, saved fluid levels, bucket and piston protection, temporary equipment, column shifts and grouped EarthDome payment and expiry. Push tests cover one stone, a wall, a flat row and a settled RaiseEarth pillar. They check blocked and protected launches, aim, impact, one stamina payment, cooldown, display cleanup and gaps that stay open through the original pillar expiry. The test verifies the two-minute deadlines before accelerating repeated column cycles. RaiseEarth tests target exposed soil and short and tall grass, check instant mining and full restoration, and refuse glass and protected cover. Check a narrow slit and an open flight, paired fall triggers, support changes after EarthPillars admission, movement vetoes and observer-only activity packets from blind Tremorsense. |
| [projectile](../tests/projectile/) | Addon collision precedence, cancellation and survivor flags, opposing shots, AirSwipe, FireBlast and FireWheel near misses and direct hits, AirSweep's last four blocks, the charged FireBlast splash boundary, AirShield interception, vetoes and actual damage. Include charged and canceled Lightning, HeatControl, Blue Fire scaling and FireShield input reservation through the FireSpin finish. |
| [water](../tests/water/) | Selection and mining, finite and portable sources, grass and leaf patch sizes, mixed vegetation and soil, log orientation, private plant access and shortfall messages, sponge replacement, a free early FrostBreath cancel, automatic release, stamina, ankle restraint and display cleanup, IceBullet drying and interruption, PhaseChange refreezing over an active melt with both expiry orders, wave-first WaterSpout, IceWave, grabs, close and stalled grapples, floor landings, Freeze and Spear tip changes, launches and hotbar restoration, Bloodbending costs, group control and team changes. Verify that WaterArms punches and FrostBreath leave bystanders outside the visible attack unharmed. Check that a turn keeps the live eye height and pitch and that source and projectile rays agree. Exercise cancellation, teleport and tick expiry, source priority and invalidation, simultaneous steering and hostile takeover, terrain and collision outcomes, HealingWaters payment after both arrival and charge, OctopusForm exit thaw, IceSpike ownership, IceBlast aim, Surge residue and WaterArms recovery while the spears remain. |
| [spirit](../tests/spirit/) | Purify and Corrupt, personal and server Spirit presets, simultaneous LightBarrier charges and shared cooldown, Calling portal timing, overlapping groups, post-callback payment, initial tether payment, paid retarget windup, reactivation and upkeep, effect cleanup, TrueConnections access, Primal consent and detach, SelfScale and LightForm mode displays, independent cluster returns after near and distant shots, LightForm re-entry, the absence of duplicate LightForm action bars, and six translucent, distinct LightDome faces with cleanup. Include immediate Shelter contacts and cleanup of tethers following a successful Primal merge. |
| [elements](../tests/elements/) | Check public ability metadata, AirNation fusion and release, [RopeArrow and the eleven elemental moves](elemental-interactions.md), and 13 reaction switches. Send command, slot, block tap, punch, sneak and movement packets. Check refreezing with a bank in reach and in open air. Freeze and thaw one moving WaterRing portion independently. Compare EarthBlast and WaterManipulation travel, observe both clients’ block updates, verify source restoration and follow a Push gap for 2,400 ticks. Check repeat draws, material switching, cooldown steering, protection, event vetoes, exhaustion, chunk unload and reconnect. Verify EarthSurf, IceBridge, LightningStream and PlantControl movement, displays and cleanup, help cards, private feedback, interception and damage. |
| [fields](../tests/fields/) | Sap and Infest costs and cleanup, Awakening plants and summon cadence, LightShot health reserve and Wish release timing, delayed healing and absorption. Check display shapes, adaptive movement and cleanup. |

`packet` and `elements` send gameplay inputs through the game protocol. In `wilds`, protocol probes cover movement, sounds and private feedback. The two-player fixtures also use Bukkit commands, dispatched events and direct PSH calls to isolate specific conditions. Protection checks use controlled vetoes. They do not certify another plugin's integration. These clients do not render a HUD or simulate normal client physics.

## Visual checks for the returning moves

The server checks display positions, materials, lighting and cleanup. Use a graphical client to judge motion. Work in a disposable test world, away from players, mobs and buildings. Leave room for waves and use a distant, expendable bank of dirt and stone for blasts. See the [ability controls](ability-guide.md) and [beam and blast effects](elemental-interactions.md#beams-and-blast-effects).

| Move | What to look for |
| --- | --- |
| EarthSphere | Stand on earth, hold Sneak on EarthSurf, switch to EarthArmor and release Sneak. Check the view inside the shell, roll up a low ledge and tap Sneak to leave. |
| SandDome | Hold Sneak near sand. Look for dust alone during the charge, then a full dome of sand that clears on release. |
| EnergyBeam | Hold Sneak and punch. Watch a new color travel outward. Sweep past the edge of a pillar. The bend should travel from your hand to the tip in about a quarter second. A clear curve can reach around the edge. Turn into the pillar and the beam should end at the first contact. |
| LightBeam and DarkBeam | Hold Sneak to charge, punch when ready and keep holding Sneak. Turn quickly left, then right. Look for a continuous bend in ivory and gold or obsidian and violet. Repeat the pillar test. Release each beam and check for stray pieces. |
| Combustion | Hold Sneak, release toward the distant bank and turn slightly. Follow the bright tip. The gold and gray strands should trace its curve smoothly, with circles of particles along the way. Check that the trail clears on impact. |
| Blast debris | Compare a crater in daylight and in a shadowed cave. The chunks should match the removed blocks and local lighting, fly outward at varied angles, tumble and fall. A hit on intact terrain should make a small, short spray. Check for stray blocks or drops. The projectile test follows one chunk on both clients and checks the arcs and cleanup of a 16-block rim on the server. |
| Torrent and WaterRing | Punch a pool and hold Sneak for Torrent. Look for a full block of water followed by two lower ones. A ten-block trip should take about a second. Release early and check that the path clears. For WaterRing, tap Sneak at the pool and wait for the four guards to appear on arrival. |
| Water pickup | With a second tester in the disposable arena, send fire across the moving water, then repeat with cold. Watch for steam and freezing respectively. Neither interrupted draw should form a ring, consume the source, spend stamina or start cooldown. Check that no water remains along the route. |
| IceBridge | Start on the bank with a distant supply. Wait for water to reach your feet before walking. With dynamic sourcing on, walk beyond the first supply toward a second pool. Existing tiles should hold while the next draw travels. New tiles should resume only on arrival. |
| Stream and TideParcel | Hold Sneak and punch toward a pool with Stream. Release before the water reaches you, then repeat and release on arrival. Only the second shot should fire. With TideParcel, hold Sneak on a dropped item. Check that it lifts as the water reaches it. Try a carried bottle for an immediate lift. |
| WaterControl | Steer a river around a turn, ride it and recall it. With Icebending, punch while standing in it. Empty parts should freeze without trapping the rider. |
| SpiritScout | Start on safe ground, project and look back at the body. Return with Sneak. Check that the viewpoint and movement controls feel normal again. |
| PlantWhip | Aim past the edge of a plant, punch and turn. The vine should remain connected as it travels and disappear on release. |

## Read the result

A complete pass needs exit code **0**, a final `BATCH` summary with `failed none pending 0` and **21** `RESULT` lines showing `PASS`, `stopped true` and `unexpected errors 0`. Look for both `owner-restart` and `recovery-restart`. For a selected subset, count one result per suite plus a second for each restart. A forced stop fails the check.

Three suites require exactly one matching logged error each. The `config` suite rejects a broken reload. The `badsettings` and `blockedlibrary` suites each require `PSH_STARTUP_REFUSAL_PASS` followed by a clean server shutdown. Review warning counts separately. The `earth` suite deliberately submits invalid recovery records and expects a warning. Offline-mode notices and synthetic movement warnings can also appear.

If a fixture fails, look for `FIXTURE` and, when available, the `SOURCE` file and line. For `wilds` and `extended`, match each `WILDS_CHECK assertion` to its group and stage. A failed suite does not cancel the remaining queue. A prerequisite or fixture compilation failure can stop the run before the first server starts. Each `TIME` line includes the suite’s restart if it has one.

The runner prints the disposable directory at startup. Its `results.jsonl` contains one record per reported boot with the plugin and server hashes. Each suite directory holds `console-1.txt`, `console-2.txt` for a restart and any `client.jsonl` traces. Keep generated worlds, databases and logs out of Git. Save only redacted evidence before cleaning `target/`. A result applies to the recorded artifact, server build and host platform. Inspecting the second library’s header does not exercise it.
