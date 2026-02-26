package com.musicplayer.service;

import com.musicplayer.model.Track;
import javafx.beans.property.*;
import javafx.scene.media.AudioSpectrumListener;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.util.Duration;

import java.io.File;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Wraps JavaFX {@link MediaPlayer} to provide a clean playback API.
 *
 * <p>
 * Responsibilities:
 * <ul>
 * <li>Play, pause, stop, seek</li>
 * <li>Volume control</li>
 * <li>Current-time and total-duration property bindings for the UI progress
 * bar</li>
 * <li>Delegating end-of-track notification to a caller-supplied
 * {@link Runnable}</li>
 * <li>Disposing the old {@code MediaPlayer} cleanly before creating a new
 * one</li>
 * </ul>
 * </p>
 *
 * <p>
 * <strong>Threading</strong>: All methods intended to be called from the
 * JavaFX Application Thread. MediaPlayer callbacks are marshalled back to
 * the FXAT automatically by JavaFX.
 * </p>
 */
public class PlaybackService {

    private static final Logger LOG = Logger.getLogger(PlaybackService.class.getName());

    // -------------------------------------------------------------------------
    // Observable state (bound by the UI)
    // -------------------------------------------------------------------------

    /** Current playback position, updated ~4× per second by a timeline listener. */
    private final DoubleProperty currentTimeSeconds = new SimpleDoubleProperty(0);

    /** Total duration of the currently loaded track (0 until media is ready). */
    private final DoubleProperty totalDurationSeconds = new SimpleDoubleProperty(0);

    /** {@code true} while audio is actively playing. */
    private final BooleanProperty playing = new SimpleBooleanProperty(false);

    /**
     * Human-readable playback status string ("Playing", "Paused", "Stopped", …).
     */
    private final StringProperty statusText = new SimpleStringProperty("Stopped");

    /** Master volume [0.0, 1.0]. */
    private final DoubleProperty volume = new SimpleDoubleProperty(0.7);

    // -------------------------------------------------------------------------
    // Internal state
    // -------------------------------------------------------------------------

    private MediaPlayer mediaPlayer;
    private Track currentTrack;

    /** Called by the controller when a track ends naturally. */
    private Runnable onEndOfMedia;

    /**
     * Optional audio spectrum listener (e.g., wired to the BarVisualizer).
     * Set via {@link #setAudioSpectrumListener(AudioSpectrumListener)}.
     */
    private AudioSpectrumListener audioSpectrumListener;

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    /**
     * Loads and immediately starts a new track.
     * The previous {@link MediaPlayer} instance is disposed cleanly.
     *
     * @param track       the track to play
     * @param startOffset seconds from which to begin (0 for the beginning)
     */
    public void play(Track track, double startOffset) {
        dispose();
        currentTrack = track;

        File f = new File(track.getFilePath());
        if (!f.exists()) {
            statusText.set("File not found: " + f.getName());
            LOG.warning("Audio file not found: " + f.getAbsolutePath());
            return;
        }

        try {
            Media media = new Media(f.toURI().toString());
            mediaPlayer = new MediaPlayer(media);

            // Restore volume immediately
            mediaPlayer.setVolume(volume.get());

            // Bind volume changes from the slider to the player
            volume.addListener((obs, o, n) -> {
                if (mediaPlayer != null)
                    mediaPlayer.setVolume(n.doubleValue());
            });

            // Wire audio spectrum listener for the bar visualizer (if set)
            if (audioSpectrumListener != null) {
                mediaPlayer.setAudioSpectrumNumBands(64);
                mediaPlayer.setAudioSpectrumThreshold(-60);
                mediaPlayer.setAudioSpectrumInterval(0.05); // ~20 updates/sec
                mediaPlayer.setAudioSpectrumListener(audioSpectrumListener);
            }

            // When the media is ready, seek to the resume offset then start
            mediaPlayer.setOnReady(() -> {
                Duration total = mediaPlayer.getTotalDuration();
                totalDurationSeconds.set(total.toSeconds());
                if (startOffset > 0) {
                    mediaPlayer.seek(Duration.seconds(startOffset));
                }
                mediaPlayer.play();
                playing.set(true);
                statusText.set("Playing");
            });

            // Update current-time property continuously
            mediaPlayer.currentTimeProperty().addListener((obs, o, n) -> currentTimeSeconds.set(n.toSeconds()));

            // Natural end of track
            mediaPlayer.setOnEndOfMedia(() -> {
                playing.set(false);
                statusText.set("Stopped");
                currentTimeSeconds.set(0);
                if (onEndOfMedia != null)
                    onEndOfMedia.run();
            });

            // Error handling
            mediaPlayer.setOnError(() -> {
                playing.set(false);
                String msg = mediaPlayer.getError() != null
                        ? mediaPlayer.getError().getMessage()
                        : "Unknown playback error";
                statusText.set("Error: " + msg);
                LOG.log(Level.WARNING, "MediaPlayer error for " + track.getFilePath() + ": " + msg);
            });

        } catch (Exception ex) {
            statusText.set("Cannot play: " + ex.getMessage());
            LOG.log(Level.SEVERE, "Failed to create MediaPlayer for: " + track.getFilePath(), ex);
        }
    }

