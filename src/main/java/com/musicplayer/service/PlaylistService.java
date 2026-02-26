package com.musicplayer.service;

import com.musicplayer.model.Playlist;
import com.musicplayer.model.Track;
import javafx.collections.transformation.FilteredList;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;
import java.util.logging.Logger;

/**
 * Manages all in-memory playlist operations: adding/removing tracks,
 * advancing playback (next/previous with shuffle and repeat logic),
 * and filtering tracks for the search feature.
 *
 * <p>
 * The service holds a reference to the single active {@link Playlist}.
 * UI components (ListView) bind directly to {@code playlist.getTracks()}
 * so changes are reflected automatically.
 * </p>
 */
public class PlaylistService {

    private static final Logger LOG = Logger.getLogger(PlaylistService.class.getName());

    private Playlist playlist;

    /**
     * Index into the playlist of the currently selected/playing track.
     * {@code -1} means nothing is selected.
     */
    private int currentIndex = -1;

    /**
     * Shuffled play-order indices — built lazily whenever shuffle is enabled or
     * the playlist changes. Allows "shuffle without repeat" by tracking which
     * indices have already been played.
     */
    private List<Integer> shuffleOrder = new ArrayList<>();
    private int shufflePos = -1;

    // -------------------------------------------------------------------------
    // Construction / initialisation
    // -------------------------------------------------------------------------

    public PlaylistService() {
        this.playlist = new Playlist("Default Playlist");
    }

    /**
     * Replaces the active playlist (e.g., after loading from disk).
     *
     * @param playlist the new playlist; must not be {@code null}
     */
    public void setPlaylist(Playlist playlist) {
        this.playlist = playlist;
        currentIndex = -1;
        rebuildShuffleOrder();
    }

    // -------------------------------------------------------------------------
    // Track management
    // -------------------------------------------------------------------------

    /**
     * Adds a list of tracks to the current playlist.
     * Duplicate paths are silently ignored.
     *
     * @param tracks tracks to add
     */
    public void addTracks(List<Track> tracks) {
        for (Track t : tracks) {
            boolean duplicate = playlist.getTracks().stream()
                    .anyMatch(existing -> existing.getFilePath().equals(t.getFilePath()));
            if (!duplicate) {
                playlist.addTrack(t);
            }
        }
        rebuildShuffleOrder();
    }

    /**
     * Removes a track from the playlist. Adjusts {@code currentIndex} accordingly.
     *
     * @param track the track to remove
     */
    public void removeTrack(Track track) {
        int removedIdx = playlist.getTracks().indexOf(track);
        playlist.removeTrack(track);
        if (removedIdx >= 0 && removedIdx < currentIndex) {
            currentIndex--;
        } else if (removedIdx == currentIndex) {
            currentIndex = -1;
        }
        rebuildShuffleOrder();
    }

    /**
     * Moves a track from one position to another (drag-to-reorder).
     *
     * @param fromIndex source index
     * @param toIndex   destination index
     */
    public void moveTrack(int fromIndex, int toIndex) {
        // Adjust currentIndex to follow the moved track
        if (currentIndex == fromIndex) {
            currentIndex = toIndex;
        } else if (fromIndex < currentIndex && toIndex >= currentIndex) {
            currentIndex--;
        } else if (fromIndex > currentIndex && toIndex <= currentIndex) {
            currentIndex++;
        }
        playlist.moveTrack(fromIndex, toIndex);
        rebuildShuffleOrder();
    }

    /**
     * Clears all tracks and resets playback index.
     */
    public void clearPlaylist() {
        playlist.clear();
        currentIndex = -1;
        shuffleOrder.clear();
        shufflePos = -1;
    }

    // -------------------------------------------------------------------------
    // Navigation
    // -------------------------------------------------------------------------

    /**
     * Selects and returns the next track to play, respecting shuffle and repeat.
     *
     * @return the next track, or {@code null} if there is none
     */
    public Track next() {
        if (playlist.isEmpty())
            return null;

        if (playlist.getRepeatMode() == Playlist.RepeatMode.ONE && currentIndex >= 0) {
            return playlist.getTracks().get(currentIndex);
        }

        if (playlist.isShuffleEnabled()) {
            return nextShuffle();
        }

        int next = currentIndex + 1;
        if (next >= playlist.size()) {
            if (playlist.getRepeatMode() == Playlist.RepeatMode.ALL) {
                next = 0;
            } else {
                return null; // end of playlist, no repeat
            }
        }
        currentIndex = next;
        return playlist.getTracks().get(currentIndex);
    }

