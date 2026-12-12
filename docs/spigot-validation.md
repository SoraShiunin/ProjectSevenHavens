# Isolated Spigot checks

Use these checks for the packaged ProjectSevenHavens JAR. They create, change and discard in-game state. Never install a fixture on a real server. Each suite uses its own temporary directory under `target/spigot-checks-*`, an empty flat world, SQLite and a private loopback port. The owner and recovery suites each restart their own directory once. There are no test dependencies in the plugin JAR.

## Run

Use the [Maven build](maintainer-guide.md#build), a JDK 25 installation, Node.js 24 with the built-in `node:sqlite` module and a trusted Spigot 26.3 server JAR from BuildTools. The runner checks for `4665-Spigot-bed90fc-227878d`. The two headless clients speak protocol 777. Recheck packet IDs and field formats before switching server builds.

Set `JAVA_HOME` to the JDK root. Supply the two other paths in your shell. The runner requires an existing test `eula.txt` from an operator who has accepted the Minecraft EULA. It copies that file unchanged. It never writes an acceptance on your behalf.

```powershell
$env:JAVA_HOME = '<path to JDK 25>'
$env:PSH_TEST_SPIGOT = '<path to spigot-26.3.jar>'
$env:PSH_TEST_EULA = '<path to the test eula.txt>'
node tests/spigot.cjs
```

To select suites, append their names to the command. For example, `node tests/spigot.cjs packet mobility water` exercises controls and movement. A full run has 14 suites and 16 server starts. The runner compiles the chosen fixtures with `javac --release 21` against PSH and the libraries inside the supplied Spigot JAR. It makes no downloads. No Minecraft account, graphical client, mod loader or resource pack is required.

The server accepts two offline identities on `127.0.0.1` only. Both are allowlisted. RCON, query and transfers are disabled. The runner grants operator status only where a fixture requires it. Use a private test machine. The checks can edit inventories, permissions, terrain, health and database records. Keep all generated data out of Git.

## Coverage

| Suite | What a pass establishes |
| --- | --- |
| [owner](../tests/owner/) | Fresh generation and a restart verify unified settings, migration of the stock plant list, custom plant choices on reload, reminder and terrain defaults, overrides and retaining an owner’s explicit choice of earlier costs after migration. |
| [recovery](../tests/recovery/) | Save in-flight armor and terrain records without retaining active casts. Restart Spigot, reconnect both clients and observe the automatic restoration of the matching records, custom metadata, and the survival of later edits. No forced process exit. |
| [stamina](../tests/stamina/) | Synthetic players exercise the generated values, partial migration, custom and zero costs, addon settings, single-debit groups, exact depletion, bypass, sprint delay, exhaustion and rejoin. |
| [config](../tests/protocol/config.cjs) | PSH loads from a JAR name containing `+`. A malformed YAML file is preserved and rejected. Restoring it permits reload. |
| [storage](../tests/protocol/storage.cjs) | Upgrade a synthetic SQLite profile that lacks a subelement column. Keep existing binds and grants, create the exact missing tables and leave similarly named tables untouched. |
| [profile](../tests/profile/) | Check element menus, reminders, visible help, permissions, toggles, cancellation, presets and offhand exchange, links, timers, foreign sidebar ownership, wrapped command senders during WaterArms, saved binds and SQLite reload/reconnect. |
| [packet](../tests/protocol/packet.cjs) | Two clients issue commands and shortcuts, change slots, punch, sneak and make melee contact. Turn east and immediately punch to check the AirBlast launch direction. Observe AirShield into AirStream, both Twister finishes, Agility2 Dash and Soar, Float2, SpiritStruck, feedback, help, board rows and the stamina boss packet. The clients also acquire the Plant grant through Water, raise a covered column, form Torrent and OctopusForm from grass, and measure RapidPunch damage and hit counters in PvP. Select a water source, recall it while aiming away during recovery, launch twice and redirect both moving heads by turning and punching without an artificial wait. Record the four separate two-point losses from one default RapidPunch. |
| [mobility](../tests/mobility/) | AirBlast, AirSuction, stances, HighJump, FireJet, FireShots and Flight cover steering, spending, vetoes, boost transfer, mode permissions, selection and cleanup. An incomplete motion check fails the suite. Check AirSuction on an active AirSpout and AirBurst release after a slot change. |
| [combat](../tests/combat/) | Team protection, vetoes, both orders of a native swing and canceled melee, deferred Chi aim, scheduled RapidPunch health changes and private hit counts on stationary, moving and escaping targets, overlapping restraints, MetalClips marks and control, teleport release, death attribution, terrain stacks, MetalClips pending refunds and EarthArmor shield rollback. Count the impact sounds and CRIT bursts per accepted strike and verify the pitch sequence. |
| [earth](../tests/earth/) | Tremorsense denial, EarthBlast admission and source cost, lava display, EarthSmash boarding and dismount, protection, competing layers, player edits, occupancy, queued terrain recovery, the break guard before a profile is available, saved fluid levels, bucket and piston protection, temporary equipment, column shifts and grouped EarthDome payment and expiry. RaiseEarth tests target exposed soil and short and tall grass, check instant mining and full restoration, and refuse glass and protected cover. Check a narrow slit and an open flight, paired fall triggers, support changes after EarthPillars admission, movement vetoes and observer-only activity packets from blind Tremorsense. |
| [projectile](../tests/projectile/) | Addon collision precedence, cancellation and survivor flags, opposing shots, AirSwipe, FireBlast, AirShield interception, vetoes and actual damage. Include charged and canceled Lightning, HeatControl, Blue Fire scaling and FireShield input reservation through the FireSpin finish. |
| [water](../tests/water/) | Selection and mining, finite and portable sources, grass and leaf patch sizes, mixed vegetation and soil, log orientation, private plant access and shortfall messages, sponge replacement, FrostBreath upkeep, IceBullet drying and interruption, PhaseChange, wave-first WaterSpout, IceWave, grabs, movement, Freeze, Spear and hotbar restoration, Bloodbending group control and team changes. Check that a turn keeps the live eye height and pitch and that source and projectile rays agree. Exercise cancellation, teleport and tick expiry, source priority and invalidation, simultaneous steering and hostile takeover, terrain and collision outcomes, HealingWaters first-pull billing, OctopusForm exit thaw, IceSpike ownership, IceBlast aim, Surge residue and WaterArms recovery while the spears remain. |
| [spirit](../tests/spirit/) | Purify and Corrupt, Calling portal timing, overlapping groups, post-callback payment, initial tether payment, paid retarget windup, reactivation and upkeep, effect cleanup, TrueConnections access, Primal consent and detach, SelfScale and LightForm mode displays. Include immediate Shelter contacts and cleanup of tethers following a successful Primal merge. |
| [fields](../tests/fields/) | Sap and Infest costs and cleanup, Awakening plants and summon cadence, LightShot health reserve and Wish release timing, delayed healing and absorption. |

Only `packet` tests the listed casts through the game protocol. The other two-player fixtures combine connected sessions with Bukkit commands, dispatched events or direct PSH calls. Protection checks use controlled vetoes. They do not certify another plugin's integration. These clients do not render a HUD or simulate normal client physics.

## Read the result

Check the process exit code and each `RESULT` line. The runner requires each expected marker, a clean stop and zero unexpected logged errors. The config suite expects one error for deliberately invalid YAML. The earth suite submits invalid recovery records and checks that the plugin leaves the cells alone. Expect a warning for the rejected records. Each run writes `results.jsonl`, console output and any client traces in its own generated directory. Inspect warnings separately. Offline-mode notices, movement warnings from the headless clients and failed external version lookups can appear during these isolated checks.

The server files and logs stay under the build output for diagnosis. A subsequent Maven clean removes them. Keep only the redacted evidence you need. See [November 18 port verification](november18-parity.md#verification) for the current results and [the Wave 173 record](avatarwilds-parity.md#verification-record) for the previous baseline.
