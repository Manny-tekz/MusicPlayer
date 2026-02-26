package com.musicplayer.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.util.ArrayList;
import java.util.List;

/**
 * Represents a named, ordered collection of {@link Track}s together with
 * playback state (shuffle, repeat mode).
 * <p>
 * The internal {@link ObservableList} is used by JavaFX {@code ListView} for
 * automatic UI updates whenever tracks are added, removed, or reordered.
 * Only the raw {@code List<Track>} is serialised to JSON; the observable
 * wrapper is reconstituted on load.
 * </p>
 */
public class Playlist {

    /** How the player should behave after the last track finishes. */
    public enum RepeatMode {
        /** Stop after the last track. */
        NONE,
        /** Repeat only the current track indefinitely. */
        ONE,
        /** Loop the whole playlist indefinitely. */
        ALL
    }

    /** Human-readable playlist name. */
    private String name;

    /**
     * Backing list of tracks. Wrapped in an {@link ObservableList} at runtime
     * so that the UI {@code ListView} reacts to changes without polling.
     */
    private transient ObservableList<Track> tracks = FXCollections.observableArrayList();

    /** Ordered track list stored to and loaded from JSON. */
    private List<Track> trackList = new ArrayList<>();

    private boolean shuffleEnabled = false;
    private RepeatMode repeatMode = RepeatMode.NONE;

    // -------------------------------------------------------------------------
    // Constructors
    // -------------------------------------------------------------------------

    /** Default constructor — creates an unnamed empty playlist. */
    public Playlist() {
        this.name = "New Playlist";
    }

    /**
     * Named playlist constructor.
     *
     * @param name the playlist display name
     */
    public Playlist(String name) {
        this.name = name;
    }

    // -------------------------------------------------------------------------
    // Lifecycle helpers (called by PersistenceService after deserialisation)
    // -------------------------------------------------------------------------

    /**
     * Synchronises the raw {@code trackList} into the observable list.
     * Must be called once after Jackson deserialisation before the playlist
     * is used by the UI.
     */
    public void initObservableList() {
        tracks = FXCollections.observableArrayList(trackList);
    }

    /**
     * Copies the current state of the observable list back into
     * {@code trackList} so Jackson can serialise a consistent snapshot.
     */
    public void syncTrackList() {
        trackList = new ArrayList<>(tracks);
    }

    // -------------------------------------------------------------------------
    // Playlist mutations
    // -------------------------------------------------------------------------

    /**
     * Appends a track to the end of the playlist.
     *
     * @param track the track to add
     */
    public void addTrack(Track track) {
        tracks.add(track);
    }

    /**
     * Removes a track by reference.
     *
     * @param track the track to remove
     * @return {@code true} if found and removed
     */
    public boolean removeTrack(Track track) {
        return tracks.remove(track);
    }

    /**
     * Moves the track at {@code fromIndex} to {@code toIndex} (drag-to-reorder).
     * No-op if either index is out of range.
     *
     * @param fromIndex source position
     * @param toIndex   destination position
     */
    public void moveTrack(int fromIndex, int toIndex) {
        if (fromIndex < 0 || toIndex < 0
                || fromIndex >= tracks.size() || toIndex >= tracks.size()
                || fromIndex == toIndex) {
            return;
        }
        Track t = tracks.remove(fromIndex);
        tracks.add(toIndex, t);
    }

    /**
     * Clears all tracks from the playlist.
     */
    public void clear() {
        tracks.clear();
    }

    // -------------------------------------------------------------------------
    // Getters & Setters
    // -------------------------------------------------------------------------

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    /**
     * Returns the observable list (used by the JavaFX ListView). Jackson must not
     * touch this.
     */
    @JsonIgnore
    public ObservableList<Track> getTracks() {
        return tracks;
    }

    /** Returns the plain list (used by Jackson for serialisation). */
    public List<Track> getTrackList() {
        return trackList;
    }

    public void setTrackList(List<Track> trackList) {
        this.trackList = trackList != null ? trackList : new ArrayList<>();
    }

    public boolean isShuffleEnabled() {
        return shuffleEnabled;
    }

    public void setShuffleEnabled(boolean shuffleEnabled) {
        this.shuffleEnabled = shuffleEnabled;
    }

    public RepeatMode getRepeatMode() {
        return repeatMode;
    }

    public void setRepeatMode(RepeatMode repeatMode) {
        this.repeatMode = repeatMode;
    }

    /** Convenience: total number of tracks. */
    public int size() {
        return tracks.size();
    }

    /** Convenience: check if playlist is empty. */
    public boolean isEmpty() {
        return tracks.isEmpty();
    }

    @Override
    public String toString() {
        return "Playlist{name='" + name + "', tracks=" + tracks.size()
                + ", shuffle=" + shuffleEnabled + ", repeat=" + repeatMode + "}";
    }
}
