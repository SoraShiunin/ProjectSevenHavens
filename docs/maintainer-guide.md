# ProjectSevenHavens maintainer guide

Start here: [Build](#build) · [Test](#tests) · [Issues and PRs](#issues-and-pull-requests) · [Configuration](#server-configuration)

ProjectSevenHavens is a standalone Minecraft Java server plugin for elemental bending and spirit abilities. Java sources are under `src/main/java/com/projectsevenhavens/`. The plugin descriptor and bundled defaults are in [`src/main/resources/`](../src/main/resources/). Keep [upstream license notices](../src/main/resources/META-INF/NOTICE.txt) with the source and JAR.

## Build

Use an x64 JDK 25, Maven 3.9.9, Python 3.10+ and [Blood 0.0.30](https://github.com/anomalyco/blood/releases/tag/v0.0.30). Follow the [Windows](https://github.com/anomalyco/blood/blob/v0.0.30/docs/windows-bootstrap.md) or [Linux](https://github.com/anomalyco/blood/blob/v0.0.30/README.md#get-started) setup for each build host. Put `blood`, Python and Maven on PATH. Confirm `blood --version` reports 0.0.30 and `mvn -version` reports Java 25.

1. Check out the **same revision** on Windows x64 and Linux x64 with glibc. Run `python build.py native` from the repository root on each. Use `python3` if that is the Python 3 command on Linux. Blood emits `target/native/havens.dll` on Windows and `target/native/libhavens.so` on Linux. The build defaults to generic x86-64.
2. Collect both files in the same `target/native/` directory on the packaging host. Rebuild both whenever the compiler, rules or exported calls change.
3. Run `python build.py package` from the repository root. [Install](../README.md#installation) only the shaded `target/ProjectSevenHavens-2.0.1.jar`. Published builds are on the [release page](https://github.com/SoraShiunin/ProjectSevenHavens/releases).

[build.py](../build.py) stages the Java sources and runs [bindings.py](../blood/bindings.py) to generate the native package, rule tables and Java foreign function bindings. The [core](../blood/core), [rules](../blood/rules) and [decision tables](../blood/decisions) are the editable Blood source. Calling Maven alone skips generation. To pass Maven options, put them after `--` and use absolute paths for local settings or repositories. For [cross-compilation](https://github.com/anomalyco/blood/blob/v0.0.30/docs/targets.md), supply the target toolchain and use `python build.py native --target linux-x64` or `--target windows-x64`.

### Runtime

Start Spigot normally with x64 Java 25, for example `java -jar spigot.jar nogui`. No extra JVM flags or Blood compiler are required on the server. The plugin extracts the matching Windows x64 or Linux x64 (glibc) library into its data directory. **Linux remains untested.** The server must be able to write and load that file. A blocked, missing, incompatible or altered library leaves the plugin disabled. There is no Java fallback. Players can use a vanilla client.

[Java 25 defaults to `warn`](https://docs.oracle.com/en/java/javase/25/docs/specs/man/java.html#standard-options-for-java), which permits native access and may print a warning. With `--illegal-native-access=deny`, an unapproved call throws `IllegalCallerException`. If you administer a restricted JVM or want to suppress the warning, you can put `--enable-native-access=ALL-UNNAMED` before `-jar` where host policy permits. This grants access to all unnamed modules, including other classpath plugins. It cannot change filesystem permissions or host restrictions.

Operators can use `/hb` and `/hb details` with the `havensblood.status` permission. Counts show calls since startup. They do not measure speed.

### Building with a new Maven cache

The repositories in `pom.xml` did not supply two historical integration APIs during release verification. A fresh build succeeded after adding **LWC 2.2.5** (`com.griefcraft:lwc:2.2.5`) and **Residence 5.0.1.0** (`com.bekvon.bukkit:residence:5.0.1.0`) to the local Maven cache. Both are compile-time dependencies. Neither is bundled in the release or required for normal play.

If Maven reports those two artifacts missing, use copies you have permission to use. Replace the paths below with the locations of the matching JARs. Run the commands from the repository root with the same Maven settings for each step.

```sh
mvn -B -ntp org.apache.maven.plugins:maven-install-plugin:3.1.3:install-file "-Dfile=/path/to/lwc-2.2.5.jar" -DgroupId=com.griefcraft -DartifactId=lwc -Dversion=2.2.5 -Dpackaging=jar -DgeneratePom=true
mvn -B -ntp org.apache.maven.plugins:maven-install-plugin:3.1.3:install-file "-Dfile=/path/to/residence-5.0.1.0.jar" -DgroupId=com.bekvon.bukkit -DartifactId=residence -Dversion=5.0.1.0 -Dpackaging=jar -DgeneratePom=true
python build.py package
```

### Release verification

Before a release, build the exact commit from a fresh checkout with an empty Maven repository (set `-Dmaven.repo.local` to an empty directory) and no inherited `localrepo/`. If resolution fails, report the exact missing artifact and repository; do not commit private jars. Record the commit SHA, build JDK, runtime JDK, Spigot build and JAR checksum. Check the Spigot builds and supported native platforms for each release separately. A plugin descriptor alone does not establish runtime compatibility.

## Tests

Use the [isolated Spigot suite](spigot-validation.md) after packaging. It covers settings, stamina, player profiles, controls, combat, movement, terrain and Spirit behavior. The [runner](../tests/spigot.cjs) compiles the fixtures separately. Maven builds only the plugin.

### Running the two settings checks manually

| Harness | What it checks | Passing log |
| --- | --- | --- |
| [Owner settings](../tests/owner/) | Fresh config generation, consolidated sections, and server overrides across `/b reload` and restart. | `OWNER_SETTINGS GENERATION_AND_RELOAD_PASS` then `OWNER_SETTINGS RESTART_AND_RELOAD_PASS` |
| [Stamina](../tests/stamina/) | Ordinary players and operators pay stamina unless explicitly exempted; checks ability costs, exhaustion, flight, feedback and rejoin behavior. | `STAMINA_REGRESSION PASS` |

To run just these two checks without Node, compile each harness against the packaged plugin and matching Spigot API. Put its classes and its own `plugin.yml` at the root of a separate JAR. Use a disposable loopback-only Spigot server with the shaded PSH JAR, **one harness JAR** and a fresh world. Keep real player data out of the test directory.

- **Owner settings** starts without `owner-phase.txt` or a plugin config. Boot twice in the **same** directory.
- **Stamina** needs a separate directory. Before its first boot, copy [the migration fixture](../tests/stamina/migration.yml) to `plugins/ProjectSevenHavens/config.yml`. It sets the old version marker and a custom AirBlast range of 17.75. The check verifies that migration preserves this value before it exercises stamina. An empty config would generate the normal 10.0 range and fail the fixture check.
- Both harnesses shut down the server. Check the log markers and read any exceptions. The stamina harness uses synthetic players. It cannot verify packet handling, the rendered HUD or MySQL.

See the [latest release](https://github.com/SoraShiunin/ProjectSevenHavens/releases/latest) for the packaged JAR, checksum and verification scope. The [1.0 verification record](november18-parity.md#verification) and [Wave 173 baseline](avatarwilds-parity.md#verification-record) cover earlier builds.

## Issues and pull requests

- **Bug report:** Use the [issue chooser](https://github.com/SoraShiunin/ProjectSevenHavens/issues/new/choose). Include the plugin commit or version, Minecraft/Spigot version, Java version, steps, expected behavior, actual behavior, and only the relevant redacted logs.
- **Suggestion:** Describe what you'd like to change, who it helps, and how we'd know it improved the game.
- **New ability:** Include the element or spirit type, inputs, effect, costs and cooldown, and how other players can react to it.
- **Pull request:** Use a focused branch unless the maintainer directs otherwise. In the description include **Summary**, **Related issue**, **How tested** (exact commands and results), and **Config or player-data impact**. Say what you couldn't test. Don't publish a release or change repository visibility as part of opening a PR.

### GitHub and Discord

Keep [`.github/`](../.github/) in the repo: it holds the issue forms, funding configuration and Discord notifier. Webhook URLs belong in GitHub Actions secrets, never in the workflow or logs. The notifier runs with no GitHub token permissions and must not check out or run PR code. Do not trigger notification tests as part of a routine build. Never post private issue content or player data to Discord.

## Server configuration

Back up the plugin folder and database before upgrading. Existing ProjectSevenHavens profiles use the storage described below. An installation with only a predecessor’s data starts with fresh PSH profiles.

On a fresh start, ProjectSevenHavens generates three configuration files:

- `config.yml`: main settings and bending, with `AvatarState`, `Stamina`, and `Spirits` sections.
- `language.yml`: command messages and display text. A few spirit ability-specific messages remain grouped with the spirit settings in `config.yml`.
- `presets.yml`: server-wide preset definitions.

Put ordinary settings under their documented keys. For an optional validated server override, prefix the corresponding key with `ServerOverrides.`. For example:

```yaml
ServerOverrides:
  Properties:
    MaxPresets: 12
```

Old `avatarstate.yml`, `stamina.yml`, `spirits.yml`, and `server-owner.yml` files are not imported, overwritten, or deleted. New sections start with defaults unless already present. The plugin does not clear an existing `config.yml`, `language.yml`, or `presets.yml`. The configuration layout does not delete player data or worlds.

See [November 18 settings and costs](november18-parity.md#server-settings) before upgrading. The first run refreshes matching old stock stamina costs, selected Spirit defaults and the stock duplicate Twister recipe. Existing custom values that differ from those defaults stay in place. To retain an exact old stock value, set it again after the first migration. Keep the migration versions in `config.yml`.

### New ability settings

- `Abilities.Water.Passive.HydroSink.Enabled` takes precedence over the earlier `Hydrosink.Enabled` spelling in the same section.
- `Properties.Water.PlantSound.Volume` and `Properties.Water.PlantSound.Pitch` adjust plant sourcing independently.

The default Jets burst lasts 24 server ticks (1.2 seconds). `Abilities.Fire.Jets.Duration` counts the first paid thrust as tick one and has a minimum of one tick. Releasing Sneak ends the burst early.

`Abilities.Earth.LavaThrow.SalvoWindowTicks` gives the caster 25 ticks by default to take the next shot. Each successful draw renews that window up to a total of 100 ticks from launch. Switching slots ends the salvo. Shots already airborne continue on their own.

`Abilities.Air.AirSlam.CollisionTolerance` adds 0.1 blocks on each side of the thrown body for secondary impacts. The allowed range is 0 to 0.25 blocks. Set it to zero for exact body contact.

The [ability guide](ability-guide.md) covers move controls and the Sound, Daggers and Energy branches. Each help card reads the server's base settings. Change `Abilities.Air.AirBlade.Cooldown` in milliseconds and `Stamina.Abilities.AirBlade.Activation` in stamina points. Changes to ordinary costs leave saved hotbars intact.

Look under the parent element for each move, including `Abilities.Air.EchoCast`, `Abilities.Water.IceShelf` and `Abilities.Fire.LightningSpan`. Cooldowns are in milliseconds. In these sections, duration, warning, timeout and burn values are server ticks. Distances are blocks. LightningSpan shares Lightning’s conduction, stun and chain settings. TwinCrescents has separate damage, burn and knockback settings. Its offset controls how far the blades spread before they cross.

The control update replaces matching stock text and settings once. The old charge settings for EchoCast, SlipstreamStep, VineSwing and TwinCrescents, the SlipstreamStep and TwinCrescents input timeouts and the IceShelf preview delay no longer control casting. Custom values on those retired keys are left in the file.

Set `Abilities.Earth.EarthTunnel.AimGraceTicks` or `Abilities.Earth.MetalClips.ControlWindupTicks` to zero to disable the respective delay. Both default to six ticks. `Abilities.Air.AirScooter.StepLift` caps the extra rise on shallow steps at 0.25 blocks per tick. TurboJet's `BrakeMinimum` is horizontal speed in blocks per tick and `BrakeRetained` is the fraction kept after braking.

On startup, missing help entries are added and matching older stock descriptions and controls are refreshed. Customized text takes priority. If a translation still tells players to punch empty air to heal themselves, update it to explain that a fresh HealingWaters cast is required.

On startup the plugin replaces the previous stock EarthSphere combo with `EarthSurf:SNEAK_DOWN` followed by `EarthArmor:SNEAK_UP`. The recipe and its instructions in `language.yml` update independently if they match the previous defaults. If you customized either, check that `/b help EarthSphere` still describes your recipe.

The new `Abilities.Fire.Combustion.Speed` default is `31.36`. This converts to about 1.67 blocks per tick, 25% slower than the previous default. Charge time and steering stay the same.

| `ConfigVersion.CombustionSpeed` before startup | What changes |
| --- | --- |
| Missing or 0 | The old defaults `50` and `42.5` become `31.36`. Other values stay as set. |
| 1 | Only `42.5` becomes `31.36`. If you restored `50` after the first upgrade, it stays at `50`. |
| 2 or later | No speed changes. |

The upgrade records version 2. To keep an old stock speed, set it again after this upgrade and leave the version marker in place.

LandPurity, LandCorruption and EnergySever require operator status, even with an explicit ability permission. Only an operator or the server console can run `/b energy restore <player>`. An offline player's exact name or UUID works. EnergySeal lasts 60 seconds by default. EnergySever lasts until restored. Both keep profiles and presets intact.

Keep the plugin's `energy-locks.tsv` with its data when moving servers. It holds player UUIDs and the end time of each restriction or a permanent marker. SpiritScout also stores a pending return on the projecting player so a reconnect can restore their location and flight state.

### Elemental interactions

The [ability inventory and extension guide](elemental-interactions.md) lists the controls, stamina costs and individual switches under `Properties.Interactions`. A contact describes its material and physical state. Use the existing contact, terrain and ownership helpers for new moves. Add coverage to `tests/elements` and keep recovery and owner checks in the restart suites.

The [incoming water stream](elemental-interactions.md#water-timing) uses temporary water blocks. The existing `WaterExtinguishesFire` and `ColdFreezesWater` switches govern interruptions by fire and cold. Check that an interrupted draw restores its path and leaves the source, activation cost and cooldown untouched. Check arrival separately from any remaining charge or preparation.

The shared draw now controls the approach to a WaterSpout wave or a dropped item. Old `Abilities.Water.WaterSpout.Wave.AnimationSpeed` values no longer change that approach. Under `Abilities.Water.TideParcel`, `MaximumTail`, `SourceUnits` and `SourceFlow` no longer apply. `WaterAnimation`, `StreamSpeed` and `TrailPoints` still control the link to the held item after pickup.

The EnergyBeam, Stream and TideParcel cards in `language.yml` refresh independently on upgrade. Each refresh replaces only its previous stock wording. If you wrote custom instructions, check those cards in `/b help` for the new steering and pickup timing.

### Projectile and particle effects

Use the visible attack shape for direct hits. A neighboring target should be safe until part of its body enters that shape. A visual can start inside the caster without triggering the attack.

- Pass the cast to contact queries. They skip the current caster and display entities before selecting the first hit. Another player sharing the same space remains a valid target from the first tick.
- For real block shots, use `ProjectileContact.inBlock(cast, cell, radius)`. For a multi-block wave or arm, check only the cells the cast still owns and shows.
- For a moving display, use `ProjectileContact.between(cast, from, to, halfWidth)` with half its visible width. This covers the path between frames. For round bursts, get candidates with `GeneralMethods.getEntitiesAroundPoint(cast, center, radius)` and check the shape with `overlapsSphere`.
- Use `GeneralMethods.trySetVelocity` for knockback. Use `CastChecks.moveSelf` or `GeneralMethods.tryDirectMotion` for deliberate movement and `DamageHandler.damageSelf` for an explicit cost or backlash. Only opt into `allowsSelfContact()` when the mechanic calls for it, such as riding a selected earth column.
- Solid terrain still has to respect the caster's body. If the owner occupies a rising attack cell, skip that cell and keep the rest of the wave moving.
- For EnergyBeam, LightBeam and DarkBeam, test hits, clashes and obstructions along the same bend the player sees. A straight line between hand and tip can cross a wall or miss a target that the curve reaches.
- Keep terrain clearance, aiming, shield interception, clashes and deliberate splash radii separate. Smaller configured hitboxes still apply. Keep permissions, team checks, protection and damage cancellation in the ability.
- Test a close miss and a direct hit on the same path. Place the bystander after aiming so the test measures contact.

IceBullet, LightShot and DarkBlast use temporary block displays for their moving models. These do not place blocks in the world. The ice cavern and the abilities' hit detection, costs and travel rules remain separate from rendering. No resource pack is required.

Each switch below defaults to `true` in `config.yml`. Set an individual value to `false` for particle-only flight. DarkBlast still requires its separate `Enabled` setting and is off by default.

| Ability | Setting |
| --- | --- |
| IceBullet | `Abilities.Water.IceBullet.BlockDisplays` |
| LightShot | `Spirits.Abilities.Spirits.LightSpirit.LightShot.BlockDisplays` |
| DarkBlast | `Spirits.Abilities.Spirits.DarkSpirit.DarkBlast.BlockDisplays` |

These three models share a limit of 256 display entities. A shot that cannot reserve all its pieces keeps its particle trail. Firing does not require an available display. Source markers are visible to the selecting player. Charge effects follow the ability's own timing, and collision particles appear on accepted clashes that call for at least one removal.

Use the element’s native particles for casts, fallback effects and private solo trails. Water uses splashes and drops, ice uses snowflakes, earth sheds chips of its surface, and fire uses flames or soul flames. Use `SpiritPalette` for spirit effects. Paint keeps the player’s chosen pigment. Lightning shares one light-blue powder display renderer across its bolts. Thunderstorm marks the strike area with a ring of sparks and leaves the descending bolt to that renderer.

LightShot's display switch also controls its impact flash. The shot ends on impact and applies its effects once. Up to 16 flashes can expand at once, each with at most 12 pieces for eight ticks. Reload and shutdown clear them immediately.

Shelter, Alleviate and Light and Dark Spirit charges use the same lit material palettes as their other effects. Each cast reuses its own pieces and removes them on cancellation or completion. WallRun takes its chips from the actual wall block, including its orientation. After a normal boost the chips continue their arc for up to 24 ticks. Canceling the boost removes them immediately. All of these visuals leave terrain unchanged.

Moving displays normally send a new pose every three server ticks. At 20 ticks per second that is 150 ms between samples. A fast turn or projectile can move ahead of its picture. Keep the simulation position on the ability and use it for hits, targeting and protection checks. A display's location describes the last visual sample.

Share one `DisplayMotion` clock across the pieces of a model. Use `DisplayMotion.smooth` for movement and shape interpolation, or just the relevant duration for a single moving property. Keep new casts, obstruction clipping, readiness colors, cancellation and removal responsive between samples. Effects that already update less often can keep their timing. Lightning keeps its sharp changes in stroke length. The three-tick interval applies to moving displays and leaves particles, real blocks and native entities on their own schedules.

For new block displays, use `MovingBlock.spawn` for centered animated models or `DisplaySpawn.block` for a custom initializer. On Spigot 26.3 the tracker sends a snapshot of the initial appearance to each viewer. The helper drops the duplicate pending fields before the entity enters the world. It keeps explicit animation starts and all later changes, including changes by spawn event listeners. Other server implementations use ordinary Bukkit spawning. Keep changes that belong on a later tick outside the initializer.

When checking a server upgrade, compare the initial appearance, movement, animation starts and removal for both an existing viewer and one who arrives after the effect starts. Keep map downloads from the late arrival separate from bandwidth measurements.

### Team Combos

Team Combo Mode uses one saved link per player, independent of Minecraft scoreboard teams. Both players need `bending.command.teamcombo`, included in `bending.player`. One invites with `/b teamcombo <player>`. The other clicks **Accept** or **Decline** within 60 seconds. Acceptance covers future casts with that partner. Use `/b teamcombo` to see status or a pending invitation, and `/b teamcombo leave` to cancel an invitation, end a partnership for both players or exit solo mode.

The sidebar shows **⚡ Team Combos** while the mode is active. Keep `team-links.tsv` with the plugin data. It stores one UUID pair per link and repeats the same UUID for solo mode. Links survive death, logout, world changes, reloads and restarts. Pending invitations and active casts are temporary. If the file is unreadable or has conflicting entries, Team Combo Mode stays unavailable until the file is repaired and loaded again.

The [seven cross-element recipes](ability-guide.md#cross-element-recipes) use the bound moves’ normal controls, sources, weapon restrictions and cooldowns. See `/b help teamcombos` in game. Linked players must be within 12 blocks and in sight of each other when the finisher hits the opener’s live effect. Paired casts leave no combo trail. A miss leaves the casts separate. For BreakingPoint, QuickStrike must hit the ground where the Catapult player took off while that player is still airborne.

After fusion, each player stays on their role slot. MoltenSiege, Cloudburst, Eclipse and BreakingPoint prompt for an ordinary follow-up punch. Sneak cancels the cast and preserves the link.

Operators can enable solo mode with `/b teamcombo solo`. Only solo openers leave a visible combo trail. Each point lasts 120 ticks (six seconds at 20 TPS). Bind both moves in separate slots, cast the opener, switch to the finisher and hit your own effect or trail. Stay on the finisher for both roles’ follow-ups.

Thunderstorm uses Lightning’s bolt renderer and conduction rules. Check the server’s water and metal interaction switches and the ice, copper and rod settings under `Abilities.Fire.Lightning`. The Lightning player aims three strikes, each with its own warning before the bolt falls.

Set `TeamCombos.<Name>.Enabled` (default `true`), `TeamCombos.<Name>.Cooldown` in milliseconds and `Stamina.Abilities.<Name>.Activation` in points. Use the recipe name, such as `DragonDance`. Each move costs its usual stamina even if the finisher misses. On fusion, charge each player `max(0, recipe activation cost − move activation cost)`. For a solo operator, subtract both moves’ activation costs from one recipe cost. There are no refunds.

#### Undertow Rescue

Only the caster binds `UndertowRescue`. From the bank, aim at the linked swimmer and hold Sneak throughout the rescue. The foam picks up the swimmer automatically on arrival. The swimmer can sneak or swim sideways to opt out or leave the current.

Under `Abilities.Water.UndertowRescue`, set `Charge` and `Duration` in ticks for preparation and maximum ride time. `OfferDuration` no longer applies. Pickup starts the `Cooldown` in milliseconds and charges the caster once. The default `Stamina.Abilities.UndertowRescue.Activation` cost is 28.

Operators see the [solo sequence](ability-guide.md#undertow-rescue) in `/b help teamcombos` and `/b help UndertowRescue`. In solo mode, hold Sneak on the bank while aiming at open natural water clear of players. Release Sneak when the foam reaches the mark. Stay on the same slot and swim into the foam lane within 10 seconds for automatic pickup.

For a new move like Undertow Rescue, implement `TeamComboAbility` and override `soloInstructions()` for both help menus. Use `TeamComboManager.connect` to reserve the linked participants for the cast. Recheck the route before payment and check `TeamComboManager.linked` and the move’s safety conditions during the ride. Call `TeamComboManager.end(this)` on removal to release the cast and preserve the saved partnership.

## Fresh player storage

ProjectSevenHavens uses `projectsevenhavens.db` for SQLite, `psh_` tables for SQL storage and the `projectsevenhavens` namespace for saved preferences. It leaves older projects’ databases and tables untouched. On an existing PSH database it can add missing nullable `subelement` and `bending_enabled` columns to `psh_players`. It keeps existing rows. Schema checks compare actual table and column names within the selected database.

The live player's saved bending toggle is authoritative. Login and toggle changes copy it to `psh_players.bending_enabled` for offline `/b who` queries. Unknown values stay blank until the user signs in. A database account without permission to add the column can leave the offline status unavailable.

Automatic PrimalLink records the caster's previous survival or adventure mode, flight permission, flying state and speed in `projectsevenhavens:primal_follow_recovery`. The plugin restores that state on exit, including recovery on reconnect or plugin enable. If another plugin prevents the mode change, PSH restricts movement and bending while it retries. An unresolved spectator return at plugin disable can disconnect the caster for recovery on rejoin. Keep the player data with the world backup.

The plugin also uses player and chunk persistent data for [temporary equipment and terrain recovery](november18-parity.md#recovery-after-an-interruption). Keep the corresponding world and player saves together when restoring a backup.

## Command access

- Only an operator with `bending.command.toggle.all` can run `/b toggle all`. It changes bending for everyone immediately. The same command restores it. Use `/b toggle` for yourself.
- `/b add Water Alex` adds Water immediately. For `/b add avatar` or `/b add all`, review the recipient and proposed elements, then submit the suggested command ending in `--confirm` within 30 seconds. Avatar covers Air, Earth, Fire and Water. All covers every permitted element. An admin replacing another player's elements with `/b choose` also gets a review.
- `/b remove all` removes your permanent elements. Both `/b remove Alex` and `/b remove Alex all` remove Alex's permanent elements. Specify the player and element to remove just one. If a name could also mean an element, use both arguments.
- `/b permaremove` targets you unless you supply a player name. Repeating the command lifts the suspension without restoring removed elements or bindings.
- `/b temp add Alex Water 30m` grants access. Extend and reduce change only active timers, including when you specify `all`. Linked subelements follow the parent. Grant `bending.command.temp` and the specific action permission. Use `/b temp add` in place of the old `tempadd` and `addtemp` shortcuts.
- `/b cooldown reset Alex AirBlast` clears one timer. Use `/b cooldown reset Alex all` for every timer. The set action takes a timer and a duration.
- `/b debug` writes a local `debug.txt` even without PlaceholderAPI. A new successful export replaces the last report.
- Start the server with the updated JAR to apply the new command registration. Paint now uses `/b paintcolor` and checks both `bending.ability.paint` and its child `bending.command.paintcolor`.

## Presets

Use `/b preset` to see the sets, `/b preset save <name>` to store the current nine slots, `/b preset load <name>` to equip one and `/b preset remove <name>` to delete it. `/psh` also works. A load requires every saved move to be available and permitted. Finish an active multi-ability before editing named presets.

The first page of your own preset list shows starters you can use. Hover to preview the slots, then click to fill in the load command. These shared sets use no personal save slots. A personal save of the same name takes priority.

| Starter | Slots 1 to 9 |
| --- | --- |
| `default_water` | WaterManipulation, Torrent, Surge, WaterRing, OctopusForm, WaterArms, WaterSpout, WaterBubble, Purify |
| `default_fire` | FireBlast, FireShots, FireBreath, FireShield, FireBurst, Backdraft, FireJet, HeatControl, WallOfFire |
| `default_earth` | EarthBlast, RaiseEarth, Push, Pull, EarthArmor, EarthGrab, EarthSurf, Catapult, Collapse |
| `default_air` | AirBlast, AirSwipe, AirSuction, AirShield, AirBurst, Crosswind, AirStep, AirScooter, AirSpout |
| `default_chi` | RapidPunch, QuickStrike, SwiftKick, Paralyze, Smokescreen, RopeArrow, HighJump, AcrobatStance, WarriorStance |
| `default_spirit` | SpiritStruck, EnergyScreech, SpiritTether, Vortex, Swap, Vanish, Agility2, Float2, SelfScale |
| `default_light` | Lumen, LightAgility, LightBeam, LightBarrier, Alleviate, LightTether, Shelter, LightForm, LightShot |
| `default_dark` | Strike, DarkAgility, DarkBeam, Shackle, Sap, DarkTether, Onslaught, Shadow, Intoxicate |

Edit these eight names in `presets.yml` to customize the shared hotbars. Apply edits with `/b reload`. Use an empty list (`[]`) to disable a starter. Startup fills missing names and preserves existing lists. The eight starter names use the ordinary `bending.command.preset.bind` permission for self-loading. Other server presets still require `bending.command.preset.bind.external`. Separate entries control temporary Corrupt and Purify swaps.

Use `/b preset export <name>` to share a preset and `/b preset import <code>` to save a shared one. The load action always looks for a saved name. Viewing another player's presets with `/b preset list Alex 1` requires both `bending.command.preset.list` and `bending.command.preset.list.other`. The latter is included in `bending.admin`.

The swap-hands key exchanges the nine ordinary slots with `offhand_swap`. An ordinary combo that accepts the empty-hand swap gesture consumes it before the preset exchange. Team Combos leave this key available. The first swap stores the current set and starts with an empty hotbar. A second swap restores the stored set. An accepted exchange ends the outgoing casts, including WaterArms and Flight controls. Canceling the event or failing the incoming eligibility check leaves both sets in place.

The reserved set counts first against `Properties.MaxPresets` and the player's preset permission. Other names follow in alphabetical order. If a limit is lowered, the player can still list, export or remove saved presets beyond it. Raising the limit restores access without recreating them.
