# ProjectSevenHavens

**AI Powered and AI Assisted** · **Independent project** · **In development**

ProjectSevenHavens is an independent Minecraft Java server plugin that adds elemental bending and spirit powers. Players choose a style, bind moves to hotbar slots, and use them to fight, move around, and chain abilities into combos.

---

## What you can do

- **Bend the elements.** Choose air, water, earth, or fire and build a hotbar around the moves you like to use.
- **Use Chi mobility.** Carry an arrow, bind RopeArrow and throw it toward a ledge. Hold sneak to pull yourself up.
- **Play as a spirit.** Explore Light, Dark, or neutral spirit styles with their own active abilities, passives, and combos.

[**Watch the 15-second gameplay trailer**](https://github.com/user-attachments/assets/ffdaefa0-c4a8-40d9-93eb-3ca3f27837d8) · [Download version 1.2.0](https://github.com/SoraShiunin/ProjectSevenHavens/releases/tag/v1.2.0) · [Installation](#installation)

**Version 1.2.0** adds 16 [team combos](docs/ability-guide.md#team-combos). Invite a partner with `/b teamcombo <player>` and cross your bending moves to create a fire dragon, steer a water saw or ride a wall of earth. [Read the patch notes](PATCH_NOTES.md) for the full list and upgrade steps.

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

Use **Spigot 26.3** with **Java 25**. Players can use a vanilla client. The plugin works without a resource pack or extra plugins.

1. Stop your server. If you’re upgrading, save your plugin data and database first.
2. Download `ProjectSevenHavens-1.2.0.jar` from [Releases](https://github.com/SoraShiunin/ProjectSevenHavens/releases/tag/v1.2.0). Replace any older ProjectSevenHavens JAR in `plugins/` so only one copy remains.
3. Start the server and run `/b version` to confirm 1.2.0. Open `/elements` to choose a style and `/b help` to explore its moves.

Start in a test world. A few moves make permanent terrain edits, and pending plant or dried-block regrowth can be lost when the server shuts down.

## Start here

| I want to… | Go here |
| --- | --- |
| **Try a build** | [GitHub Releases](https://github.com/SoraShiunin/ProjectSevenHavens/releases). Use the installation steps and tested versions listed for that release. |
| **Learn a move** | [Ability guide](docs/ability-guide.md). Find the controls, combo steps, costs and requirements for each move, including the Sound, Daggers and Energy branches. |
| **Follow development** | [Discord announcements](https://discord.com/channels/1580510587480309822/1580511017731887135) or [GitHub pull requests](https://github.com/SoraShiunin/ProjectSevenHavens/pulls). Discord channel links are for server members. |
| **Contribute or build from source** | [Contributor guide](CONTRIBUTING.md). See the [maintainer guide](docs/maintainer-guide.md) for tests and configuration. |
| **Report a bug** | [GitHub Issues](https://github.com/SoraShiunin/ProjectSevenHavens/issues/new) or [Discord #issues](https://discord.com/channels/1580510587480309822/1580511661293572217). Include your Minecraft, server, Java, and plugin versions, plus steps to reproduce and what you expected to happen. Remove secrets from logs before posting. |

## Find a command

Open `/elements` to review an element or `/b help` to browse commands. Use `/b display binds` to see your hotbar. `/b clear 3` clears slot 3, while `/b clear` clears every slot. Save your current binds before copying someone else's hotbar.

For a ready-made hotbar, open `/b preset` and hover over a starter to see all nine slots. Click its name and press Enter to load it, or type `/b preset load default_water` if you bend Water. Loading replaces your current binds. Use `/b preset save mine` first if you want to switch back later with `/b preset load mine`.

Use `/b paintcolor #8FC8F5` to choose a color for new Paint strokes. For example, try `/b paintcolor E85D45` for red. A six-digit color works with or without the # sign.

## Try Push with Earthbending

Use `/b bind Push 2` to put Push in slot 2. Aim at earth within six blocks and left-click to throw up to three adjacent blocks along your line of sight. Try raising a wall with RaiseEarth, then switch to Push and punch a section of the wall once it settles. On flat ground, tap sneak while looking at a block to mark a row. Look ahead into open space and punch to throw it. Thrown pieces leave gaps for about two minutes, even after they hit. When a raised pillar expires, the original ground returns without rebuilding the missing pieces. The usual bending requirements for sand, metal and lava still apply.

By default a volley travels at 0.9 blocks per tick for up to 18 blocks, costs 30 stamina and has a 3.5-second cooldown. Each target takes at most one hit per volley. Solid cover and AirShield stop the incoming blocks.

## Repeat a cast

Choose your first terrain source yourself. Once a draw succeeds, stay on the same ability and slot to draw again nearby. The move still needs a usable source, the required amount of material, enough stamina and a finished cooldown. Switch slots to clear the selection. [See which moves support repeat draws](docs/elemental-interactions.md#repeat-draws).

Tap sneak to mark a block with EarthBlast or select a source with WaterManipulation. Aim and left-click to launch. EarthBlast lifts a full block and moves it one cell every four ticks, about five blocks per second. WaterManipulation moves up to four cells every five ticks, about 16 blocks per second in straight flight. Both clear their path behind them. Punch during cooldown to steer.

With dynamic sourcing on, keep aiming and punch after cooldown to draw again. You can also tap Shift in open air and click a little early. WaterManipulation can start at a river and then use nearby plants, ice, snow or other valid sources. Your subelements and the move’s usual source rules still apply.

## Combine abilities

Open `/b help interactions` to browse the 13 reactions and see which ones the server has enabled. Use the page arrows or type `/b help interactions 2`.

Try `/b bind Pull 1` with Push in slot 2. Punch exposed earth, wait for the blocks to hover, then turn and launch them with Push. Or form a WaterRing, switch to PhaseChange to freeze the orbit, then switch back to throw ice shards.

Sprint on bendable ground and left-click once to ride EarthSurf. Once you’re moving, release sprint and steer with your view. Tap sneak to dismount. For a small correction to either FireBlast shot, keep it selected and turn your view.

[Elemental interactions and controls](docs/elemental-interactions.md) explains how to climb or descend with IceBridge, which objects Crosswind moves and how terrain returns after a cast. The [ability guide](docs/ability-guide.md) shows how to freeze a moving stream, roll up a wall in EarthSphere or launch a combo with a double tap of Sneak.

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

## Roadmap

### In progress
- Get ProjectSevenHavens running on newer Spigot versions and refine its bending and spirit abilities.
- Check ability behavior in-game and distinguish what’s working from what still needs testing.

### Next
- Build on a clean setup and document the exact Minecraft, Spigot, and Java versions that pass.
- Keep installation steps, known issues and tested abilities up to date for each release.
- Use tester feedback to prioritize broken behavior and missing compatibility.

### Later
- Expand the roster of bending and spirit abilities.
- Explore compatibility with other addons where it makes sense.

## Support development

[Leave an optional tip on Ko-fi](https://ko-fi.com/safirey). Tips help cover the subscriptions and tools I use to build and test ProjectSevenHavens, including ChatGPT and Codex. You don't have to pay to use the plugin. Bug reports and testing help too.

## Development credits

Inspired by [ProjectKorra](https://github.com/ProjectKorra/ProjectKorra), [Spirits](https://github.com/SoraShiunin/Spirits-Random-Stuff-), and other bending addons. ProjectSevenHavens is a separate project, not an official release of either. [Upstream license notices](src/main/resources/META-INF/NOTICE.txt) are included with the source and JAR.

OpenAI models and [OpenAI Codex](https://openai.com/codex/) are used in active development, including working through compatibility changes, reviewing code, and writing documentation. Thanks to the OpenAI and Codex teams for building tools that help make this project possible.

**AI Powered and AI Assisted** describes how the project is developed. Players do not need an AI account or service to play.
