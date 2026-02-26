module com.musicplayer {
    requires javafx.controls;
    requires javafx.fxml;
    requires javafx.media;
    requires javafx.swing;
    requires java.logging;
    requires java.desktop;

    // Jackson
    requires com.fasterxml.jackson.databind;
    requires com.fasterxml.jackson.core;
    requires com.fasterxml.jackson.annotation;

    // jaudiotagger
    requires jaudiotagger;

    // Open packages to JavaFX FXML reflection
    opens com.musicplayer to javafx.fxml;
    opens com.musicplayer.controller to javafx.fxml;
    opens com.musicplayer.model to javafx.fxml, com.fasterxml.jackson.databind;
    opens com.musicplayer.service to javafx.fxml;

    exports com.musicplayer;
    exports com.musicplayer.model;
    exports com.musicplayer.service;
    exports com.musicplayer.controller;
}
