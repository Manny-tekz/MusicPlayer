package com.musicplayer.model;

/**
 * Persistent user preferences loaded from / saved to
 * {@code ~/.musicplayer/settings.json}.
 *
 * <p>
 * Jackson deserialises this class directly, so all fields need a
 * no-arg constructor plus getters/setters.
 * </p>
 */
public class AppSettings {

    /** Active visual theme. */
    public enum Theme {
        LIGHT, DARK
    }

    // -------------------------------------------------------------------------
    // Fields
    // -------------------------------------------------------------------------

    /** Master volume in the range [0.0, 1.0]. Default 0.7. */
    private double volume = 0.7;

    /** Active UI theme. Default LIGHT. */
    private Theme theme = Theme.LIGHT;

    /**
     * Absolute path of the last playlist JSON file the user saved or loaded.
     * {@code null} means no playlist was active.
     */
    private String lastPlaylistPath;

    // Window geometry — restored on next launch
    private double windowWidth = 960;
    private double windowHeight = 620;
    private double windowX = -1; // -1 = let the OS centre it
    private double windowY = -1;

    /**
     * Three equalizer band gains (bass, mid, treble) in dB, range [-24, 24].
     * Stored as an array so additional bands can be added without a schema change.
     */
    private double[] equalizerBands = { 0.0, 0.0, 0.0 };

    // -------------------------------------------------------------------------
    // Getters & Setters
    // -------------------------------------------------------------------------

    public double getVolume() {
        return volume;
    }

    public void setVolume(double volume) {
        this.volume = Math.max(0.0, Math.min(1.0, volume));
    }

    public Theme getTheme() {
        return theme;
    }

    public void setTheme(Theme theme) {
        this.theme = theme;
    }

    public String getLastPlaylistPath() {
        return lastPlaylistPath;
    }

    public void setLastPlaylistPath(String lastPlaylistPath) {
        this.lastPlaylistPath = lastPlaylistPath;
    }

    public double getWindowWidth() {
        return windowWidth;
    }

    public void setWindowWidth(double windowWidth) {
        this.windowWidth = windowWidth;
    }

    public double getWindowHeight() {
        return windowHeight;
    }

    public void setWindowHeight(double windowHeight) {
        this.windowHeight = windowHeight;
    }

    public double getWindowX() {
        return windowX;
    }

    public void setWindowX(double windowX) {
        this.windowX = windowX;
    }

    public double getWindowY() {
        return windowY;
    }

    public void setWindowY(double windowY) {
        this.windowY = windowY;
    }

    public double[] getEqualizerBands() {
        return equalizerBands;
    }

    public void setEqualizerBands(double[] equalizerBands) {
        this.equalizerBands = equalizerBands != null ? equalizerBands : new double[] { 0, 0, 0 };
    }

    @Override
    public String toString() {
        return "AppSettings{volume=" + volume + ", theme=" + theme
                + ", lastPlaylist='" + lastPlaylistPath + "'}";
    }
}
