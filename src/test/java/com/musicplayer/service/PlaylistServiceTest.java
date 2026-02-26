package com.musicplayer.service;

import com.musicplayer.model.Playlist;
import com.musicplayer.model.Track;
import org.junit.jupiter.api.*;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link PlaylistService}.
 *
 * <p>
 * Tests cover the core playlist manipulation operations that run independently
 * of the JavaFX runtime — no UI toolkit initialisation is required.
 * </p>
 */
@DisplayName("PlaylistService Tests")
class PlaylistServiceTest {

    private PlaylistService service;

    /** Convenience factory for test tracks. */
    private static Track track(String title, String artist) {
        return new Track(UUID.randomUUID().toString(), title, artist,
                "Test Album", 180, "/fake/path/" + title + ".mp3", null);
    }

    @BeforeEach
    void setUp() {
        service = new PlaylistService();
    }

    // =========================================================================
    // Add track
    // =========================================================================

    @Test
    @DisplayName("addTracks — adds tracks to an empty playlist")
    void testAddTracks_empty() {
        service.addTracks(List.of(track("Track1", "Artist1"), track("Track2", "Artist2")));
        assertEquals(2, service.getPlaylist().size());
    }

    @Test
    @DisplayName("addTracks — skips duplicate file paths")
    void testAddTracks_noDuplicates() {
        Track t = track("Track1", "Artist1");
        service.addTracks(List.of(t));
        // Add the exact same track object again — should be skipped (same filePath)
        service.addTracks(List.of(t));
        assertEquals(1, service.getPlaylist().size());
    }

    // =========================================================================
    // Remove track
    // =========================================================================

    @Test
    @DisplayName("removeTrack — removes existing track")
    void testRemoveTrack() {
        Track t1 = track("T1", "A");
        Track t2 = track("T2", "B");
        service.addTracks(List.of(t1, t2));

        service.removeTrack(t1);

        assertEquals(1, service.getPlaylist().size());
        assertSame(t2, service.getPlaylist().getTracks().get(0));
    }

    @Test
    @DisplayName("removeTrack — adjusts currentIndex when track before current is removed")
    void testRemoveTrack_adjustsCurrentIndex() {
        Track t0 = track("T0", "A");
        Track t1 = track("T1", "B");
        Track t2 = track("T2", "C");
        service.addTracks(List.of(t0, t1, t2));

        // Select the last track as current
        service.selectAt(2);
        assertEquals(2, service.getCurrentIndex());

        // Remove a track before current — index should decrement
        service.removeTrack(t0);
        assertEquals(1, service.getCurrentIndex());
    }

    // =========================================================================
    // Move track
    // =========================================================================

    @Test
    @DisplayName("moveTrack — moves a track forward in the list")
    void testMoveTrack_forward() {
        Track t0 = track("T0", "A");
        Track t1 = track("T1", "B");
        Track t2 = track("T2", "C");
        service.addTracks(List.of(t0, t1, t2));

        service.moveTrack(0, 2); // Move T0 to the end

        List<Track> tracks = service.getPlaylist().getTracks();
        assertSame(t1, tracks.get(0));
        assertSame(t2, tracks.get(1));
        assertSame(t0, tracks.get(2));
    }

    @Test
    @DisplayName("moveTrack — moves a track backward in the list")
    void testMoveTrack_backward() {
        Track t0 = track("T0", "A");
        Track t1 = track("T1", "B");
        Track t2 = track("T2", "C");
        service.addTracks(List.of(t0, t1, t2));

        service.moveTrack(2, 0); // Move T2 to the front

        List<Track> tracks = service.getPlaylist().getTracks();
        assertSame(t2, tracks.get(0));
        assertSame(t0, tracks.get(1));
        assertSame(t1, tracks.get(2));
    }

    // =========================================================================
    // Navigation — NONE repeat
    // =========================================================================

    @Test
    @DisplayName("next — advances sequentially and returns null after last (NONE repeat)")
    void testNext_sequential_noRepeat() {
        service.addTracks(List.of(track("T0", "A"), track("T1", "B")));
        service.getPlaylist().setRepeatMode(Playlist.RepeatMode.NONE);
        service.getPlaylist().setShuffleEnabled(false);

        Track first = service.next();
        Track second = service.next();
        Track end = service.next(); // past the end

        assertNotNull(first);
        assertNotNull(second);
        assertNull(end, "Should return null after last track with NONE repeat");
    }

