package com.musicplayer.controller;

import com.musicplayer.model.AppSettings;
import com.musicplayer.model.Playlist;
import com.musicplayer.model.Track;
import com.musicplayer.service.*;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Primary JavaFX controller wiring the entire application together.
 *
 * <p>
 * Follows the MVC pattern: this controller observes the services (model)
 * and updates the FXML view. All heavy IO runs on background threads via
 * {@link MetadataService}; only lightweight UI updates happen on the FXAT.
 * </p>
 *
 * <p>
 * Keyboard shortcuts registered on the {@link Scene}:
 * <ul>
 * <li>Space — Play / Pause</li>
 * <li>← / → — Seek −10 / +10 seconds</li>
 * <li>↑ / ↓ — Volume +5% / −5%</li>
 * <li>Ctrl+O — Open files</li>
 * <li>Ctrl+D — Open folder</li>
 * <li>Ctrl+S — Save playlist</li>
 * <li>Ctrl+L — Load playlist</li>
 * </ul>
 * </p>
 */
public class MainController {

    private static final Logger LOG = Logger.getLogger(MainController.class.getName());

    // =========================================================================
    // FXML injected nodes
    // =========================================================================

    @FXML
    private BorderPane rootPane;

    // -- Top toolbar --
    @FXML
    private TextField searchField;
    @FXML
    private ToggleButton themeToggle;
    @FXML
    private Label statusLabel;
    @FXML
    private ProgressBar loadingBar;

    // -- Left playlist panel --
    @FXML
    private ListView<Track> trackListView;
    @FXML
    private Label playlistNameLabel;
    @FXML
    private Label trackCountLabel;

    // -- Center now-playing --
    @FXML
    private VBox nowPlayingVBox; // outer VBox of the Now Playing card
    @FXML
    private StackPane albumArtFrame; // wraps SpinningDiscPane at runtime
    @FXML
    private ImageView albumArtView; // kept for compatibility, hidden at startup
    @FXML
    private Label nowTitleLabel;
    @FXML
    private Label nowArtistLabel;
    @FXML
    private Label nowAlbumLabel;
    @FXML
    private Slider seekSlider;
    @FXML
    private Label currentTimeLabel;
    @FXML
    private Label totalTimeLabel;

    // -- Bottom controls --
    @FXML
    private Button prevButton;
    @FXML
    private Button playPauseButton;
    @FXML
    private Button stopButton;
    @FXML
    private Button nextButton;
    @FXML
    private Slider volumeSlider;
    @FXML
    private ToggleButton shuffleButton;
    @FXML
    private ToggleButton repeatButton; // cycles NONE→ALL→ONE
    @FXML
    private Button muteButton;
    @FXML
    private Button deleteTrackButton;

    // -- Animated playback indicators --
    /** Spinning vinyl disc displayed in the album-art area. */
    private SpinningDiscPane spinningDisc;
    /** Animated bar visualizer displayed below now-playing labels. */
    private BarVisualizer barVisualizer;

    // -- Equalizer mini-panel --
    @FXML
    private Slider bassSlider;
    @FXML
    private Slider midSlider;
    @FXML
    private Slider trebleSlider;
    @FXML
    private Label bassValueLabel;
    @FXML
    private Label midValueLabel;
    @FXML
    private Label trebleValueLabel;

    // =========================================================================
    // Services
    // =========================================================================

    private final PlaybackService playbackService = new PlaybackService();
    private final PlaylistService playlistService = new PlaylistService();
    private final PersistenceService persistenceService = new PersistenceService();
    private final EqualizerService equalizerService = new EqualizerService();

    // =========================================================================
    // State
    // =========================================================================

    private AppSettings settings;

    /** FilteredList used by the search/filter feature. */
    private FilteredList<Track> filteredTracks;

    /**
     * {@code true} while the user is dragging the seek slider — prevents the
     * playback-time listener from fighting the user's drag.
     */
    private boolean seekDragging = false;

    /** Cycles: NONE → ALL → ONE → NONE */
    private Playlist.RepeatMode repeatMode = Playlist.RepeatMode.NONE;

    /** Pre-mute volume level; -1 means not muted. */
    private double preMuteVolume = -1;

    // =========================================================================
    // Initialisation
    // =========================================================================