    /**
     * Selects and returns the previous track.
     *
     * @return the previous track, or the first track if already at the beginning
     */
    public Track previous() {
        if (playlist.isEmpty())
            return null;

        if (playlist.isShuffleEnabled()) {
            return prevShuffle();
        }

        int prev = currentIndex - 1;
        if (prev < 0) {
            prev = playlist.getRepeatMode() == Playlist.RepeatMode.ALL
                    ? playlist.size() - 1
                    : 0;
        }
        currentIndex = prev;
        return playlist.getTracks().get(currentIndex);
    }

    /**
     * Selects a track by index (e.g., double-click in the list).
     *
     * @param index the absolute playlist index
     * @return the selected track
     */
    public Track selectAt(int index) {
        if (index < 0 || index >= playlist.size())
            return null;
        currentIndex = index;
        // Update shuffle pointer so next() continues logically from here
        updateShufflePosForIndex(index);
        return playlist.getTracks().get(index);
    }

    // -------------------------------------------------------------------------
    // Search / filter
    // -------------------------------------------------------------------------

    /**
     * Returns a {@link FilteredList} view of the playlist that shows only tracks
     * matching the given query (case-insensitive substring search on title, artist,
     * album). Bind the returned list to the ListView for real-time filtering.
     *
     * @param query the search string; empty or null shows all tracks
     * @return filtered observable list
     */
    public FilteredList<Track> getFilteredTracks(String query) {
        FilteredList<Track> filtered = new FilteredList<>(playlist.getTracks());
        setFilter(filtered, query);
        return filtered;
    }

    /**
     * Updates an existing {@link FilteredList}'s predicate.
     *
     * @param filtered the list to update
     * @param query    new query
     */
    public void setFilter(FilteredList<Track> filtered, String query) {
        if (query == null || query.isBlank()) {
            filtered.setPredicate(null); // show all
        } else {
            String q = query.toLowerCase();
            Predicate<Track> pred = t -> (t.getTitle() != null && t.getTitle().toLowerCase().contains(q))
                    || (t.getArtist() != null && t.getArtist().toLowerCase().contains(q))
                    || (t.getAlbum() != null && t.getAlbum().toLowerCase().contains(q));
            filtered.setPredicate(pred);
        }
    }

    // -------------------------------------------------------------------------
    // Shuffle helpers
    // -------------------------------------------------------------------------

    private void rebuildShuffleOrder() {
        shuffleOrder.clear();
        for (int i = 0; i < playlist.size(); i++)
            shuffleOrder.add(i);
        Collections.shuffle(shuffleOrder);
        shufflePos = -1;
    }

    private Track nextShuffle() {
        if (shuffleOrder.isEmpty())
            return null;
        shufflePos++;
        if (shufflePos >= shuffleOrder.size()) {
            // Re-shuffle for a new round (all tracks played)
            if (playlist.getRepeatMode() == Playlist.RepeatMode.ALL) {
                rebuildShuffleOrder();
                shufflePos = 0;
            } else {
                shufflePos = shuffleOrder.size() - 1;
                return null;
            }
        }
        currentIndex = shuffleOrder.get(shufflePos);
        return playlist.getTracks().get(currentIndex);
    }

    private Track prevShuffle() {
        if (shuffleOrder.isEmpty())
            return null;
        shufflePos = Math.max(0, shufflePos - 1);
        currentIndex = shuffleOrder.get(shufflePos);
        return playlist.getTracks().get(currentIndex);
    }

    private void updateShufflePosForIndex(int index) {
        int pos = shuffleOrder.indexOf(index);
        if (pos >= 0)
            shufflePos = pos;
    }

    // -------------------------------------------------------------------------
    // Getters / state
    // -------------------------------------------------------------------------

    public Playlist getPlaylist() {
        return playlist;
    }

    public int getCurrentIndex() {
        return currentIndex;
    }

    public void setCurrentIndex(int idx) {
        this.currentIndex = idx;
    }

    /** Returns the currently selected track, or {@code null} if none. */
    public Track getCurrentTrack() {
        if (currentIndex < 0 || currentIndex >= playlist.size())
            return null;
        return playlist.getTracks().get(currentIndex);
    }
}