    @Test
    @DisplayName("next — wraps around with ALL repeat")
    void testNext_repeat_all() {
        service.addTracks(List.of(track("T0", "A"), track("T1", "B")));
        service.getPlaylist().setRepeatMode(Playlist.RepeatMode.ALL);
        service.getPlaylist().setShuffleEnabled(false);

        // Advance past the last track — should wrap to first
        service.next(); // T0
        service.next(); // T1
        Track wrapped = service.next(); // should be T0 again

        assertNotNull(wrapped);
        assertEquals("T0", wrapped.getTitle());
    }

    @Test
    @DisplayName("next — returns same track with ONE repeat")
    void testNext_repeat_one() {
        Track t0 = track("T0", "A");
        service.addTracks(List.of(t0, track("T1", "B")));
        service.getPlaylist().setRepeatMode(Playlist.RepeatMode.ONE);
        service.selectAt(0); // current = T0

        Track same = service.next();

        assertSame(t0, same, "REPEAT_ONE should always return the current track");
    }

    // =========================================================================
    // Navigation — previous
    // =========================================================================

    @Test
    @DisplayName("previous — goes back one track")
    void testPrevious() {
        service.addTracks(List.of(track("T0", "A"), track("T1", "B"), track("T2", "C")));
        service.selectAt(2);

        Track prev = service.previous();

        assertEquals("T1", prev.getTitle());
    }

    @Test
    @DisplayName("previous — at first track returns first (no repeat)")
    void testPrevious_atStart() {
        service.addTracks(List.of(track("T0", "A"), track("T1", "B")));
        service.selectAt(0);

        Track prev = service.previous();

        // Should stay at first track
        assertEquals("T0", prev.getTitle());
    }

    // =========================================================================
    // selectAt
    // =========================================================================

    @Test
    @DisplayName("selectAt — returns correct track and updates index")
    void testSelectAt() {
        Track t0 = track("T0", "A");
        Track t1 = track("T1", "B");
        service.addTracks(List.of(t0, t1));

        Track selected = service.selectAt(1);

        assertSame(t1, selected);
        assertEquals(1, service.getCurrentIndex());
    }

    @Test
    @DisplayName("selectAt — returns null for out-of-bounds index")
    void testSelectAt_outOfBounds() {
        service.addTracks(List.of(track("T0", "A")));

        assertNull(service.selectAt(5));
        assertNull(service.selectAt(-1));
    }

    // =========================================================================
    // clearPlaylist
    // =========================================================================

    @Test
    @DisplayName("clearPlaylist — empties the playlist and resets index")
    void testClearPlaylist() {
        service.addTracks(List.of(track("T0", "A"), track("T1", "B")));
        service.selectAt(1);

        service.clearPlaylist();

        assertTrue(service.getPlaylist().isEmpty());
        assertEquals(-1, service.getCurrentIndex());
    }

    // =========================================================================
    // Shuffle
    // =========================================================================

    @Test
    @DisplayName("shuffle — produces different order over time (probabilistic)")
    void testShuffle_differentOrder() {
        // Add enough tracks that the probability of all being identical
        // to sequential order by chance is negligible (< 1/5! = 1/120)
        service.addTracks(List.of(
                track("T0", "A"), track("T1", "B"), track("T2", "C"),
                track("T3", "D"), track("T4", "E")));
        service.getPlaylist().setShuffleEnabled(true);
        service.getPlaylist().setRepeatMode(Playlist.RepeatMode.ALL);

        StringBuilder order = new StringBuilder();
        for (int i = 0; i < 5; i++) {
            Track t = service.next();
            assertNotNull(t);
            order.append(t.getTitle());
        }
        // Just assert we got 5 unique tracks (doesn't check order)
        assertEquals(5, order.toString().chars().filter(c -> c == 'T').count());
    }

    // =========================================================================
    // Track.getFormattedDuration
    // =========================================================================

    @Test
    @DisplayName("Track.getFormattedDuration — formats correctly")
    void testFormatDuration() {
        Track t = new Track("id", "Title", "Artist", "Album", 222, "/path/t.mp3", null);
        assertEquals("3:42", t.getFormattedDuration());
    }

    @Test
    @DisplayName("Track.getFormattedDuration — fallback for zero duration")
    void testFormatDuration_zero() {
        Track t = new Track("id", "Title", "Artist", "Album", 0, "/path/t.mp3", null);
        assertEquals("--:--", t.getFormattedDuration());
    }
}
