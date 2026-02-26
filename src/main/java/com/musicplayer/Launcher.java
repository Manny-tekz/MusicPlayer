package com.musicplayer;

/**
 * Thin launcher shim for the fat-jar produced by maven-shade-plugin.
 *
 * <p>
 * When JavaFX classes are bundled inside a plain JAR (not on the module path),
 * the JVM launcher checks whether {@code Application} is on the class path
 * before
 * loading the main class. This intermediate launcher avoids that check by NOT
 * extending {@link javafx.application.Application} itself — it merely delegates
 * to {@link MusicPlayerApp#main}.
 * </p>
 */
public class Launcher {

    /**
     * Application entry point.
     *
     * @param args command-line arguments (forwarded to {@link MusicPlayerApp})
     */
    public static void main(String[] args) {
        MusicPlayerApp.main(args);
    }
}
