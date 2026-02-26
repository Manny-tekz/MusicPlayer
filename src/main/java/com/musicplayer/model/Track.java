package com.musicplayer.model;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.Arrays;
import java.util.Objects;

/**
 * Immutable-ish domain model for a single audio track.
 * <p>
 * Jackson-serialisable: all fields except {@code albumArtData} (binary) are
 * written to JSON. Album art is cached in memory during a session and re-loaded
 * from file tags on the next session start.
 * </p>
 */
public class Track {

    /** Unique identifier (UUID string, assigned at load time). */
    private String id;

    /** Display title extracted from ID3/Vorbis tags, or derived from filename. */
    private String title;

    /** Artist name from tags. */
    private String artist;

    /** Album name from tags. */
    private String album;

    /** Track duration in seconds (0 if unknown). */
    private double durationSeconds;

    /** Absolute file-system path to the audio file. */
    private String filePath;

    /**
     * Raw bytes of the embedded album art image.
     * Not serialised to JSON — too large and can be re-extracted.
     */
    @JsonIgnore
    private byte[] albumArtData;

    /**
     * Playback position in seconds where the user left off.
     * Persisted to JSON so the app can offer "resume" on reload.
     */
    private double resumePositionSeconds;

    // -------------------------------------------------------------------------
    // Constructors
    // -------------------------------------------------------------------------

    /** Required by Jackson for deserialisation. */
    public Track() {
    }

    /**
     * Full constructor.
     *
     * @param id              unique identifier
     * @param title           display title
     * @param artist          artist name
     * @param album           album name
     * @param durationSeconds total duration
     * @param filePath        absolute path to audio file
     * @param albumArtData    embedded artwork bytes (may be {@code null})
     */
    public Track(String id, String title, String artist, String album,
            double durationSeconds, String filePath, byte[] albumArtData) {
        this.id = id;
        this.title = title;
        this.artist = artist;
        this.album = album;
        this.durationSeconds = durationSeconds;
        this.filePath = filePath;
        this.albumArtData = albumArtData;
    }

    // -------------------------------------------------------------------------
    // Getters & Setters
    // -------------------------------------------------------------------------

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getArtist() {
        return artist;
    }

    public void setArtist(String artist) {
        this.artist = artist;
    }

    public String getAlbum() {
        return album;
    }

    public void setAlbum(String album) {
        this.album = album;
    }

    public double getDurationSeconds() {
        return durationSeconds;
    }

    public void setDurationSeconds(double durationSeconds) {
        this.durationSeconds = durationSeconds;
    }

    public String getFilePath() {
        return filePath;
    }

    public void setFilePath(String filePath) {
        this.filePath = filePath;
    }

    public byte[] getAlbumArtData() {
        return albumArtData;
    }

    public void setAlbumArtData(byte[] albumArtData) {
        this.albumArtData = albumArtData;
    }

    public double getResumePositionSeconds() {
        return resumePositionSeconds;
    }

    public void setResumePositionSeconds(double resumePositionSeconds) {
        this.resumePositionSeconds = resumePositionSeconds;
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    /**
     * Returns a human-readable duration string formatted as {@code m:ss}.
     *
     * @return formatted duration, e.g. {@code "3:42"}
     */
    public String getFormattedDuration() {
        if (durationSeconds <= 0)
            return "--:--";
        int total = (int) durationSeconds;
        int min = total / 60;
        int sec = total % 60;
        return String.format("%d:%02d", min, sec);
    }

    /** Returns the display label shown in the playlist row. */
    public String getDisplayLabel() {
        String t = (title != null && !title.isBlank()) ? title : "(Unknown Title)";
        String a = (artist != null && !artist.isBlank()) ? artist : "(Unknown Artist)";
        return t + " — " + a;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o)
            return true;
        if (!(o instanceof Track))
            return false;
        Track track = (Track) o;
        return Objects.equals(id, track.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return "Track{id='" + id + "', title='" + title + "', artist='" + artist
                + "', duration=" + getFormattedDuration() + ", path='" + filePath + "'}";
    }
}
