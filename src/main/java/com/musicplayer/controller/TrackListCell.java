package com.musicplayer.controller;

import com.musicplayer.model.Track;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Custom {@link ListCell} for the track {@link ListView}.
 *
 * <p>
 * Provides:
 * <ul>
 * <li>Two-line display: title (bold) + artist/album (small, muted)</li>
 * <li>Duration badge on the right</li>
 * <li>Double-click to play</li>
 * <li>Drag-to-reorder within the list</li>
 * <li>Right-click context menu: Play, Remove, Move Up, Move Down</li>
 * </ul>
 * </p>
 */
public class TrackListCell extends ListCell<Track> {

    /** DataFormat for internal drag-and-drop reorder */
    private static final DataFormat TRACK_DATA_FORMAT = new DataFormat("application/x-musicplayer-track");

    // -------------------------------------------------------------------------
    // Callbacks injected by the controller
    // -------------------------------------------------------------------------

    /** Called when the user double-clicks or chooses "Play" from context menu. */
    private final Consumer<Track> onPlay;

    /** Called when the user chooses "Remove" from context menu. */
    private final Consumer<Track> onRemove;

    /**
     * Called when D&D reorder completes.
     * Arguments: (fromIndex, toIndex).
     */
    private final BiConsumer<Integer, Integer> onMove;

    // -------------------------------------------------------------------------
    // Layout nodes
    // -------------------------------------------------------------------------

    private final Label titleLabel = new Label();
    private final Label subtitleLabel = new Label();
    private final Label durationLabel = new Label();
    private final VBox textBox = new VBox(2, titleLabel, subtitleLabel);
    private final HBox root = new HBox(8, textBox, durationLabel);

    // -------------------------------------------------------------------------
    // Constructor
    // -------------------------------------------------------------------------

    /**
     * Creates a new cell with the given action callbacks.
     *
     * @param onPlay   invoked to start playback
     * @param onRemove invoked to remove the track from the playlist
     * @param onMove   invoked with (fromIdx, toIdx) to reorder
     */
    public TrackListCell(Consumer<Track> onPlay,
            Consumer<Track> onRemove,
            BiConsumer<Integer, Integer> onMove) {
        this.onPlay = onPlay;
        this.onRemove = onRemove;
        this.onMove = onMove;

        // ---- Layout setup -----------------------------------------------
        HBox.setHgrow(textBox, Priority.ALWAYS);
        textBox.setAlignment(Pos.CENTER_LEFT);
        root.setAlignment(Pos.CENTER_LEFT);
        root.setFillHeight(true);

        titleLabel.getStyleClass().add("track-title");
        subtitleLabel.getStyleClass().add("track-subtitle");
        durationLabel.getStyleClass().add("track-duration");
        durationLabel.setMinWidth(45);
        durationLabel.setAlignment(Pos.CENTER_RIGHT);

        // Prevent text from pushing layout
        titleLabel.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(titleLabel, Priority.ALWAYS);

        // ---- Interaction ---------------------------------------------------
        setupDoubleClick();
        setupDragAndDrop();
        setupContextMenu();
    }

    // -------------------------------------------------------------------------
    // ListCell overrides
    // -------------------------------------------------------------------------

    @Override
    protected void updateItem(Track track, boolean empty) {
        super.updateItem(track, empty);
        if (empty || track == null) {
            setGraphic(null);
            setText(null);
        } else {
            titleLabel.setText(track.getTitle() != null ? track.getTitle() : "(Unknown Title)");
            subtitleLabel.setText(buildSubtitle(track));
            durationLabel.setText(track.getFormattedDuration());
            setGraphic(root);
            setText(null);
        }
    }

    // -------------------------------------------------------------------------
    // Private setup helpers
    // -------------------------------------------------------------------------

    private void setupDoubleClick() {
        setOnMouseClicked(e -> {
            if (e.getClickCount() == 2 && getItem() != null) {
                onPlay.accept(getItem());
            }
        });
    }

    private void setupContextMenu() {
        MenuItem playItem = new MenuItem("▶  Play");
        MenuItem removeItem = new MenuItem("✕  Remove");
        MenuItem upItem = new MenuItem("↑  Move Up");
        MenuItem downItem = new MenuItem("↓  Move Down");

        playItem.setOnAction(e -> {
            if (getItem() != null)
                onPlay.accept(getItem());
        });
        removeItem.setOnAction(e -> {
            if (getItem() != null)
                onRemove.accept(getItem());
        });
        upItem.setOnAction(e -> {
            int idx = getIndex();
            if (idx > 0)
                onMove.accept(idx, idx - 1);
        });
        downItem.setOnAction(e -> {
            int idx = getIndex();
            ObservableList<?> items = getListView().getItems();
            if (idx < items.size() - 1)
                onMove.accept(idx, idx + 1);
        });

        setContextMenu(new ContextMenu(playItem, removeItem,
                new SeparatorMenuItem(), upItem, downItem));
    }

    private void setupDragAndDrop() {
        // ---- Start drag ----
        setOnDragDetected(e -> {
            if (getItem() == null)
                return;
            Dragboard db = startDragAndDrop(TransferMode.MOVE);
            ClipboardContent cc = new ClipboardContent();
            // Store the source index as string (indices are stable during the gesture)
            cc.put(TRACK_DATA_FORMAT, String.valueOf(getIndex()));
            db.setContent(cc);
            e.consume();
        });

        // ---- Accept drop ----
        setOnDragOver(e -> {
            if (e.getGestureSource() != this && e.getDragboard().hasContent(TRACK_DATA_FORMAT)) {
                e.acceptTransferModes(TransferMode.MOVE);
            }
            e.consume();
        });

        // ---- Visual feedback ----
        setOnDragEntered(e -> {
            if (getItem() != null && e.getGestureSource() != this) {
                getStyleClass().add("drag-over");
            }
        });

        setOnDragExited(e -> getStyleClass().remove("drag-over"));

        // ---- Complete drag ----
        setOnDragDropped(e -> {
            if (getItem() == null)
                return;
            Dragboard db = e.getDragboard();
            boolean success = false;
            if (db.hasContent(TRACK_DATA_FORMAT)) {
                int fromIndex = Integer.parseInt((String) db.getContent(TRACK_DATA_FORMAT));
                int toIndex = getIndex();
                if (fromIndex != toIndex) {
                    onMove.accept(fromIndex, toIndex);
                    success = true;
                }
            }
            e.setDropCompleted(success);
            e.consume();
        });

        setOnDragDone(DragEvent::consume);
    }

    private String buildSubtitle(Track t) {
        String artist = (t.getArtist() != null && !t.getArtist().isBlank())
                ? t.getArtist()
                : "(Unknown Artist)";
        String album = (t.getAlbum() != null && !t.getAlbum().isBlank())
                ? t.getAlbum()
                : "";
        return album.isBlank() ? artist : artist + " · " + album;
    }
}
