# Server configuration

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

Old `avatarstate.yml`, `stamina.yml`, `spirits.yml`, and `server-owner.yml` files are not imported, overwritten, or deleted. New sections start with defaults unless already present. The plugin does not clear an existing `config.yml`, `language.yml`, or `presets.yml`. Player data, databases, and worlds are not affected by this layout change.
