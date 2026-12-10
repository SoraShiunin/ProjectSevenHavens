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

[`tests/`](../tests/) contains manual Spigot regression harnesses, not Maven/JUnit tests. `mvn package` builds the plugin but does not run these harnesses.

| Harness | What it checks | Passing log |
| --- | --- | --- |
| [Owner settings](../tests/owner/) | Fresh config generation, consolidated sections, and server overrides across `/b reload` and restart. | `OWNER_SETTINGS GENERATION_AND_RELOAD_PASS` then `OWNER_SETTINGS RESTART_AND_RELOAD_PASS` |
| [Stamina](../tests/stamina/) | Ordinary players and operators pay stamina unless explicitly exempted; checks ability costs, exhaustion, flight, feedback and rejoin behavior. | `STAMINA_REGRESSION PASS` |

Compile each harness separately against the packaged plugin and the matching Spigot API classpath. Build a test JAR containing the compiled classes and that harness directory's `plugin.yml` at its root. Put the plugin JAR and **one harness JAR** in a disposable, loopback-only Spigot server with a fresh world and no real player data. Both harnesses stop the server. For owner settings, start with no `owner-phase.txt` in the test server directory, then restart in the **same** directory for the second phase. Check the log markers rather than relying on the server exit code. For gameplay changes, also reproduce the relevant ability or command in-game; the harnesses do not cover every ability or the MySQL deployment path.

## Issues and pull requests

- **Bug report:** Use the [issue chooser](https://github.com/SoraShiunin/ProjectSevenHavens/issues/new/choose). Include the plugin commit or version, Minecraft/Spigot version, Java version, steps, expected behavior, actual behavior, and only the relevant redacted logs.
- **Suggestion:** Describe what you'd like to change, who it helps, and how we'd know it improved the game.
- **New ability:** Include the element or spirit type, inputs, effect, costs and cooldown, and how other players can react to it.
- **Pull request:** Use a focused branch unless the maintainer directs otherwise. In the description include **Summary**, **Related issue**, **How tested** (exact commands and results), and **Config or player-data impact**. Say what you couldn't test. Don't publish a release or change repository visibility as part of opening a PR.

### GitHub and Discord

Keep [`.github/`](../.github/) in the repo: it holds the issue forms, funding configuration and Discord notifier. Webhook URLs belong in GitHub Actions secrets, never in the workflow or logs. The notifier runs with no GitHub token permissions and must not check out or run PR code. Do not trigger notification tests as part of a routine build. Never post private issue content or player data to Discord.

## Server configuration

**Upgrade note:** This version starts player data fresh. Back up the existing plugin folder and database before installing it; old data is left untouched and will not be imported.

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

Old `avatarstate.yml`, `stamina.yml`, `spirits.yml`, and `server-owner.yml` files are not imported, overwritten, or deleted. New sections start with defaults unless already present. The plugin does not clear an existing `config.yml`, `language.yml`, or `presets.yml`. The configuration layout does not delete player data or worlds. The separate storage change below starts player data fresh.

## Fresh player storage

This version uses `projectsevenhavens.db` for SQLite, `psh_` tables for SQL storage, and the `projectsevenhavens` namespace for saved preferences. It does not load, migrate, or delete previous player data. Keep a backup of the plugin data folder and database before upgrading. Existing configurations are not erased. Use `/b` or `/psh` for commands.
