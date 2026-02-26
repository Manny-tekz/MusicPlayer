package com.musicplayer.controller;

import javafx.animation.AnimationTimer;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;

import java.util.Random;

/**
 * Canvas-based animated bar visualizer for the Now Playing section.
 *
 * <p>
 * Two data sources are supported:
 * <ol>
 * <li><b>Real-time</b>: Call {@link #updateSpectrum(float[], float)} from a
 * {@code MediaPlayer.AudioSpectrumListener} to feed actual magnitude data.</li>
 * <li><b>Simulated</b>: If no spectrum data arrives the bars animate with an
 * organic wave pattern that still responds to the playing/paused state.</li>
 * </ol>
 * </p>
 *
 * <p>
 * Configurable constants near the top of this class:
 * <ul>
 * <li>{@link #BAR_COUNT} — number of bars (wider = more detail)</li>
 * <li>{@link #FALLOFF_SPEED} — how quickly bars drop after a peak</li>
 * <li>{@link #TARGET_FPS} — rendering frame rate (default ~60 fps)</li>
 * </ul>
 * </p>
 */
public class BarVisualizer extends Canvas {

    // -------------------------------------------------------------------------
    // Configurable constants
    // -------------------------------------------------------------------------

    /** Number of frequency bars. */
    private static final int BAR_COUNT = 28;

    /** Drop speed per frame when bar falls below its target height. */
    private static final double FALLOFF_SPEED = 0.025;

    /** Rise speed (0–1 lerp factor) when a bar is below its target. */
    private static final double RISE_LERP = 0.35;

    /** Peak dot fall speed (slower than bars for a "hang" effect). */
    private static final double PEAK_FALLOFF = 0.008;

    /** Target frames per second for the animation timer. */
    private static final long TARGET_FPS = 60;

    /** Gap between bars in pixels. */
    private static final double GAP = 3;

    /** Rounded corner radius on each bar. */
    private static final double BAR_RADIUS = 3;

    /** Maximum bar height as a fraction of canvas height. */
    private static final double MAX_HEIGHT_RATIO = 0.88;

    // -------------------------------------------------------------------------
    // State
    // -------------------------------------------------------------------------

    private final double[] currentHeights = new double[BAR_COUNT];
    private final double[] targetHeights = new double[BAR_COUNT];
    private final double[] peakHeights = new double[BAR_COUNT];

    private final Random rng = new Random();

    /** Spectrum data from AudioSpectrumListener (null = use simulation). */
    private volatile float[] spectrumMagnitudes = null;

    /** dB floor reported by the MediaPlayer (usually −60). */
    private volatile float spectrumThreshold = -60f;

    private AnimationTimer timer;
    private boolean playing = false;
    private long simTick = 0;

    // -------------------------------------------------------------------------
    // Constructor
    // -------------------------------------------------------------------------

    /**
     * Creates a BarVisualizer Canvas.
     *
     * @param width  preferred width in pixels
     * @param height preferred height in pixels
     */
    public BarVisualizer(double width, double height) {
        super(width, height);
        // Draw idle state immediately so it looks intentional before playback
        drawIdle();
    }

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    /**
     * Feed real magnitude data from {@code MediaPlayer.setAudioSpectrumListener()}.
     * Call this from inside the listener callback — it is thread-safe.
     *
     * @param magnitudes per-band magnitudes in dB (length ≥ 1)
     * @param threshold  the spectrum threshold dB (e.g., −60)
     */
    public void updateSpectrum(float[] magnitudes, float threshold) {
        if (magnitudes != null) {
            this.spectrumMagnitudes = magnitudes.clone();
            this.spectrumThreshold = threshold;
        }
    }

    /**
     * Clears any real spectrum data, reverting to simulated animation.
     */
    public void clearSpectrum() {
        this.spectrumMagnitudes = null;
    }

