# Isolated Spigot checks

Use these checks for the packaged ProjectSevenHavens JAR. They create, change and discard in-game state. Never install a fixture on a real server. Each suite uses its own temporary directory under `target/spigot-checks-*`, an empty flat world, SQLite and a private loopback port. The owner suite reuses its own directory for one restart. There are no test dependencies in the plugin JAR.

## Run

Use the [Maven build](maintainer-guide.md#build), a JDK 25 installation, Node.js 24 with the built-in `node:sqlite` module and a trusted Spigot 26.3 server JAR from BuildTools. The runner checks for `4665-Spigot-bed90fc-227878d`. The two headless clients speak protocol 777. Recheck packet IDs and field formats before switching server builds.

Set `JAVA_HOME` to the JDK root. Supply the two other paths in your shell. The runner requires an existing test `eula.txt` from an operator who has accepted the Minecraft EULA. It copies that file unchanged. It never writes an acceptance on your behalf.

```powershell
$env:JAVA_HOME = '<path to JDK 25>'
$env:PSH_TEST_SPIGOT = '<path to spigot-26.3.jar>'
$env:PSH_TEST_EULA = '<path to the test eula.txt>'
node tests/spigot.cjs
```

To select suites, append their names to the command. For example, `node tests/spigot.cjs packet mobility water` exercises controls and movement. A full run has 13 suites and 14 server starts. The runner compiles the chosen fixtures with `javac --release 21` against PSH and the libraries inside the supplied Spigot JAR. It makes no downloads. No Minecraft account, graphical client, mod loader or resource pack is required.

The server accepts two offline identities on `127.0.0.1` only. Both are allowlisted. RCON, query and transfers are disabled. The runner grants operator status only where a fixture requires it. Use a private test machine. The checks can edit inventories, permissions, terrain, health and database records. Keep all generated data out of Git.

## Coverage

| Suite | What a pass establishes |
| --- | --- |
| [owner](../tests/owner/) | Fresh settings, server overrides, reload and restart preserve the expected values. |
| [stamina](../tests/stamina/) | Migration preserves a custom range of 17.75. Synthetic players exercise normal costs, explicit bypass, exhaustion, flight, notifications and rejoin. |
| [config](../tests/protocol/config.cjs) | PSH loads from a JAR name containing `+`. A malformed YAML file is preserved and rejected. Restoring it permits reload. |
| [storage](../tests/protocol/storage.cjs) | Upgrade a synthetic SQLite profile that lacks a subelement column. Keep existing binds and grants, create the exact missing tables and leave similarly named tables untouched. |
| [profile](../tests/profile/) | Operator and ordinary player have distinct access. Check canceled grants, temporary access, overlays, all-or-nothing presets, offhand exchange, limits, sharing, same-tick timer changes, cooldown deadlines and SQLite reload/reconnect. |
| [packet](../tests/protocol/packet.cjs) | Two clients use commands, slots, punches, sneaking and a melee hit. Check AirBlast, Agility2 Dash and Soar, Float2, SpiritStruck, feedback, ability help, combo recipes, board rows, board toggle and the stamina boss packet. |
| [mobility](../tests/mobility/) | AirBlast, AirSuction, stance switches, HighJump, FireJet, FireShots and Flight check steering inputs, spending, vetoes and cleanup. An incomplete motion check fails the suite. |
| [combat](../tests/combat/) | Team protection survives the sidebar. Damage vetoes, death attribution, terrain stacks, MetalClips pending refunds and EarthArmor shield rollback are checked. |
| [earth](../tests/earth/) | Tremorsense denial, EarthBlast source protection, competing layers, external edits, selection, flight, impact and restoration. |
| [projectile](../tests/projectile/) | AirSwipe and FireBlast respect protection, cancellation and AirShield interception. An unshielded hit exercises damage. |
| [water](../tests/water/) | WaterManipulation sources, portable and finite intake, PhaseChange, wave-first WaterSpout, IceWave ownership and timing, WaterArms veto, confirmed punch and hotbar restoration. |
| [spirit](../tests/spirit/) | Purify and Corrupt replacement and fallback, Calling, early release, initial and retarget charge ticks, damage and friendly healing, TrueConnections permissions, both Primal link modes, consent and detach. |
| [fields](../tests/fields/) | Sap, Infest and Awakening exercise canceled costs, protection, capped temporary entities, terrain and cleanup. |

Only `packet` tests the listed casts through the game protocol. The other two-player fixtures combine connected sessions with Bukkit commands, dispatched events or direct PSH calls. Protection checks use controlled vetoes. They do not certify another plugin's integration. These clients do not render a HUD or simulate normal client physics.

## Read the result

Check the process exit code and each `RESULT` line. The runner requires each expected marker, a clean stop and zero unexpected logged errors. The config suite expects exactly one error for deliberately invalid YAML. Each run writes `results.jsonl`, console output and any client traces in its own generated directory. Inspect warnings separately. Offline-mode notices, movement warnings from the headless clients and failed external version lookups can appear during these isolated checks.

The server files and logs stay under the build output for diagnosis. A subsequent Maven clean removes them. Keep only the redacted evidence you need. See the [verification record](avatarwilds-parity.md#verification-record) for the tested build and remaining gaps.