    /**
     * Called by the FXML loader after all @FXML fields are injected.
     * Wires services, binds properties, and sets up listeners.
     */
    @FXML
    public void initialize() {
        settings = persistenceService.loadSettings();

        setupPlaylistView();
        setupPlaybackBindings();
        setupSeekSlider();
        setupVolumeSlider();
        setupEqualizer();
        setupSearch();
        setupDragAndDropOnScene();
        setupAnimatedIndicators();
        applyTheme();
        restoreSettings();

        // Wire end-of-track handler
        playbackService.setOnEndOfMedia(this::onTrackEnded);

        LOG.info("MainController initialised");
    }

    // =========================================================================
    // Public API (called by MusicPlayerApp)
    // =========================================================================

    /**
     * Called by the application after the Scene is available, so we can
     * register keyboard shortcuts and scene-level drag handlers.
     *
     * @param scene the primary scene
     */
    public void setScene(Scene scene) {
        setupKeyboardShortcuts(scene);
        // Also set drag-and-drop on the scene root
        scene.setOnDragOver(this::handleSceneDragOver);
        scene.setOnDragDropped(this::handleSceneDragDropped);
    }

    /**
     * Called by the application on window close to persist state.
     *
     * @param window the primary window (for geometry capture)
     */
    public void onWindowClose(Window window) {
        // Save resume position for the currently playing track
        Track current = playbackService.getCurrentTrack();
        if (current != null) {
            current.setResumePositionSeconds(playbackService.getCurrentTimeSeconds());
        }
        playbackService.dispose();

        // Capture window geometry
        settings.setWindowWidth(window.getWidth());
        settings.setWindowHeight(window.getHeight());
        settings.setWindowX(window.getX());
        settings.setWindowY(window.getY());

        // Volume
        settings.setVolume(volumeSlider.getValue());

        // EQ
        settings.setEqualizerBands(new double[] {
                bassSlider.getValue(), midSlider.getValue(), trebleSlider.getValue()
        });

        try {
            persistenceService.saveSettings(settings);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Could not save settings", e);
        }
    }

    // =========================================================================
    // FXML action handlers
    // =========================================================================