    /**
     * Resumes or plays the current track from the beginning if stopped.
     */
    public void play() {
        if (mediaPlayer != null) {
            mediaPlayer.play();
            playing.set(true);
            statusText.set("Playing");
        }
    }

    /**
     * Pauses playback without resetting the position.
     */
    public void pause() {
        if (mediaPlayer != null && playing.get()) {
            mediaPlayer.pause();
            playing.set(false);
            statusText.set("Paused");
        }
    }

    /**
     * Stops playback and resets the position to 0.
     */
    public void stop() {
        if (mediaPlayer != null) {
            mediaPlayer.stop();
            playing.set(false);
            statusText.set("Stopped");
            currentTimeSeconds.set(0);
        }
    }

    /**
     * Toggles between playing and paused.
     */
    public void togglePlayPause() {
        if (playing.get())
            pause();
        else
            play();
    }

    /**
     * Seeks to an absolute position in the current track.
     *
     * @param seconds target position in seconds
     */
    public void seekTo(double seconds) {
        if (mediaPlayer != null) {
            mediaPlayer.seek(Duration.seconds(seconds));
            currentTimeSeconds.set(seconds);
        }
    }

    /**
     * Seeks relative to the current position (used by keyboard arrow keys).
     *
     * @param deltaSec positive to seek forward, negative to seek backward
     */
    public void seekRelative(double deltaSec) {
        double target = Math.max(0, Math.min(totalDurationSeconds.get(),
                currentTimeSeconds.get() + deltaSec));
        seekTo(target);
    }

    /**
     * Disposes the current {@link MediaPlayer}, releasing native resources.
     * Safe to call even if no player exists.
     */
    public void dispose() {
        if (mediaPlayer != null) {
            // Snapshot resume position before disposing
            if (currentTrack != null) {
                currentTrack.setResumePositionSeconds(currentTimeSeconds.get());
            }
            mediaPlayer.stop();
            mediaPlayer.dispose();
            mediaPlayer = null;
        }
        playing.set(false);
        currentTimeSeconds.set(0);
        totalDurationSeconds.set(0);
        statusText.set("Stopped");
    }

    // -------------------------------------------------------------------------
    // Callback wiring
    // -------------------------------------------------------------------------

    /**
     * Sets a callback invoked on the JavaFX Application Thread when the current
     * track finishes playing naturally. Used by the controller to advance to the
     * next track (respecting shuffle/repeat settings).
     *
     * @param onEndOfMedia the callback to invoke
     */
    public void setOnEndOfMedia(Runnable onEndOfMedia) {
        this.onEndOfMedia = onEndOfMedia;
    }

    /**
     * Registers an {@link AudioSpectrumListener} that will be attached to every
     * new {@link MediaPlayer} created by this service.
     * Call before or between tracks; takes effect on the next
     * {@link #play(Track, double)}.
     *
     * @param listener the listener to attach, or {@code null} to disable
     */
    public void setAudioSpectrumListener(AudioSpectrumListener listener) {
        this.audioSpectrumListener = listener;
    }

    // -------------------------------------------------------------------------
    // Property accessors (for UI binding)
    // -------------------------------------------------------------------------

    public DoubleProperty currentTimeSecondsProperty() {
        return currentTimeSeconds;
    }

    public DoubleProperty totalDurationSecondsProperty() {
        return totalDurationSeconds;
    }

    public BooleanProperty playingProperty() {
        return playing;
    }

    public StringProperty statusTextProperty() {
        return statusText;
    }

    public DoubleProperty volumeProperty() {
        return volume;
    }

    public double getCurrentTimeSeconds() {
        return currentTimeSeconds.get();
    }

    public double getTotalDurationSeconds() {
        return totalDurationSeconds.get();
    }

    public boolean isPlaying() {
        return playing.get();
    }

    public Track getCurrentTrack() {
        return currentTrack;
    }

    public void setVolume(double v) {
        volume.set(Math.max(0.0, Math.min(1.0, v)));
    }
}
