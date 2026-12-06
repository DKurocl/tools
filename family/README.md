# :family, the look of every owner app

One Android library: theme (`FamilyTheme`, Google Sans Flex, wallpaper colours, `Surfaces`), the page
(`PageScaffold`, `FamilyTopBar`), rows and switches (`FamilyRow`, `SwitchRow`, `PixelSwitch`,
`MainSwitchBar`, `ChoicePage`, `AccentDisc`, `EntryIcon`), choices (`FamilyChip`, `ConnectedChoice`), buttons (`FamilyButton`),
the bottom bar (`FamilyNavBar`) with icons that morph (`MorphSymbol`, `MorphIcons`), the main action
(`FamilyFab`), symbols (`Symbol`, `Glyph`), numbers (`RollingNumber`), haptics (`Haptics`), the start
(`SplashHandoff`), status cards (`HeroCard`, `StatTile`, `StatGrid`, `Status`) and hierarchical navigation
(`PageHost`). The rules for using them are in `docs/FAMILY-STYLE.md`.

On screens with a FAB, put `MessageBar(messages) { FamilyNavBar(...) }` in the scaffold's bottom
bar slot so visible messages lift the action and reserve space above navigation.

- Use it as is. If something is missing, add it here and to the Design Lab (`examples/design-lab`), then use it.
- Icons: `tools/glyphs.txt` lists the static symbols; `python3 tools/symbols.py <outlined.ttf>` rebuilds
  the font and `Glyphs.kt`. `tools/morph_data.py` rebuilds `MorphGlyphData.kt` (the contours of the
  icons that morph). Both read Google's Material Symbols Outlined variable font, the cut Google's own apps draw with.
- A supported bottom-bar icon without an assigned gesture changes between its outline and filled states.
  Changes to assigned gestures require an owner decision.
- Tests: `MorphFilmTest` checks every icon gesture returns to rest and renders a film strip;
  `NavFilmTest` renders the bar mid-switch. Look at them after any change.
- Existing apps: `python3 scripts/sync_family.py <repo>` copies this module over theirs.

## Check an app from the pixel-apk checkout

Each command compares the app's module, portable skill and published style guide.
Use the script in this checkout so an old app copy cannot certify itself.

```sh
python .agents/skills/pixel-apk/scripts/check_family.py ../alerts
python .agents/skills/pixel-apk/scripts/check_family.py ../battery
python .agents/skills/pixel-apk/scripts/check_family.py ../files
python .agents/skills/pixel-apk/scripts/check_family.py ../tools
python .agents/skills/pixel-apk/scripts/check_family.py ../music
python .agents/skills/pixel-apk/scripts/check_family.py ../vpn
python .agents/skills/pixel-apk/scripts/check_family.py ../earbuds
python .agents/skills/pixel-apk/scripts/check_family.py ../tv
python .agents/skills/pixel-apk/scripts/check_family.py ../books
```

In the app's migration phase, use `sync_family.py` in place of `check_family.py` with the same path. Extra source files are listed before any writes. Move app-owned files to the app module or promote shared parts first. The checker ignores Android module build output and Python bytecode. Missing modules in the five migration candidates are expected until Phase C.