    /** Opens a file chooser for individual audio files. */
    @FXML
    private void onOpenFiles() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Add Audio Files");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                "Audio Files",
                MetadataService.getSupportedExtensions().stream()
                        .map(e -> "*." + e).collect(Collectors.toList())));
        List<File> files = fc.showOpenMultipleDialog(rootPane.getScene().getWindow());
        if (files != null && !files.isEmpty()) {
            loadFiles(files);
        }
    }

    /** Opens a directory chooser to add an entire folder of audio files. */
    @FXML
    private void onOpenFolder() {
        DirectoryChooser dc = new DirectoryChooser();
        dc.setTitle("Add Folder");
        File dir = dc.showDialog(rootPane.getScene().getWindow());
        if (dir != null) {
            loadFiles(List.of(dir));
        }
    }

    /** Saves the current playlist to a JSON file chosen by the user. */
    @FXML
    private void onSavePlaylist() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Save Playlist");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("JSON Playlist", "*.json"));
        fc.setInitialFileName(playlistService.getPlaylist().getName() + ".json");
        File f = fc.showSaveDialog(rootPane.getScene().getWindow());
        if (f != null) {
            try {
                persistenceService.savePlaylist(playlistService.getPlaylist(), f.toPath());
                settings.setLastPlaylistPath(f.getAbsolutePath());
                persistenceService.saveSettings(settings);
                statusLabel.setText("Playlist saved.");
            } catch (IOException e) {
                showError("Save Failed", "Could not save playlist: " + e.getMessage());
            }
        }
    }

    /** Prompts the user to open a previously saved JSON playlist. */
    @FXML
    private void onLoadPlaylist() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Load Playlist");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("JSON Playlist", "*.json"));
        File f = fc.showOpenDialog(rootPane.getScene().getWindow());
        if (f != null) {
            loadPlaylistFromPath(f.toPath());
        }
    }

    /** Exports the playlist in M3U format. */
    @FXML
    private void onExportM3U() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Export M3U");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("M3U Playlist", "*.m3u"));
        File f = fc.showSaveDialog(rootPane.getScene().getWindow());
        if (f != null) {
            try {
                persistenceService.exportM3U(playlistService.getPlaylist(), f.toPath());
                statusLabel.setText("M3U exported.");
            } catch (IOException e) {
                showError("Export Failed", e.getMessage());
            }
        }
    }

    // ---- Delete selected track ----

    /** Removes the currently selected track from the playlist. */
    @FXML
    private void onDeleteSelected() {
        Track selected = trackListView.getSelectionModel().getSelectedItem();
        if (selected == null)
            return;
        // Stop playback if the deleted track is currently playing
        if (selected.equals(playbackService.getCurrentTrack())) {
            playbackService.stop();
            clearNowPlaying();
        }
        playlistService.removeTrack(selected);
        updateTrackCount();
        statusLabel.setText("Track removed: " + selected.getTitle());
    }

    // ---- Mute ----

    /** Toggles mute. Stores the pre-mute volume so it can be restored. */
    @FXML
    private void onMuteToggle() {
        if (preMuteVolume < 0) {
            // Mute: store current volume and set to 0
            preMuteVolume = volumeSlider.getValue();
            volumeSlider.setValue(0);
            muteButton.setText("🔇");
        } else {
            // Unmute: restore saved volume
            volumeSlider.setValue(preMuteVolume);
            preMuteVolume = -1;
            muteButton.setText("🔊");
        }
    }

    // ---- All Songs ----

    /**
     * Shows a floating dialog listing every track in the library.
     * Double-click any row to play it immediately.
     */
    @FXML
    private void onShowAllSongs() {
        Stage dialog = new Stage();
        dialog.initOwner(rootPane.getScene().getWindow());
        dialog.initModality(javafx.stage.Modality.NONE);
        dialog.setTitle("All Songs — Library");

        ListView<Track> listView = new ListView<>(playlistService.getPlaylist().getTracks());
        listView.setPrefSize(480, 500);
        listView.setCellFactory(lv -> new TrackListCell(
                track -> {
                    playTrack(track);
                    dialog.close();
                },
                null, // no remove in library view
                null // no reorder in library view
        ));

        // Double-click to play
        listView.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                Track t = listView.getSelectionModel().getSelectedItem();
                if (t != null) {
                    playTrack(t);
                    dialog.close();
                }
            }
        });

        Label hint = new Label("Double-click or press Enter to play a track");
        hint.setStyle("-fx-font-size:11px; -fx-text-fill:#888;");

        VBox root = new VBox(6, hint, listView);
        root.setPadding(new javafx.geometry.Insets(12));
        Scene scene = new Scene(root);
        // Inherit current theme
        scene.getStylesheets().addAll(rootPane.getScene().getStylesheets());
        dialog.setScene(scene);
        dialog.show();
    }

    /** Clears the entire playlist. */
    @FXML
    private void onClearPlaylist() {
        if (playlistService.getPlaylist().isEmpty())
            return;
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Clear all tracks from the playlist?", ButtonType.YES, ButtonType.NO);
        confirm.setTitle("Clear Playlist");
        confirm.showAndWait().ifPresent(btn -> {
            if (btn == ButtonType.YES) {
                playbackService.stop();
                playlistService.clearPlaylist();
                clearNowPlaying();
                statusLabel.setText("Playlist cleared.");
            }
        });
    }

    // ---- Playback controls ----

    @FXML
    private void onPlayPause() {
        if (playbackService.isPlaying()) {
            playbackService.pause();
            playPauseButton.setText("▶");
        } else {
            // If nothing is loaded yet, start from the first/selected track
            if (playbackService.getCurrentTrack() == null) {
                Track t = playlistService.selectAt(0);
                if (t != null)
                    playTrack(t);
            } else {
                playbackService.play();
                playPauseButton.setText("⏸");
            }
        }
    }

    @FXML
    private void onStop() {
        playbackService.stop();
        playPauseButton.setText("▶");
    }

    @FXML
    private void onPrevious() {
        Track t = playlistService.previous();
        if (t != null)
            playTrackFromStart(t);
    }

    @FXML
    private void onNext() {
        Track t = playlistService.next();
        if (t != null)
            playTrackFromStart(t);
    }

    @FXML
    private void onShuffleToggle() {
        playlistService.getPlaylist().setShuffleEnabled(shuffleButton.isSelected());
        shuffleButton.setText(shuffleButton.isSelected() ? "⇌" : "⇌");
        shuffleButton.setOpacity(shuffleButton.isSelected() ? 1.0 : 0.4);
    }

    @FXML
    private void onRepeatToggle() {
        // Cycle: NONE → ALL → ONE → NONE
        repeatMode = switch (repeatMode) {
            case NONE -> Playlist.RepeatMode.ALL;
            case ALL -> Playlist.RepeatMode.ONE;
            case ONE -> Playlist.RepeatMode.NONE;
        };
        playlistService.getPlaylist().setRepeatMode(repeatMode);
        switch (repeatMode) {
            case NONE -> {
                repeatButton.setText("↻");
                repeatButton.setOpacity(0.4);
            }
            case ALL -> {
                repeatButton.setText("↻");
                repeatButton.setOpacity(1.0);
            }
            case ONE -> {
                repeatButton.setText("①");
                repeatButton.setOpacity(1.0);
            }
        }
    }

    /** Toggles between light and dark theme. */
    @FXML
    private void onThemeToggle() {
        settings.setTheme(themeToggle.isSelected()
                ? AppSettings.Theme.DARK
                : AppSettings.Theme.LIGHT);
        applyTheme();
    }

    /** Shows an "About" dialog. */
    @FXML
    private void onAbout() {
        Alert about = new Alert(Alert.AlertType.INFORMATION);
        about.setTitle("About Music Player V2");
        about.setHeaderText("Music Player V2 — v1.0.0");
        about.setContentText("Built with JavaFX 21 + Java 17.\n\nKnown limitations:\n"
                + "• MP3 support requires JavaFX Media native codec (bundled).\n"
                + "• Equalizer requires hardware or driver support on some platforms.\n"
                + "• WMA/AAC may not decode on all platforms without GStreamer.\n\n"
                + "Author: Music Player V2 Project");
        about.showAndWait();
    }

    /** Exits the application cleanly. */
    @FXML
    private void onExit() {
        Platform.exit();
    }

    // =========================================================================
    // Private — setup methods
    // =========================================================================

    /**
     * Creates the spinning disc and bar visualizer and inserts them into
     * the Now Playing section. Must be called after FXML injection.
     */
    private void setupAnimatedIndicators() {
        // ---- Spinning disc (replaces plain album art ImageView) ----
        spinningDisc = new SpinningDiscPane(SpinningDiscPane.DISC_SIZE_DEFAULT);
        spinningDisc.setOpacity(0.55); // idle state
        albumArtFrame.getChildren().add(spinningDisc); // stacked on top of hidden ImageView

        // ---- Bar visualizer (inserted late in the VBox, above the EQ section) ----
        barVisualizer = new BarVisualizer(280, 60);
        // Bind width to the VBox minus padding so it scales on resize
        barVisualizer.widthProperty().bind(
                nowPlayingVBox.widthProperty().subtract(48));
        VBox.setMargin(barVisualizer, new javafx.geometry.Insets(8, 0, 4, 0));

        // Find the insertion index: right before the EQ / spacer region
        // We insert after the progress/time row (index varies by FXML version)
        // A safe approach: insert at end-minus-2 to keep EQ at bottom
        int insertIdx = nowPlayingVBox.getChildren().size() - 2;
        if (insertIdx < 0)
            insertIdx = nowPlayingVBox.getChildren().size();
        nowPlayingVBox.getChildren().add(insertIdx, barVisualizer);

        // Wire AudioSpectrumListener → BarVisualizer
        playbackService.setAudioSpectrumListener(
                (timestamp, duration, magnitudes, phases) -> barVisualizer.updateSpectrum(magnitudes, -60f));
    }

    private void setupPlaylistView() {
        // Use a FilteredList so the search field can narrow results without
        // modifying the underlying ObservableList
        filteredTracks = new FilteredList<>(playlistService.getPlaylist().getTracks());
        trackListView.setItems(filteredTracks);

        // Custom cell factory
        trackListView.setCellFactory(lv -> new TrackListCell(
                this::playTrack,
                track -> {
                    playlistService.removeTrack(track);
                    updateTrackCount();
                },
                (from, to) -> {
                    playlistService.moveTrack(from, to);
                    // Re-select the moved item
                    Platform.runLater(() -> trackListView.getSelectionModel().select(to));
                }));

        // Update track count label whenever list changes
        playlistService.getPlaylist().getTracks().addListener(
                (javafx.collections.ListChangeListener<Track>) c -> updateTrackCount());

        trackListView.getSelectionModel().setSelectionMode(SelectionMode.SINGLE);
        updateTrackCount();

        // Enable delete button only when a track is selected
        trackListView.getSelectionModel().selectedItemProperty().addListener(
                (obs, o, n) -> deleteTrackButton.setDisable(n == null));
    }

    private void setupPlaybackBindings() {
        // Keep play/pause button text in sync with playing state
        playbackService.playingProperty().addListener((obs, wasPlaying, isPlaying) -> Platform.runLater(() -> {
            playPauseButton.setText(isPlaying ? "⏸" : "▶");
            // Control animations in sync with playback
            if (isPlaying) {
                spinningDisc.startSpinning();
                barVisualizer.start();
            } else {
                spinningDisc.pauseSpinning();
                barVisualizer.pause();
            }
        }));

        // Status bar
        playbackService.statusTextProperty()
                .addListener((obs, o, n) -> Platform.runLater(() -> statusLabel.setText(n)));
    }

    private void setupSeekSlider() {
        // Update seek slider as playback progresses
        playbackService.currentTimeSecondsProperty().addListener((obs, o, n) -> {
            if (!seekDragging) {
                double total = playbackService.getTotalDurationSeconds();
                if (total > 0) {
                    seekSlider.setValue(n.doubleValue() / total * 100.0);
                }
                currentTimeLabel.setText(formatSeconds(n.doubleValue()));
            }
        });

        playbackService.totalDurationSecondsProperty().addListener(
                (obs, o, n) -> Platform.runLater(() -> totalTimeLabel.setText(formatSeconds(n.doubleValue()))));

        // Detect when user starts dragging the slider
        seekSlider.setOnMousePressed(e -> seekDragging = true);
        seekSlider.setOnMouseReleased(e -> {
            seekDragging = false;
            double target = seekSlider.getValue() / 100.0
                    * playbackService.getTotalDurationSeconds();
            playbackService.seekTo(target);
        });
    }

    private void setupVolumeSlider() {
        volumeSlider.setValue(settings.getVolume() * 100.0);
        // Bind slider → service
        volumeSlider.valueProperty().addListener((obs, o, n) -> playbackService.setVolume(n.doubleValue() / 100.0));
    }

    private void setupEqualizer() {
        double[] bands = settings.getEqualizerBands();
        if (bands != null && bands.length >= 3) {
            bassSlider.setValue(bands[0]);
            midSlider.setValue(bands[1]);
            trebleSlider.setValue(bands[2]);
        }

        // Live update labels and EQ engine
        bassSlider.valueProperty().addListener((obs, o, n) -> {
            equalizerService.setBass(n.doubleValue());
            bassValueLabel.setText(String.format("%+.0f dB", n.doubleValue()));
        });
        midSlider.valueProperty().addListener((obs, o, n) -> {
            equalizerService.setMid(n.doubleValue());
            midValueLabel.setText(String.format("%+.0f dB", n.doubleValue()));
        });
        trebleSlider.valueProperty().addListener((obs, o, n) -> {
            equalizerService.setTreble(n.doubleValue());
            trebleValueLabel.setText(String.format("%+.0f dB", n.doubleValue()));
        });

        // Initialise labels
        bassValueLabel.setText(String.format("%+.0f dB", bassSlider.getValue()));
        midValueLabel.setText(String.format("%+.0f dB", midSlider.getValue()));
        trebleValueLabel.setText(String.format("%+.0f dB", trebleSlider.getValue()));
    }

    private void setupSearch() {
        searchField.textProperty().addListener((obs, o, q) -> playlistService.setFilter(filteredTracks, q));
    }

    private void setupDragAndDropOnScene() {
        // Also handled on scene in setScene(); this is for rootPane fallback
        rootPane.setOnDragOver(this::handleSceneDragOver);
        rootPane.setOnDragDropped(this::handleSceneDragDropped);
    }

    private void setupKeyboardShortcuts(Scene scene) {
        scene.setOnKeyPressed(e -> {
            switch (e.getCode()) {
                case SPACE -> {
                    onPlayPause();
                    e.consume();
                }
                case LEFT -> {
                    playbackService.seekRelative(-10);
                    e.consume();
                }
                case RIGHT -> {
                    playbackService.seekRelative(+10);
                    e.consume();
                }
                case UP -> {
                    volumeSlider.setValue(Math.min(100, volumeSlider.getValue() + 5));
                    e.consume();
                }
                case DOWN -> {
                    volumeSlider.setValue(Math.max(0, volumeSlider.getValue() - 5));
                    e.consume();
                }
                case DELETE, BACK_SPACE -> {
                    onDeleteSelected();
                    e.consume();
                }
                case M -> {
                    onMuteToggle();
                    e.consume();
                }
                case O -> {
                    if (e.isControlDown()) {
                        onOpenFiles();
                        e.consume();
                    }
                }
                case D -> {
                    if (e.isControlDown()) {
                        onOpenFolder();
                        e.consume();
                    }
                }
                case S -> {
                    if (e.isControlDown()) {
                        onSavePlaylist();
                        e.consume();
                    }
                }
                case L -> {
                    if (e.isControlDown()) {
                        onLoadPlaylist();
                        e.consume();
                    }
                }
                default -> {
                }
            }
        });
    }

    // =========================================================================
    // Private — drag-and-drop handlers
    // =========================================================================

    private void handleSceneDragOver(DragEvent e) {
        if (e.getDragboard().hasFiles()) {
            e.acceptTransferModes(TransferMode.COPY);
        }
        e.consume();
    }

    private void handleSceneDragDropped(DragEvent e) {
        Dragboard db = e.getDragboard();
        boolean success = false;
        if (db.hasFiles()) {
            loadFiles(db.getFiles());
            success = true;
        }
        e.setDropCompleted(success);
        e.consume();
    }

    // =========================================================================
    // Private — playback helpers
    // =========================================================================

    /**
     * Always starts playback of the given track from the beginning (position 0).
     * Used when user explicitly selects a track, or clicks next/previous.
     */
    private void playTrackFromStart(Track track) {
        playbackService.play(track, 0);
        updateNowPlaying(track);
        int idx = playlistService.getPlaylist().getTracks().indexOf(track);
        playlistService.setCurrentIndex(idx);
        trackListView.getSelectionModel().select(track);
        trackListView.scrollTo(track);
        playPauseButton.setText("⏸");
    }

    /**
     * Starts playback of the given track, respecting the resume position
     * stored in the track. Used only when resuming a session.
     */
    private void playTrack(Track track) {
        playbackService.play(track, 0); // always start from beginning when selected
        updateNowPlaying(track);
        // Highlight in list
        int idx = playlistService.getPlaylist().getTracks().indexOf(track);
        playlistService.setCurrentIndex(idx);
        trackListView.getSelectionModel().select(track);
        trackListView.scrollTo(track);
        playPauseButton.setText("⏸");
    }

    /**
     * Called by {@link PlaybackService} when a track finishes naturally.
     * Already on the JavaFX Application Thread (MediaPlayer callbacks are
     * marshalled).
     */
    private void onTrackEnded() {
        Track next = playlistService.next();
        if (next != null) {
            playTrackFromStart(next);
        } else {
            clearNowPlaying();
            playPauseButton.setText("▶");
        }
    }

    // =========================================================================
    // Private — metadata loading
    // =========================================================================

    /**
     * Starts a background {@link MetadataService} to load audio files.
     * Shows a progress bar while running; hides it on completion or failure.
     */
    private void loadFiles(List<File> files) {
        MetadataService svc = new MetadataService(files);

        loadingBar.setVisible(true);
        loadingBar.progressProperty().bind(svc.progressProperty());
        statusLabel.textProperty().bind(svc.messageProperty());

        svc.setOnSucceeded(event -> Platform.runLater(() -> {
            @SuppressWarnings("unchecked")
            List<Track> tracks = (List<Track>) event.getSource().getValue();
            playlistService.addTracks(tracks);
            updateTrackCount();
            loadingBar.progressProperty().unbind();
            statusLabel.textProperty().unbind();
            loadingBar.setVisible(false);
            statusLabel.setText(tracks.size() + " track(s) added.");
        }));

        svc.setOnFailed(event -> Platform.runLater(() -> {
            loadingBar.progressProperty().unbind();
            statusLabel.textProperty().unbind();
            loadingBar.setVisible(false);
            Throwable ex = event.getSource().getException();
            String msg = ex != null ? ex.getMessage() : "Unknown error";
            statusLabel.setText("Load failed: " + msg);
            LOG.log(Level.WARNING, "MetadataService failed", ex);
        }));

        svc.start();
    }

    /** Loads a playlist JSON from disk and replaces the current playlist. */
    private void loadPlaylistFromPath(Path path) {
        try {
            Playlist loaded = persistenceService.loadPlaylist(path);
            playbackService.stop();
            playlistService.setPlaylist(loaded);

            // Rewire filtered list to the new observable list
            filteredTracks = new FilteredList<>(loaded.getTracks());
            trackListView.setItems(filteredTracks);
            clearNowPlaying();
            playlistNameLabel.setText(loaded.getName());
            updateTrackCount();
            settings.setLastPlaylistPath(path.toAbsolutePath().toString());
            persistenceService.saveSettings(settings);
            statusLabel.setText("Playlist loaded: " + loaded.getName());
        } catch (IOException e) {
            showError("Load Failed", e.getMessage());
        }
    }

    // =========================================================================
    // Private — settings / theme
    // =========================================================================

    private void applyTheme() {
        Scene scene = rootPane.getScene();
        if (scene == null)
            return; // Called before scene is set; will be reapplied later.

        scene.getStylesheets().clear();
        String css = (settings.getTheme() == AppSettings.Theme.DARK)
                ? "/com/musicplayer/css/dark.css"
                : "/com/musicplayer/css/light.css";
        scene.getStylesheets().add(getClass().getResource(css).toExternalForm());
        themeToggle.setSelected(settings.getTheme() == AppSettings.Theme.DARK);
        themeToggle.setText(settings.getTheme() == AppSettings.Theme.DARK ? "☀" : "🌙");
    }

    /**
     * Called after scene is attached; re-applies theme and restores last playlist.
     */
    public void postSceneInit() {
        applyTheme();

        // Restore last playlist
        String lastPath = settings.getLastPlaylistPath();
        if (lastPath != null && !lastPath.isBlank()) {
            Path p = Paths.get(lastPath);
            if (p.toFile().exists()) {
                loadPlaylistFromPath(p);
            }
        }
    }

    private void restoreSettings() {
        playbackService.setVolume(settings.getVolume());
        shuffleButton.setOpacity(0.4);
        repeatButton.setOpacity(0.4);
    }

    // =========================================================================
    // Private — UI helpers
    // =========================================================================

    private void updateNowPlaying(Track track) {
        nowTitleLabel.setText(track.getTitle() != null ? track.getTitle() : "(Unknown Title)");
        nowArtistLabel.setText(track.getArtist() != null ? track.getArtist() : "(Unknown Artist)");
        nowAlbumLabel.setText(track.getAlbum() != null ? track.getAlbum() : "");

        // Album artwork — forward to both the legacy ImageView and the spinning disc
        if (track.getAlbumArtData() != null && track.getAlbumArtData().length > 0) {
            try {
                Image img = new Image(new ByteArrayInputStream(track.getAlbumArtData()));
                albumArtView.setImage(img);
                spinningDisc.setAlbumArt(img);
            } catch (Exception e) {
                setDefaultAlbumArt();
            }
        } else {
            setDefaultAlbumArt();
        }
    }

    private void clearNowPlaying() {
        nowTitleLabel.setText("No track selected");
        nowArtistLabel.setText("");
        nowAlbumLabel.setText("");
        seekSlider.setValue(0);
        currentTimeLabel.setText("0:00");
        totalTimeLabel.setText("0:00");
        setDefaultAlbumArt();
        spinningDisc.stopSpinning();
        barVisualizer.stop();
    }

    private void setDefaultAlbumArt() {
        try (InputStream is = getClass().getResourceAsStream("/com/musicplayer/images/default_art.png")) {
            if (is != null) {
                Image img = new Image(is);
                albumArtView.setImage(img);
                spinningDisc.setAlbumArt(img);
            } else {
                spinningDisc.setAlbumArt(null);
            }
        } catch (Exception e) {
            albumArtView.setImage(null);
            spinningDisc.setAlbumArt(null);
        }
    }

    private void updateTrackCount() {
        int count = playlistService.getPlaylist().size();
        trackCountLabel.setText(count + (count == 1 ? " track" : " tracks"));
    }

    private static String formatSeconds(double seconds) {
        if (Double.isNaN(seconds) || seconds < 0)
            return "0:00";
        int total = (int) seconds;
        return String.format("%d:%02d", total / 60, total % 60);
    }

    private void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}
