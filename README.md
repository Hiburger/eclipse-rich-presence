# Discord Rich Presence for Eclipse (Linux/MacOS)

It shows what you're working on in Eclipse as your Discord status.  
This codebase has been carefully reviewed by an human.

**What you see in Discord:**
- Details: `Editing Main.java`
- State: `Working on my-project`
- Elapsed time since Eclipse started

---

## Requirements

- Eclipse 2024-09 or newer (tested on 4.42)
- macOS or Linux (Windows not supported)
- Discord desktop app (native install, not Flatpak/Snap)
- JDK 21+ only if building from source

## Install

A prebuilt jar is in `dist/`, no build needed:

```sh
# Quit Eclipse first, then:
./install.sh
```

The script finds Eclipse automatically in common locations. If it's elsewhere:

```sh
export ECLIPSE_HOME="/path/to/eclipse"   # folder containing plugins/
./install.sh
```

Then reopen Eclipse. If presence doesn't show up right away, restart Eclipse once more, and make sure Discord has **Settings → Activity Privacy → "Share your detected activities"** enabled.

Manual alternative: copy `dist/com.gabriel.eclipse.discordpresence_1.0.0.jar` into `<Eclipse>/dropins/plugins/` and restart.

## Build from source

Only needed if you modify the code:

```sh
./build.sh && ./install.sh
```

## Privacy

File and project names are shown by default. To hide them, add to `-vmargs` in `eclipse.ini`:

```ini
-Ddiscord.presence.hideFile=true
-Ddiscord.presence.hideProject=true
```

## Uninstall

```sh
./uninstall.sh
```

Then restart Eclipse.

## Troubleshooting

- **Nothing in Discord:** Discord app running and logged in? Activity sharing enabled? Try opening an actual file, not an empty editor. Restart Eclipse (twice after first install).
- **No file/project shown:** click into a source file, or check the `hideFile`/`hideProject` flags above.
- **Updates feel laggy:** Discord rate-limits presence updates; the plugin sends at most one every 4 seconds.
- **Linux:** Flatpak/Snap Discord won't work (sandboxed IPC socket), use the native `.deb`. Eclipse in a read-only location won't work either.

## License
GPLv2 (of course)
