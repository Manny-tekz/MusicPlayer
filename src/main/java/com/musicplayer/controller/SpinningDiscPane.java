package com.musicplayer.controller;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.RotateTransition;
import javafx.scene.effect.DropShadow;
import javafx.scene.effect.Glow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.util.Duration;

/**
 * A spinning "vinyl record" pane that displays the current track's album art
 * inside a circular disc that rotates smoothly during playback.
 *
 * <p>
 * Usage:
 * 
 * <pre>
 * SpinningDiscPane disc = new SpinningDiscPane(220);
 * disc.setAlbumArt(someImage);
 * disc.startSpinning(); // call when play starts
 * disc.pauseSpinning(); // call when paused
 * disc.stopSpinning(); // call when stopped
 * </pre>
 * </p>
 *
 * <p>
 * To adjust animation speed, change {@link #SPIN_SECONDS}.<br>
 * To change disc size, pass a different {@code size} to the constructor (or
 * {@link #DISC_SIZE_DEFAULT}).
 * </p>
 */
public class SpinningDiscPane extends StackPane {

    // -------------------------------------------------------------------------
    // Configurable constants
    // -------------------------------------------------------------------------

    /** Seconds for one full 360° rotation. Lower = faster spin. */
    private static final double SPIN_SECONDS = 5.0;

    /** Default disc diameter in pixels. */
    public static final double DISC_SIZE_DEFAULT = 220;

    /** Album art circle diameter (centrepiece). Should be ≤ disc size. */
    private static final double ART_RATIO = 0.60; // art diameter = disc * this ratio

    /** Number of groove rings drawn on the outer vinyl area. */
    private static final int GROOVE_COUNT = 8;

    // -------------------------------------------------------------------------
    // State
    // -------------------------------------------------------------------------

    private final ImageView artView;
    private final RotateTransition rotation;
    private final double discSize;
    private final double artSize;

    // -------------------------------------------------------------------------
    // Constructor
    // -------------------------------------------------------------------------

    /**
     * Creates a SpinningDiscPane with the given diameter.
     *
     * @param size the outer disc diameter in pixels (use {@link #DISC_SIZE_DEFAULT}
     *             for default)
     */
    public SpinningDiscPane(double size) {
        this.discSize = size;
        this.artSize = size * ART_RATIO;

        setPrefSize(discSize, discSize);
        setMaxSize(discSize, discSize);
        setMinSize(discSize, discSize);

        // ------------------------------------------------------------------
        // 1. Outer vinyl ring (darkest circle)
        // ------------------------------------------------------------------
        Circle outerRing = new Circle(discSize / 2, Color.rgb(28, 24, 36));
        outerRing.setStroke(Color.rgb(70, 60, 90));
        outerRing.setStrokeWidth(2);

        // ------------------------------------------------------------------
        // 2. Groove rings (concentric circles giving a vinyl appearance)
        // ------------------------------------------------------------------
        double innerEdge = artSize / 2;
        double outerEdge = discSize / 2 - 6;
        double grooveStep = (outerEdge - innerEdge) / (GROOVE_COUNT + 1);
        for (int i = 1; i <= GROOVE_COUNT; i++) {
            Circle groove = new Circle(innerEdge + grooveStep * i);
            groove.setFill(Color.TRANSPARENT);
            groove.setStroke(Color.rgb(50, 44, 65, 0.6));
            groove.setStrokeWidth(1);
            getChildren().add(groove); // added early, behind art
        }

        // ------------------------------------------------------------------
        // 3. Album art (circle-clipped ImageView)
        // ------------------------------------------------------------------
        artView = new ImageView();
        artView.setFitWidth(artSize);
        artView.setFitHeight(artSize);
        artView.setPreserveRatio(false);
        artView.setSmooth(true);

        // Circular clip – positioned at centre of the ImageView
        Circle artClip = new Circle(artSize / 2, artSize / 2, artSize / 2);
        artView.setClip(artClip);

        // Subtle edge ring around the art
        Circle artRing = new Circle(artSize / 2 + 1, Color.TRANSPARENT);
        artRing.setStroke(Color.rgb(100, 90, 130, 0.7));
        artRing.setStrokeWidth(2);

        // ------------------------------------------------------------------
        // 4. Centre spindle dot
        // ------------------------------------------------------------------
        Circle spindle = new Circle(6, Color.rgb(210, 185, 255));
        Circle spindleGlow = new Circle(4, Color.rgb(255, 250, 255));

        // ------------------------------------------------------------------
        // 5. Drop shadow + glow on the whole disc
        // ------------------------------------------------------------------
        Glow glow = new Glow(0.25);
        DropShadow shadow = new DropShadow(22, Color.color(0.42, 0.32, 0.72, 0.85));
        shadow.setSpread(0.08);
        shadow.setInput(glow);
        outerRing.setEffect(shadow);

        // Build scene graph (order matters for z-depth)
        getChildren().addAll(outerRing, artRing, artView, spindle, spindleGlow);

        // ------------------------------------------------------------------
        // 6. Rotation animation — entire StackPane rotates as one unit
        // ------------------------------------------------------------------
        rotation = new RotateTransition(Duration.seconds(SPIN_SECONDS), this);
        rotation.setByAngle(360);
        rotation.setCycleCount(RotateTransition.INDEFINITE);
        rotation.setInterpolator(Interpolator.LINEAR);
    }

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    /**
     * Updates the album art displayed in the centre of the disc.
     * Pass {@code null} to show no image (will appear as a plain dark circle).
     *
     * @param image the album art, or {@code null} for default appearance
     */
    public void setAlbumArt(Image image) {
        artView.setImage(image);
    }

    /**
     * Returns the current album art image.
     */
    public Image getAlbumArt() {
        return artView.getImage();
    }

    /**
     * Starts (or resumes) the spinning animation.
     * Includes a short fade-in to full opacity.
     */
    public void startSpinning() {
        fadeOpacity(0.7, 1.0, 300);
        if (rotation.getStatus() != javafx.animation.Animation.Status.RUNNING) {
            rotation.play();
        }
    }

    /**
     * Pauses the spinning animation.
     * Includes a short fade to indicate the paused state.
     */
    public void pauseSpinning() {
        rotation.pause();
        fadeOpacity(1.0, 0.65, 250);
    }

    /**
     * Stops and resets the spinning animation.
     */
    public void stopSpinning() {
        rotation.stop();
        setOpacity(0.55);
        setRotate(0);
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    /** Smooth opacity transition between two values. */
    private void fadeOpacity(double from, double to, double millis) {
        FadeTransition ft = new FadeTransition(Duration.millis(millis), this);
        ft.setFromValue(from);
        ft.setToValue(to);
        ft.play();
    }
}
