# Music Player V2

A **production-ready JavaFX 21 desktop music player** built with Java 17, Maven, and clean MVC architecture.  
Supports MP3, FLAC, OGG, WAV, AAC, M4A, AIFF, and more — with metadata, album art, playlists, equalizer, and dual themes.

---

## ✨ Features

| Feature | Details |
|---|---|
| **Playback** | Play / Pause / Stop / Previous / Next |
| **Seek bar** | Draggable, shows current time & total duration |
| **Volume** | Slider + keyboard Up/Down |
| **Shuffle** | Toggle button; reshuffles after all tracks played |
| **Repeat** | NONE → ALL → ONE (cycles on click) |
| **Metadata** | Title, artist, album, duration extracted via jaudiotagger |
| **Album art** | Embedded artwork displayed; graceful fallback placeholder |
| **Drag & drop** | Drop audio files or entire folders onto the window |
| **Playlist** | Add, remove, drag-to-reorder, search/filter in real time |
| **Save / Load** | JSON playlist format; last playlist auto-restored on relaunch |
| **M3U export** | File → Export as M3U… |
| **Themes** | Light & Dark (persisted across sessions) |
| **3-band EQ** | Bass / Mid / Treble sliders via JavaFX AudioEqualizer |
| **Resume** | Remembers per-track playback position |
| **Keyboard shortcuts** | See table below |
| **Settings persistence** | Volume, theme, window geometry, EQ saved to `~/.musicplayer/settings.json` |

### Keyboard Shortcuts

| Key | Action |
|---|---|
| `Space` | Play / Pause |
| `←` | Seek −10 s |
| `→` | Seek +10 s |
| `↑` | Volume +5% |
| `↓` | Volume −5% |
| `Ctrl+O` | Open files |
| `Ctrl+D` | Open folder |
| `Ctrl+S` | Save playlist |
| `Ctrl+L` | Load playlist |
| `Ctrl+Q` | Exit |

---

## 🛠 Requirements

| Requirement | Version |
|---|---|
| Java | **17** or newer (tested with Temurin 17 & 21) |
| Maven | **3.8+** |
| OS | Windows 10+, macOS 12+, Ubuntu 22.04+ |
| Audio codecs | JavaFX Media (MP3/WAV bundled); FLAC/OGG via GStreamer (Linux) |

> **Windows / macOS**: JavaFX Media ships with native MP3 and AAC decoders — no extra setup needed.  
> **Linux**: Install GStreamer for MP3/FLAC: `sudo apt install gstreamer1.0-plugins-good gstreamer1.0-plugins-ugly`

---

## 🚀 Build & Run

### 1 · Clone / open the project

```bash
cd "Music player V2"
```

### 2 · Build (compiles + runs tests + creates fat JAR)

```bash
mvn clean package
```

Output: `target/musicplayer-1.0.0-jar-with-dependencies.jar`

### 3 · Run via Maven (recommended during development)

```bash
mvn javafx:run
```

### 4 · Run the fat JAR

```bash
java -jar target/musicplayer-1.0.0-jar-with-dependencies.jar
```

> **Note**: The fat-jar bundles all dependencies but **not** the native JavaFX libraries. If you see `Graphics Device initialization failed`, run via `mvn javafx:run` instead or add `--module-path <path-to-javafx-sdk>/lib --add-modules javafx.controls,javafx.fxml,javafx.media` to the command line.

### 5 · Run tests only

```bash
mvn test
```

---

## 🎵 Adding Music (Demo Commands)

```bash
# The fastest way: drag a folder onto the player window once it's running.

# Or: add files via the toolbar "＋ Files" button.

# Via command in a script (shell example)
# Open the app, then drop a folder:
explorer "C:\Users\YourName\Music"   # Windows: drag from Explorer window
open ~/Music                          # macOS: drag from Finder
```

---

## 📁 Project Structure

```
Music player V2/
├── pom.xml                              ← Maven build descriptor
├── src/
│   ├── main/
│   │   ├── java/
│   │   │   ├── module-info.java
│   │   │   └── com/musicplayer/
│   │   │       ├── Launcher.java        ← Fat-jar entry point
│   │   │       ├── MusicPlayerApp.java  ← JavaFX Application
│   │   │       ├── model/
│   │   │       │   ├── Track.java
│   │   │       │   ├── Playlist.java
│   │   │       │   └── AppSettings.java
│   │   │       ├── service/
│   │   │       │   ├── MetadataService.java
│   │   │       │   ├── PlaybackService.java
│   │   │       │   ├── PlaylistService.java
│   │   │       │   ├── PersistenceService.java
│   │   │       │   └── EqualizerService.java
│   │   │       └── controller/
│   │   │           ├── MainController.java
│   │   │           └── TrackListCell.java
│   │   └── resources/com/musicplayer/
│   │       ├── fxml/main.fxml
│   │       ├── css/light.css
│   │       ├── css/dark.css
│   │       └── images/
│   │           ├── default_art.png
│   │           └── app_icon.png
│   └── test/
│       └── java/com/musicplayer/service/
│           ├── PlaylistServiceTest.java
│           └── PersistenceServiceTest.java
└── .github/workflows/build.yml
```

---

## ⚙ Configuration

User settings are stored at:

| OS | Path |
|---|---|
| Windows | `C:\Users\<you>\.musicplayer\settings.json` |
| macOS / Linux | `~/.musicplayer/settings.json` |

Delete this file to reset all preferences to defaults.

---

## Known Limitations

- **WMA files** are not decoded reliably on Linux without additional GStreamer plugins.
- **Gapless playback** between tracks is not implemented.
- **Equalizer** requires hardware/driver support — it silently no-ops on some setups.
- **Very large folders** (5,000+ files): metadata loading may take several seconds; the progress bar shows progress while the UI stays responsive.
- **Fat JAR + JavaFX**: On some JDK distributions the fat JAR approach requires `--module-path` flags. Use `mvn javafx:run` as the most reliable option.

---

## 🔧 Troubleshooting

| Symptom | Fix |
|---|---|
| `Graphics Device initialization failed` | Run with `mvn javafx:run` instead of the JAR directly |
| No audio / codec error | On Linux install: `sudo apt install gstreamer1.0-plugins-ugly` |
| `ClassNotFoundException: com.musicplayer.Launcher` | Run `mvn clean package` first to build the JAR |
| Album art not shown | File has no embedded artwork; a placeholder is shown instead |
| `Could not read settings.json` | Delete `~/.musicplayer/settings.json` to reset |
| App freezes during folder scan | This is not a freeze — progress bar animates while scanning off-thread |
| Playlist loads with `[Missing]` tracks | The audio files were moved/deleted; re-add them from their new location |
