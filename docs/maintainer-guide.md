# ProjectSevenHavens maintainer guide

Start here: [Build](#build) · [Test](#tests) · [Issues and PRs](#issues-and-pull-requests) · [Configuration](#server-configuration)

ProjectSevenHavens is a standalone Minecraft Java server plugin for elemental bending and spirit abilities. Java sources are under `src/main/java/com/projectsevenhavens/`. The plugin descriptor and bundled defaults are in [`src/main/resources/`](../src/main/resources/). Keep [upstream license notices](../src/main/resources/META-INF/NOTICE.txt) with the source and JAR.

## Build

From the repository root, use JDK 25 and Maven 3.9.9, the versions used for the Spigot 26.3 validation. Check your environment before building:

```sh
java -version
mvn -version
mvn -B -ntp clean package
```

Install the shaded `target/ProjectSevenHavens-<version>.jar` on a test server. Do not install `original-*.jar`. The POM pins a Spigot API snapshot and declares optional integration APIs as provided dependencies. A build with an already-populated Maven cache passed; clean dependency resolution on a new machine is not yet verified.

Before a release, build the exact commit from a fresh checkout with an empty Maven repository (set `-Dmaven.repo.local` to an empty directory) and no inherited `localrepo/`. If resolution fails, report the exact missing artifact and repository; do not commit private jars. Record the commit SHA, build JDK, runtime JDK, Spigot build and JAR checksum. The Java 21 compiler target and `plugin.yml` API version are not promises of runtime compatibility. The tested server was Spigot 26.3 (`4665-Spigot-bed90fc-227878d`) on Temurin 25.0.5.1+2.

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

See the [current Spigot verification record](november18-parity.md#verification) for the tested artifact and the [Wave 173 baseline](avatarwilds-parity.md#verification-record) for earlier results.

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

## Fresh player storage

ProjectSevenHavens uses `projectsevenhavens.db` for SQLite, `psh_` tables for SQL storage and the `projectsevenhavens` namespace for saved preferences. It leaves older projects’ databases and tables untouched. On an existing PSH database it can add missing nullable `subelement` and `bending_enabled` columns to `psh_players`. It keeps existing rows. Schema checks compare actual table and column names within the selected database.

The live player's saved bending toggle is authoritative. Login and toggle changes copy it to `psh_players.bending_enabled` for offline `/b who` queries. Unknown values stay blank until the user signs in. A database account without permission to add the column can leave the offline status unavailable.

Automatic PrimalLink records the caster's previous survival or adventure mode, flight permission, flying state and speed in `projectsevenhavens:primal_follow_recovery`. The plugin restores that state on exit, including recovery on reconnect or plugin enable. If another plugin prevents the mode change, PSH restricts movement and bending while it retries. An unresolved spectator return at plugin disable can disconnect the caster for recovery on rejoin. Keep the player data with the world backup.

The plugin also uses player and chunk persistent data for [temporary equipment and terrain recovery](november18-parity.md#recovery-after-an-interruption). Keep the corresponding world and player saves together when restoring a backup.

## Presets

Use `/b preset` to see the sets, `/b preset save <name>` to store the current nine slots, `/b preset load <name>` to equip one and `/b preset remove <name>` to delete it. `/psh` also works. A load requires every saved move to be available and permitted. Finish an active multi-ability before editing named presets.

The swap-hands key exchanges the nine ordinary slots with `offhand_swap`. A combo that accepts the empty-hand swap gesture consumes it before the preset exchange. The first swap stores the current set and starts with an empty hotbar. A second swap restores the stored set. An accepted exchange ends the outgoing casts, including WaterArms and Flight controls. Canceling the event or failing the incoming eligibility check leaves both sets in place.

The reserved set counts first against `Properties.MaxPresets` and the player's preset permission. Other names follow in alphabetical order. If a limit is lowered, the player can still list, export or remove saved presets beyond it. Raising the limit restores access without recreating them.