    /**
     * Starts the animation timer. Safe to call multiple times.
     */
    public void start() {
        if (playing)
            return;
        playing = true;

        timer = new AnimationTimer() {
            private long lastNanos = 0;
            private final long frameNanos = 1_000_000_000L / TARGET_FPS;

            @Override
            public void handle(long now) {
                if (now - lastNanos < frameNanos)
                    return;
                lastNanos = now;
                simTick++;

                // --- Determine target heights ---
                float[] spectrum = spectrumMagnitudes;
                if (spectrum != null && spectrum.length >= BAR_COUNT) {
                    mapSpectrumToTargets(spectrum);
                } else {
                    simulateTargets(simTick);
                }

                // --- Smooth interpolation ---
                for (int i = 0; i < BAR_COUNT; i++) {
                    double t = targetHeights[i];
                    double c = currentHeights[i];

                    if (t > c) {
                        currentHeights[i] = c + (t - c) * RISE_LERP;
                    } else {
                        currentHeights[i] = Math.max(0, c - FALLOFF_SPEED);
                    }

                    // Peak dot logic
                    if (currentHeights[i] >= peakHeights[i]) {
                        peakHeights[i] = currentHeights[i];
                    } else {
                        peakHeights[i] = Math.max(0, peakHeights[i] - PEAK_FALLOFF);
                    }
                }

                drawBars();
            }
        };
        timer.start();
    }

    /**
     * Pauses the animation (bars gently fall to idle state).
     * The {@link AnimationTimer} keeps running so the falloff is animated.
     */
    public void pause() {
        playing = false;
        // Override all targets to zero — bars will fall naturally
        for (int i = 0; i < BAR_COUNT; i++)
            targetHeights[i] = 0;
    }

    /**
     * Stops the animation entirely and clears the canvas.
     */
    public void stop() {
        playing = false;
        if (timer != null) {
            timer.stop();
            timer = null;
        }
        for (int i = 0; i < BAR_COUNT; i++) {
            currentHeights[i] = 0;
            peakHeights[i] = 0;
            targetHeights[i] = 0;
        }
        drawIdle();
    }

    // -------------------------------------------------------------------------
    // Private — data mapping
    // -------------------------------------------------------------------------

    /**
     * Converts real AudioSpectrumListener magnitudes to normalised [0,1] targets.
     * The spectrum is down-sampled to {@link #BAR_COUNT} bars.
     */
    private void mapSpectrumToTargets(float[] magnitudes) {
        int step = Math.max(1, magnitudes.length / BAR_COUNT);
        float floor = spectrumThreshold;
        float range = -floor; // e.g., 60 dB

        for (int i = 0; i < BAR_COUNT; i++) {
            int from = i * step;
            int to = Math.min(magnitudes.length, from + step);
            float avg = 0;
            for (int j = from; j < to; j++)
                avg += magnitudes[j];
            avg /= (to - from);

            // Normalise: threshold..0 dB → 0..1
            double normalised = Math.max(0, Math.min(1.0, (avg - floor) / range));
            targetHeights[i] = normalised;
        }
    }

    /**
     * Generates an organic simulated waveform that looks musical.
     * Uses multiple overlapping sine waves to mimic a real spectrum.
     *
     * @param tick monotonically increasing frame counter
     */
    private void simulateTargets(long tick) {
        double t = tick * 0.04; // animation speed (increase for faster movement)

        for (int i = 0; i < BAR_COUNT; i++) {
            // Frequency-shaped envelope: lower bars represent bass (louder),
            // higher bars represent treble (slightly lower by default)
            double position = (double) i / (BAR_COUNT - 1); // 0..1
            double envelope = 0.7 - Math.abs(position - 0.25) * 0.6;

            // Multiple sine waves at different frequencies
            double w1 = Math.sin(t * 1.1 + i * 0.45) * 0.30;
            double w2 = Math.sin(t * 1.9 + i * 0.70) * 0.20;
            double w3 = Math.sin(t * 0.55 + i * 0.25) * 0.15;

            // Random transient pops
            double pop = (rng.nextDouble() < 0.04) ? rng.nextDouble() * 0.45 : 0;

            double raw = envelope + w1 + w2 + w3 + pop;
            targetHeights[i] = Math.max(0.03, Math.min(1.0, raw));
        }
    }

