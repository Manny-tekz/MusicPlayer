package com.musicplayer.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.musicplayer.model.AppSettings;
import com.musicplayer.model.Playlist;
import com.musicplayer.model.Track;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Handles all JSON persistence for the music player:
 * <ul>
 * <li>User settings — saved to {@code ~/.musicplayer/settings.json}</li>
 * <li>Named playlists — saved to any user-chosen path</li>
 * </ul>
 *
 * <p>
 * Jackson's {@link ObjectMapper} is used with pretty-printing so that
 * the saved JSON files are human-readable. All IO errors are logged and
 * surfaced as {@link IOException} so callers can show appropriate UI messages.
 * </p>
 */
public class PersistenceService {

    private static final Logger LOG = Logger.getLogger(PersistenceService.class.getName());

    /** Directory where application data (settings, default playlist) is stored. */
    private static final Path APP_DATA_DIR = Paths.get(System.getProperty("user.home"), ".musicplayer");

    private static final Path SETTINGS_FILE = APP_DATA_DIR.resolve("settings.json");

    private final ObjectMapper mapper;

    public PersistenceService() {
        mapper = new ObjectMapper();
        mapper.enable(SerializationFeature.INDENT_OUTPUT);
        // Don't fail on unknown properties — forward-compatible with future settings
        mapper.configure(
                com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,
                false);
    }

    // -------------------------------------------------------------------------
    // Settings
    // -------------------------------------------------------------------------

    /**
     * Loads user settings from {@code ~/.musicplayer/settings.json}.
     * Returns a default {@link AppSettings} if the file doesn't exist or is
     * corrupt — the app should still start gracefully even on first run.
     *
     * @return the loaded (or default) settings object
     */
    public AppSettings loadSettings() {
        if (!Files.exists(SETTINGS_FILE)) {
            return new AppSettings(); // first run
        }
        try {
            return mapper.readValue(SETTINGS_FILE.toFile(), AppSettings.class);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Could not read settings.json — using defaults", e);
            return new AppSettings();
        }
    }

    /**
     * Saves the current {@link AppSettings} to
     * {@code ~/.musicplayer/settings.json}.
     *
     * @param settings the settings to persist
     * @throws IOException if writing fails
     */
    public void saveSettings(AppSettings settings) throws IOException {
        ensureAppDataDir();
        mapper.writeValue(SETTINGS_FILE.toFile(), settings);
        LOG.fine("Settings saved to " + SETTINGS_FILE);
    }

    // -------------------------------------------------------------------------
    // Playlist persistence
    // -------------------------------------------------------------------------

    /**
     * Saves the given playlist as a JSON file at the specified path.
     * The playlist tracks are synchronised from the observable list before
     * serialisation so Jackson sees the current in-memory state.
     *
     * @param playlist   the playlist to save
     * @param targetPath the destination file (created if it doesn't exist)
     * @throws IOException if the write fails
     */
    public void savePlaylist(Playlist playlist, Path targetPath) throws IOException {
        playlist.syncTrackList(); // copy ObservableList → plain List for Jackson
        File f = targetPath.toFile();
        mapper.writeValue(f, playlist);
        LOG.info("Playlist saved to " + targetPath);
    }

    /**
     * Loads a playlist from a JSON file.
     * After deserialisation the observable list is initialised and track file
     * paths are validated; tracks referencing missing files are marked with a
     * warning title rather than removed, so the user can see which files are gone.
     *
     * @param sourcePath path to a JSON playlist file
     * @return the loaded playlist
     * @throws IOException if the file cannot be read or parsed
     */
    public Playlist loadPlaylist(Path sourcePath) throws IOException {
        if (!Files.exists(sourcePath)) {
            throw new IOException("Playlist file not found: " + sourcePath);
        }
        Playlist playlist;
        try {
            playlist = mapper.readValue(sourcePath.toFile(), Playlist.class);
        } catch (IOException e) {
            throw new IOException("Could not parse playlist file: " + e.getMessage(), e);
        }

        // Reconstitute ObservableList from the plain list Jackson filled in
        playlist.initObservableList();

        // Validate each file path
        playlist.getTracks().forEach(track -> {
            if (track.getFilePath() != null) {
                File f = new File(track.getFilePath());
                if (!f.exists()) {
                    LOG.warning("Track file missing: " + track.getFilePath());
                    track.setTitle("[Missing] " + track.getTitle());
                }
            }
        });

        LOG.info("Playlist loaded from " + sourcePath + " (" + playlist.size() + " tracks)");
        return playlist;
    }

    /**
     * Exports the playlist in M3U format (simple #EXTM3U text file).
     *
     * @param playlist   the playlist to export
     * @param targetPath destination .m3u file
     * @throws IOException if write fails
     */
    public void exportM3U(Playlist playlist, Path targetPath) throws IOException {
        StringBuilder sb = new StringBuilder("#EXTM3U\n");
        for (Track t : playlist.getTracks()) {
            sb.append("#EXTINF:")
                    .append((int) t.getDurationSeconds())
                    .append(",")
                    .append(t.getArtist())
                    .append(" - ")
                    .append(t.getTitle())
                    .append("\n")
                    .append(t.getFilePath())
                    .append("\n");
        }
        Files.writeString(targetPath, sb.toString());
        LOG.info("M3U exported to " + targetPath);
    }

    // -------------------------------------------------------------------------
    // Internal
    // -------------------------------------------------------------------------

    private void ensureAppDataDir() throws IOException {
        if (!Files.exists(APP_DATA_DIR)) {
            Files.createDirectories(APP_DATA_DIR);
        }
    }

    /** Returns the path to the default settings file (used by tests). */
    public static Path getSettingsFilePath() {
        return SETTINGS_FILE;
    }

    /** Returns the app data directory path (used by tests). */
    public static Path getAppDataDir() {
        return APP_DATA_DIR;
    }
}
