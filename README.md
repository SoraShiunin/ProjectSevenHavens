# ProjectSevenHavens

**AI Powered and AI Assisted** · **Independent project** · **In development**

ProjectSevenHavens brings elemental bending, Chi blocking and Spirit powers to Minecraft Java Edition. Bind moves to your hotbar, steer shots in flight and combine attacks with a partner. Players can join with a vanilla client.

[**Watch the 15-second gameplay trailer**](https://github.com/user-attachments/assets/ffdaefa0-c4a8-40d9-93eb-3ca3f27837d8) · [Download 2.0.0](https://github.com/SoraShiunin/ProjectSevenHavens/releases/tag/v2.0.0) · [Installation](#installation) · [Patch notes](PATCH_NOTES.md)

**Server owners upgrading to 2.0.0** need Java 25 with native access enabled. One JAR includes the Blood libraries for Windows x64 and Linux x64 with glibc. **Linux is untested.** If your host cannot load native libraries, the previous [portable Java release, 1.2.0](https://github.com/SoraShiunin/ProjectSevenHavens/releases/tag/v1.2.0), remains available for Spigot 26.3.

## Try your first move

Open `/elements` to choose a style. Try `/b help Push` to see an ability’s controls, then use `/b bind Push 2` as an earthbender. Select slot 2, aim at exposed earth within six blocks and left-click. You can also pull pieces out of a settled RaiseEarth wall.

Prefer a different style? Carry an arrow and use RopeArrow to climb a ledge as a Chi blocker, or explore the Light, Dark and neutral Spirit abilities. The [ability guide](docs/ability-guide.md) lists controls, costs and requirements.

## Team combos

Invite a partner with `/b teamcombo <player>`. They have 60 seconds to click **Accept**. Your link lasts across sessions until either of you runs `/b teamcombo leave`. Use `/b help teamcombos` to see which of the **17 team combos** are available to you.

- **16 recipes combine two moves.** For DragonDance, have your partner launch FireBlast. Sweep AirSwipe through the moving fireball, then turn to steer the dragon. For WaterSaw, cross two WaterManipulation streams near water you can both bend. Hold Sneak together while the second player steers.
- **UndertowRescue** goes directly on the rescuer’s hotbar. Stand on shore, aim at your swimming partner within seven blocks and hold Sneak to bring them back. They can swim sideways or sneak to leave the current.

Operators can try both roles with `/b teamcombo solo`. See the [full recipes and solo controls](docs/ability-guide.md#team-combos).

## In-game previews

### Abilities scoreboard

The gold arrow marks your selected slot. Here, Torrent is selected in slot 3 and the region is open for bending.

<p align="center">
  <a href="docs/screenshots/abilities-scoreboard.png"><img src="docs/screenshots/abilities-scoreboard.png" alt="The Abilities scoreboard shows nine color-coded slots, with Torrent selected in slot 3 and the region marked Open."></a>
</p>

### WhistleCall preview

Hover over WhistleCall in the Air menu to see how it works. Hold Sneak to call your cats, wolves and nearby farm animals. Pets that were sitting sit again when they arrive.

[![WhistleCall in Air’s Utility tab with a tooltip explaining the Sneak control and the need for a clear path.](docs/screenshots/whistlecall-preview.png)](docs/screenshots/whistlecall-preview.png)

[See the element picker, command help and Air passives](#menu-gallery)

## Installation

Version **2.0.0** targets **Spigot 26.4.1 and 26.3** on **Java 25**. Use a Windows x64 server or a Linux x64 server with glibc. The Linux build has not been tested. Players need no client mod or resource pack.

1. Stop the server. If you’re upgrading, back up your world, plugin data and database. Keep the existing ProjectSevenHavens data folder in place.
2. Download [`ProjectSevenHavens-2.0.0.jar`](https://github.com/SoraShiunin/ProjectSevenHavens/releases/tag/v2.0.0) and put it in `plugins/`. Remove the previous ProjectSevenHavens JAR so only one copy remains.
3. Add `--enable-native-access=ALL-UNNAMED` to the server’s Java options **before** `-jar`. Keep your existing server JAR name and memory settings. A minimal launch command is `java --enable-native-access=ALL-UNNAMED -jar spigot.jar nogui`.
4. Start the server. Run `/b version` to confirm 2.0.0. Operators can run `/hb` to check that Blood is active.

The plugin extracts the matching native library into its data folder. The server must be able to write there and load the library. If loading fails, ProjectSevenHavens stays disabled. There is no Java fallback.

Start in a test world. A few moves make permanent terrain edits, and pending plant or dried-block regrowth can be lost when the server shuts down.

## Resources

| I want to… | Go here |
| --- | --- |
| **Learn a move** | [Ability guide](docs/ability-guide.md) · [Elemental interactions](docs/elemental-interactions.md) |
| **Follow development** | [Discord announcements](https://discord.com/channels/1580510587480309822/1580511017731887135) or [GitHub pull requests](https://github.com/SoraShiunin/ProjectSevenHavens/pulls). Discord channel links are for server members. |
| **Contribute or build from source** | [Contributor guide](CONTRIBUTING.md). See the [maintainer guide](docs/maintainer-guide.md) for tests and configuration. |
| **Report a bug** | [GitHub Issues](https://github.com/SoraShiunin/ProjectSevenHavens/issues/new) or [Discord #issues](https://discord.com/channels/1580510587480309822/1580511661293572217). Include your server OS, architecture, Spigot, Java and plugin versions, plus steps to reproduce the issue. Remove secrets and player data from logs. |

## Find a command

Open `/elements` to review an element or `/b help` to browse commands. Use `/b display binds` to see your hotbar. `/b clear 3` clears slot 3, while `/b clear` clears every slot. Save your current binds before copying someone else's hotbar.

For a ready-made hotbar, open `/b preset` and hover over a starter to see all nine slots. Click its name and press Enter to load it, or type `/b preset load default_water` if you bend Water. Loading replaces your current binds. Use `/b preset save mine` first if you want to switch back later with `/b preset load mine`.

Use `/b paintcolor #8FC8F5` to choose a color for new Paint strokes. For example, try `/b paintcolor E85D45` for red. A six-digit color works with or without the # sign.

## Steer and combine moves

With EarthBlast or WaterManipulation selected, tap Sneak to mark a source. Aim and left-click to launch. Punch during cooldown to steer. If your server enables [repeat draws](docs/elemental-interactions.md#repeat-draws), keep the slot selected and punch after cooldown to draw again from a nearby source.

Try **PhaseChange** on natural ice. Hold Sneak to melt it, release, then aim at the exposed water and left-click to freeze it again. You can also freeze a moving WaterRing shot while the other portions stay liquid. Open `/b help interactions` to see which reactions your server enables.

## If your Spirit changes

Corrupt can turn a Light Spirit into a Dark Spirit. Purify does the reverse. Your hotbar switches with you. **Death or logout restores your previous Spirit and bindings.** Type `/b spirit keep` while switched to make your new Spirit and current hotbar permanent.

Want to pick the slots yourself? Arrange them while you have the matching Spirit, then use `/b preset save darkspiritcorrupt` or `/b preset save lightspiritpurify`. Otherwise the server supplies the moves.

## Menu gallery

### Choose your element

Open `/elements` and hover over Fire to see its Lightning, Combustion and Blue Fire branches before you choose.

[![The element picker shows Fire’s three available branches and the option to review the choice.](docs/screenshots/choose-your-element.png)](docs/screenshots/choose-your-element.png)

### Command help

Open `/b help` and hover over a command to see its shortcut. Here, **Benders** shows `/b who` and its shorter form, `/b w`.

[![The color-coded bending help menu with the Benders command and its shortcut visible.](docs/screenshots/bending-help.png)](docs/screenshots/bending-help.png)

### Air passives

The Passives tab shows which abilities are on. In this example, GracefulDescent is off while AirAgility, AirSaturation and QuietStep are on.

[![Air’s Passives tab lists four abilities with green On and red Off indicators.](docs/screenshots/air-passives.png)](docs/screenshots/air-passives.png)

## Ability gallery

[![A player uses FireJet to fly above a badlands canyon at dusk.](docs/artwork/firejet.png)](docs/artwork/firejet.png)

<p align="center">
  <a href="docs/artwork/torrent.png"><img src="docs/artwork/torrent.png" width="49%" alt="Torrent forms a ring of water blocks around a player on a frozen lake."></a>
  <a href="docs/artwork/spirit-beams.png"><img src="docs/artwork/spirit-beams.png" width="49%" alt="LightBeam and DarkBeam meet above a pool in a lush cave."></a>
</p>

*AI-generated artwork of FireJet, Torrent, and a clash between LightBeam and DarkBeam. In-game effects may look different.*

## How Blood fits in

The source includes the Blood rules and the Java code that connects them to Spigot. Blood handles cast timing, stamina, targeting and parts of each ability family. Java reads the world, tracks active casts and applies effects. Some gameplay decisions still live in Java. The port is partial, and **0.5.1** identifies the internal Blood integration. The plugin version is **2.0.0**.

## Support development

[Leave an optional tip on Ko-fi](https://ko-fi.com/safirey). Tips help cover the subscriptions and tools I use to build and test ProjectSevenHavens, including ChatGPT and Codex. You don't have to pay to use the plugin. Bug reports and testing help too.

## Development credits

Inspired by [ProjectKorra](https://github.com/ProjectKorra/ProjectKorra), [Spirits](https://github.com/SoraShiunin/Spirits-Random-Stuff-), and other bending addons. ProjectSevenHavens is independently developed. [Upstream license notices](src/main/resources/META-INF/NOTICE.txt) are included with the source and JAR.

OpenAI models and [OpenAI Codex](https://openai.com/codex/) are used in active development, including working through compatibility changes, reviewing code, and writing documentation. Thanks to the OpenAI and Codex teams for building tools that help make this project possible.

**AI Powered and AI Assisted** describes how the project is developed. Players do not need an AI account or service to play.
