package com.musicplayer.service;

import javafx.scene.media.AudioEqualizer;
import javafx.scene.media.EqualizerBand;
import javafx.scene.media.MediaPlayer;

import java.util.logging.Logger;

/**
 * Provides a simple 3-band equalizer (bass, mid, treble) facade over
 * the JavaFX {@link AudioEqualizer}.
 *
 * <p>
 * JavaFX ships with a 10-band equalizer; this service maps the three
 * logical bands to approximate frequency ranges:
 * </p>
 * <ul>
 * <li><b>Bass</b> — 60 Hz (bands 0–2)</li>
 * <li><b>Mid</b> — 1 kHz (bands 3–6)</li>
 * <li><b>Treble</b>— 10 kHz (bands 7–9)</li>
 * </ul>
 *
 * <p>
 * If the underlying player or platform doesn't support the equalizer,
 * all operations are silently ignored so the rest of the app continues
 * to function.
 * </p>
 *
 * <p>
 * Band gain range: [-24 dB, +24 dB] as per JavaFX spec.
 * </p>
 */
public class EqualizerService {

    private static final Logger LOG = Logger.getLogger(EqualizerService.class.getName());

    /** JavaFX EQ has 10 bands. We map 3 logical bands to groups of actual bands. */
    private static final int TOTAL_BANDS = 10;

    // Band index ranges for each logical channel
    private static final int[] BASS_BANDS = { 0, 1, 2 }; // ~32–250 Hz
    private static final int[] MID_BANDS = { 3, 4, 5, 6 }; // ~500 Hz–4 kHz
    private static final int[] TREBLE_BANDS = { 7, 8, 9 }; // ~8–16 kHz

    private MediaPlayer mediaPlayer;

    // Stored gains so they can be reapplied when a new MediaPlayer is created
    private double bassGain = 0.0;
    private double midGain = 0.0;
    private double trebleGain = 0.0;

    // -------------------------------------------------------------------------
    // Player binding
    // -------------------------------------------------------------------------

    /**
     * Associates this service with a new {@link MediaPlayer}.
     * Must be called after a new track is loaded so the EQ settings are applied
     * to the new player instance.
     *
     * @param player the newly created media player (may be {@code null} to detach)
     */
    public void attachPlayer(MediaPlayer player) {
        this.mediaPlayer = player;
        if (player != null) {
            player.setOnReady(() -> applyAll());
        }
    }

    // -------------------------------------------------------------------------
    // Band setters
    // -------------------------------------------------------------------------

    /**
     * Sets the bass gain.
     *
     * @param gainDb gain in dB, clamped to [-24, 24]
     */
    public void setBass(double gainDb) {
        bassGain = clamp(gainDb);
        applyBand(BASS_BANDS, bassGain);
    }

    /**
     * Sets the mid gain.
     *
     * @param gainDb gain in dB, clamped to [-24, 24]
     */
    public void setMid(double gainDb) {
        midGain = clamp(gainDb);
        applyBand(MID_BANDS, midGain);
    }

    /**
     * Sets the treble gain.
     *
     * @param gainDb gain in dB, clamped to [-24, 24]
     */
    public void setTreble(double gainDb) {
        trebleGain = clamp(gainDb);
        applyBand(TREBLE_BANDS, trebleGain);
    }

    /**
     * Resets all bands to 0 dB (flat response).
     */
    public void reset() {
        bassGain = midGain = trebleGain = 0.0;
        applyAll();
    }

    // -------------------------------------------------------------------------
    // Getters (for serialisation / UI initialisation)
    // -------------------------------------------------------------------------

    public double getBassGain() {
        return bassGain;
    }

    public double getMidGain() {
        return midGain;
    }

    public double getTrebleGain() {
        return trebleGain;
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    /** Applies all three band gains to the current player. */
    private void applyAll() {
        applyBand(BASS_BANDS, bassGain);
        applyBand(MID_BANDS, midGain);
        applyBand(TREBLE_BANDS, trebleGain);
    }

    /**
     * Applies a gain value to a set of equalizer band indices.
     * No-op if the player or equalizer is unavailable.
     */
    private void applyBand(int[] bandIndices, double gainDb) {
        if (mediaPlayer == null)
            return;
        AudioEqualizer eq = mediaPlayer.getAudioEqualizer();
        if (eq == null || !eq.isEnabled())
            return;
        for (int idx : bandIndices) {
            if (idx < eq.getBands().size()) {
                EqualizerBand band = eq.getBands().get(idx);
                band.setGain(gainDb);
            }
        }
    }

    /** Clamps a dB value to the JavaFX equalizer supported range. */
    private double clamp(double db) {
        return Math.max(EqualizerBand.MIN_GAIN, Math.min(EqualizerBand.MAX_GAIN, db));
    }
}
