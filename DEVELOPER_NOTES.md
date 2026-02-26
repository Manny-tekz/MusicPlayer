# Developer Notes — Music Player V2

Quick reference for extending or modifying the application.

---

## Where to Change Major Behaviors

### Supported File Types
**File**: `src/main/java/com/musicplayer/service/MetadataService.java`  
**Location**: Static field near the top of the class.

```java
private static final List<String> SUPPORTED_EXTENSIONS =
    List.of("mp3", "flac", "ogg", "aac", "wav", "m4a", "wma", "aiff");
```

Add or remove extensions here. jaudiotagger handles most formats automatically;
also update the FXML `FileChooser` filter in `MainController.onOpenFiles()`.

---

### Metadata Fields Extracted
**File**: `MetadataService.java` → inner class `call()` → `extractMetadata(File)`

```java
String title  = safeTagValue(tag, FieldKey.TITLE, ...);
String artist = safeTagValue(tag, FieldKey.ARTIST, ...);
String album  = safeTagValue(tag, FieldKey.ALBUM, ...);
```

To add track number, year, genre, etc., add calls to `safeTagValue(tag, FieldKey.TRACK, ...)` and add the corresponding field to `Track.java`.

---

### Config / Data Directory
**File**: `src/main/java/com/musicplayer/service/PersistenceService.java`

```java
private static final Path APP_DATA_DIR =
    Paths.get(System.getProperty("user.home"), ".musicplayer");
```

Change `.musicplayer` to any folder name you prefer. Settings and (optionally) the last playlist are stored here.

---

### Themes / CSS
**Files**:  
- `src/main/resources/com/musicplayer/css/light.css`  
- `src/main/resources/com/musicplayer/css/dark.css`

Every style class mirrors a JavaFX CSS property. The CSS variable `--accent` is not available in JavaFX CSS; instead, the purple accent `#6C63FF` (light) / `#7C73FF` (dark) is duplicated — a find-and-replace is the fastest way to re-theme the app.

To add a third theme, add an entry to `AppSettings.Theme`, add a new CSS file to the resources folder, and update the `applyTheme()` method in `MainController`.

---

### Equalizer Band Mapping
**File**: `src/main/java/com/musicplayer/service/EqualizerService.java`

```java
private static final int[] BASS_BANDS   = {0, 1, 2};
private static final int[] MID_BANDS    = {3, 4, 5, 6};
private static final int[] TREBLE_BANDS = {7, 8, 9};
```

JavaFX's `AudioEqualizer` has 10 bands (index 0–9). Reassign bands to change the frequency split. The gain range is `[-24, +24]` dB.

---

### Keyboard Shortcuts
**File**: `src/main/java/com/musicplayer/controller/MainController.java`  
**Method**: `setupKeyboardShortcuts(Scene)`

```java
case SPACE  -> { onPlayPause(); ... }
case LEFT   -> { playbackService.seekRelative(-10); ... }
```

Add `case <KeyCode>` entries here. Use `e.isControlDown()` / `e.isShiftDown()` for modifiers.

---

### Seek Step Size
**File**: `MainController.setupKeyboardShortcuts(Scene)`

```java
case LEFT   -> { playbackService.seekRelative(-10); ... }
case RIGHT  -> { playbackService.seekRelative(+10); ... }
```

Change `10` to any value (seconds).

---

### Playlist JSON Schema
The JSON format is produced by Jackson from `Playlist.java` and `Track.java`. The current schema:

```json
{
  "name": "My Playlist",
  "shuffleEnabled": false,
  "repeatMode": "NONE",
  "trackList": [
    {
      "id": "<UUID>",
      "title": "Song Title",
      "artist": "Artist Name",
      "album": "Album Name",
      "durationSeconds": 210.0,
      "filePath": "/absolute/path/to/file.mp3",
      "resumePositionSeconds": 0.0
    }
  ]
}
```

Adding a new field to `Track.java` with a getter/setter will automatically be included in future saves. Old playlists without the field will use the field's default value (Jackson ignores unknown properties by default).

---

### Adding a New Service
1. Create `src/main/java/com/musicplayer/service/MyNewService.java`
2. Instantiate it in `MainController` (as a `private final` field)
3. Wire it in `initialize()` or `postSceneInit()`
4. If it needs to be injected into the FXML controller, pass it via a setter after FXML load in `MusicPlayerApp.start()`

---

### Logging
The app uses `java.util.logging` throughout. Log levels:
- `FINE` — per-track metadata skips
- `INFO` — playlist load/save, track count
- `WARNING` — missing files, failed settings save

To redirect logs to a file or change the logging level, add a `logging.properties` to the resources and point to it with `-Djava.util.logging.config.file=...`.