    // -------------------------------------------------------------------------
    // Private — rendering
    // -------------------------------------------------------------------------

    /** Renders the animated bars and peak dots. */
    private void drawBars() {
        double w = getWidth();
        double h = getHeight();
        double maxH = h * MAX_HEIGHT_RATIO;

        GraphicsContext gc = getGraphicsContext2D();
        gc.clearRect(0, 0, w, h);

        double barW = (w - GAP * (BAR_COUNT + 1)) / BAR_COUNT;

        for (int i = 0; i < BAR_COUNT; i++) {
            double x = GAP + i * (barW + GAP);
            double barH = currentHeights[i] * maxH;
            double y = h - barH;

            if (barH < 1)
                continue; // skip invisible bars

            // Colour gradient based on normalised height (cool→warm)
            Color top = barColor(currentHeights[i]);
            LinearGradient grad = new LinearGradient(
                    0, y, 0, h, false, CycleMethod.NO_CYCLE,
                    new Stop(0, top.brighter()),
                    new Stop(1, top.darker().darker()));
            gc.setFill(grad);
            gc.fillRoundRect(x, y, barW, barH, BAR_RADIUS, BAR_RADIUS);

            // Peak dot (hanging above the bar)
            if (peakHeights[i] > 0.05) {
                double peakY = h - peakHeights[i] * maxH - 4;
                gc.setFill(top.brighter().brighter().deriveColor(0, 1, 1, 0.85));
                gc.fillRoundRect(x, peakY, barW, 3, 1.5, 1.5);
            }
        }
    }

    /** Draws a subtle flat idle state (tiny footprint bars). */
    private void drawIdle() {
        double w = getWidth();
        double h = getHeight();
        GraphicsContext gc = getGraphicsContext2D();
        gc.clearRect(0, 0, w, h);

        double barW = (w - GAP * (BAR_COUNT + 1)) / BAR_COUNT;
        gc.setFill(Color.rgb(90, 75, 120, 0.35));
        for (int i = 0; i < BAR_COUNT; i++) {
            double x = GAP + i * (barW + GAP);
            gc.fillRoundRect(x, h - 4, barW, 4, 2, 2);
        }
    }

    /**
     * Maps a normalised height (0–1) to a colour.
     * <ul>
     * <li>0.0 – 0.4 : deep violet/purple (bass)</li>
     * <li>0.4 – 0.7 : indigo/blue (mid)</li>
     * <li>0.7 – 1.0 : cyan/white (treble / high energy)</li>
     * </ul>
     * Adjust the RGB values here to change the colour scheme.
     */
    private Color barColor(double t) {
        if (t < 0.4) {
            double u = t / 0.4; // 0..1 within bass range
            return Color.rgb(
                    lerp(u, 110, 140), // R
                    lerp(u, 40, 70), // G
                    lerp(u, 210, 230), // B
                    1.0);
        } else if (t < 0.7) {
            double u = (t - 0.4) / 0.3; // 0..1 within mid range
            return Color.rgb(
                    lerp(u, 140, 90),
                    lerp(u, 70, 150),
                    lerp(u, 230, 245),
                    1.0);
        } else {
            double u = (t - 0.7) / 0.3; // 0..1 within treble range
            return Color.rgb(
                    lerp(u, 90, 220),
                    lerp(u, 150, 240),
                    lerp(u, 245, 255),
                    1.0);
        }
    }

    /** Linear interpolation helper for integer colour channels. */
    private int lerp(double t, int from, int to) {
        return (int) Math.round(from + t * (to - from));
    }
}
