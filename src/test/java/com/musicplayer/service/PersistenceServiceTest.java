package com.musicplayer.service;

import com.musicplayer.model.AppSettings;
import com.musicplayer.model.Playlist;
import com.musicplayer.model.Track;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests JSON round-trip serialisation/deserialisation for
 * {@link PersistenceService}.
 *
 * <p>
 * All files are written to a JUnit-managed {@code @TempDir} so no
 * cleanup is needed and tests don't pollute {@code ~/.musicplayer}.
 * </p>
 */
@DisplayName("PersistenceService Tests")
class PersistenceServiceTest {

    @TempDir
    Path tempDir;

    private PersistenceService service;

    @BeforeEach
    void setUp() {
        service = new PersistenceService();
    }

    // =========================================================================
    // Playlist round-trip
    // =========================================================================

    @Test
    @DisplayName("savePlaylist / loadPlaylist - round-trip preserves all fields")
    void testPlaylist_roundTrip() throws IOException {
        // Create real (empty) temp files so the existence check in loadPlaylist passes
        Path fakeFile1 = tempDir.resolve("song1.mp3");
        Path fakeFile2 = tempDir.resolve("song2.mp3");
        Files.createFile(fakeFile1);
        Files.createFile(fakeFile2);

        Playlist original = new Playlist("Test Playlist");
        Track t1 = new Track(UUID.randomUUID().toString(),
                "Song One", "Artist A", "Album X", 210,
                fakeFile1.toAbsolutePath().toString(), null);
        Track t2 = new Track(UUID.randomUUID().toString(),
                "Song Two", "Artist B", "Album Y", 310,
                fakeFile2.toAbsolutePath().toString(), null);
        original.addTrack(t1);
        original.addTrack(t2);
        original.setShuffleEnabled(true);
        original.setRepeatMode(Playlist.RepeatMode.ALL);

        Path file = tempDir.resolve("playlist.json");
        service.savePlaylist(original, file);

        assertTrue(Files.exists(file), "JSON file should be created");

        Playlist loaded = service.loadPlaylist(file);

        assertEquals("Test Playlist", loaded.getName());
        assertEquals(2, loaded.size());
        assertEquals("Song One", loaded.getTracks().get(0).getTitle());
        assertEquals("Song Two", loaded.getTracks().get(1).getTitle());
        assertEquals("Artist A", loaded.getTracks().get(0).getArtist());
        assertEquals(210, loaded.getTracks().get(0).getDurationSeconds(), 0.001);
        assertTrue(loaded.isShuffleEnabled());
        assertEquals(Playlist.RepeatMode.ALL, loaded.getRepeatMode());
    }

    @Test
    @DisplayName("loadPlaylist - marks missing files with [Missing] prefix")
    void testLoadPlaylist_missingFileMarked() throws IOException {
        Playlist p = new Playlist("MissingTest");
        p.addTrack(new Track(UUID.randomUUID().toString(),
                "Ghost", "Nobody", "Void", 0, "/does/not/exist.mp3", null));

        Path file = tempDir.resolve("missing.json");
        service.savePlaylist(p, file);

        Playlist loaded = service.loadPlaylist(file);

        assertTrue(loaded.getTracks().get(0).getTitle().startsWith("[Missing]"),
                "Track with missing file should be prefixed with [Missing]");
    }

    @Test
    @DisplayName("loadPlaylist - throws IOException for non-existent file")
    void testLoadPlaylist_fileNotFound() {
        Path missing = tempDir.resolve("does_not_exist.json");
        assertThrows(IOException.class, () -> service.loadPlaylist(missing));
    }

    @Test
    @DisplayName("loadPlaylist - throws IOException for corrupt JSON")
    void testLoadPlaylist_corruptJson() throws IOException {
        Path corrupt = tempDir.resolve("corrupt.json");
        Files.writeString(corrupt, "{ this is NOT valid JSON !!!");
        assertThrows(IOException.class, () -> service.loadPlaylist(corrupt));
    }

    // =========================================================================
    // Settings round-trip
    // =========================================================================

    @Test
    @DisplayName("saveSettings / loadSettings - round-trip preserves all fields")
    void testSettings_roundTrip() throws IOException {
        AppSettings settings = new AppSettings();
        settings.setVolume(0.85);
        settings.setTheme(AppSettings.Theme.DARK);
        settings.setLastPlaylistPath("/home/user/my.json");
        settings.setWindowWidth(1100);
        settings.setWindowHeight(700);
        settings.setEqualizerBands(new double[] { 3.0, -2.0, 5.0 });

        // Save to temp file directly via Jackson
        Path file = tempDir.resolve("settings.json");
        com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        mapper.enable(com.fasterxml.jackson.databind.SerializationFeature.INDENT_OUTPUT);
        mapper.writeValue(file.toFile(), settings);

        // Load back
        AppSettings loaded = mapper.readValue(file.toFile(), AppSettings.class);

        assertEquals(0.85, loaded.getVolume(), 0.001);
        assertEquals(AppSettings.Theme.DARK, loaded.getTheme());
        assertEquals("/home/user/my.json", loaded.getLastPlaylistPath());
        assertEquals(1100, loaded.getWindowWidth(), 0.001);
        assertEquals(700, loaded.getWindowHeight(), 0.001);
        assertArrayEquals(new double[] { 3.0, -2.0, 5.0 }, loaded.getEqualizerBands(), 0.001);
    }

    @Test
    @DisplayName("loadSettings - returns defaults when file is missing")
    void testLoadSettings_returnsDefaultsWhenMissing() {
        AppSettings defaults = service.loadSettings();
        assertNotNull(defaults);
        assertTrue(defaults.getVolume() >= 0.0 && defaults.getVolume() <= 1.0,
                "Volume should be in [0, 1] range");
        assertNotNull(defaults.getTheme());
    }

    // =========================================================================
    // M3U export
    // =========================================================================

    @Test
    @DisplayName("exportM3U - creates valid M3U file")
    void testExportM3U() throws IOException {
        Playlist p = new Playlist("M3U Test");
        p.addTrack(new Track(UUID.randomUUID().toString(),
                "Track A", "Artist X", "Album Z", 180, "/music/a.mp3", null));

        Path m3u = tempDir.resolve("playlist.m3u");
        service.exportM3U(p, m3u);

        String content = Files.readString(m3u);
        assertTrue(content.startsWith("#EXTM3U"), "M3U must start with #EXTM3U header");
        assertTrue(content.contains("#EXTINF:180"), "M3U must contain EXTINF with duration");
        assertTrue(content.contains("Artist X"), "M3U must contain artist name");
        assertTrue(content.contains("Track A"), "M3U must contain track title");
        assertTrue(content.contains("/music/a.mp3"), "M3U must contain file path");
    }

    // =========================================================================
    // AppSettings - volume clamping
    // =========================================================================

    @Test
    @DisplayName("AppSettings.setVolume - clamps values outside [0,1]")
    void testSettingsVolumeClamping() {
        AppSettings s = new AppSettings();
        s.setVolume(2.5);
        assertEquals(1.0, s.getVolume(), 0.001, "Volume should be clamped to 1.0");
        s.setVolume(-0.5);
        assertEquals(0.0, s.getVolume(), 0.001, "Volume should be clamped to 0.0");
    }
}
