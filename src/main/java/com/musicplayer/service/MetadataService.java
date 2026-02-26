package com.musicplayer.service;

import com.musicplayer.model.Track;
import javafx.concurrent.Service;
import javafx.concurrent.Task;
import org.jaudiotagger.audio.AudioFile;
import org.jaudiotagger.audio.AudioFileIO;
import org.jaudiotagger.audio.AudioHeader;
import org.jaudiotagger.tag.FieldKey;
import org.jaudiotagger.tag.Tag;
import org.jaudiotagger.tag.images.Artwork;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * JavaFX {@link Service} that scans a list of files/folders off the
 * JavaFX Application Thread and extracts audio metadata using jaudiotagger.
 *
 * <p>
 * Usage:
 * 
 * <pre>
 * MetadataService svc = new MetadataService(files);
 * svc.setOnSucceeded(e -> addTracksToPlaylist(svc.getValue()));
 * svc.setOnFailed(e -> showError(svc.getException()));
 * svc.start();
 * </pre>
 * </p>
 */
public class MetadataService extends Service<List<Track>> {

    private static final Logger LOG = Logger.getLogger(MetadataService.class.getName());

    /** Audio file extensions the player recognises. */
    private static final List<String> SUPPORTED_EXTENSIONS = List.of("mp3", "flac", "ogg", "aac", "wav", "m4a", "wma",
            "aiff");

    private final List<File> inputFiles;

    /**
     * Constructs the service with a list of files and/or directories to scan.
     *
     * @param inputFiles individual audio files or directories to scan recursively
     */
    public MetadataService(List<File> inputFiles) {
        this.inputFiles = inputFiles;
    }

    @Override
    protected Task<List<Track>> createTask() {
        return new Task<>() {
            @Override
            protected List<Track> call() {
                // Collect all leaf audio files first so we can report accurate progress
                List<File> allAudioFiles = collectAudioFiles(inputFiles);
                List<Track> result = new ArrayList<>();
                int total = allAudioFiles.size();

                for (int i = 0; i < total; i++) {
                    if (isCancelled())
                        break;
                    File f = allAudioFiles.get(i);
                    try {
                        Track t = extractMetadata(f);
                        result.add(t);
                    } catch (Exception ex) {
                        // Skip unreadable files; log at fine level to avoid noise
                        LOG.log(Level.FINE, "Could not read metadata from: " + f.getPath(), ex);
                        // Still add a basic track so the user sees the file
                        result.add(buildFallbackTrack(f));
                    }
                    updateProgress(i + 1, total);
                    updateMessage("Loading " + f.getName() + "…");
                }
                return result;
            }

            // ------------------------------------------------------------------
            // Private helpers (inner-class scope)
            // ------------------------------------------------------------------

            /**
             * Recursively collects all supported audio files from the input list.
             */
            private List<File> collectAudioFiles(List<File> inputs) {
                List<File> out = new ArrayList<>();
                for (File f : inputs) {
                    if (f.isDirectory()) {
                        File[] children = f.listFiles();
                        if (children != null) {
                            out.addAll(collectAudioFiles(Arrays.asList(children)));
                        }
                    } else if (isSupportedAudioFile(f)) {
                        out.add(f);
                    }
                }
                return out;
            }

            /**
             * Uses jaudiotagger to extract full metadata from a single audio file.
             */
            private Track extractMetadata(File f) throws Exception {
                AudioFile audioFile = AudioFileIO.read(f);
                AudioHeader header = audioFile.getAudioHeader();
                Tag tag = audioFile.getTag();

                String title = safeTagValue(tag, FieldKey.TITLE, f.getName().replaceFirst("[.][^.]+$", ""));
                String artist = safeTagValue(tag, FieldKey.ARTIST, "(Unknown Artist)");
                String album = safeTagValue(tag, FieldKey.ALBUM, "(Unknown Album)");
                double duration = header != null ? header.getTrackLength() : 0;

                byte[] artData = null;
                if (tag != null) {
                    // First embedded artwork wins
                    List<Artwork> artworks = tag.getArtworkList();
                    if (artworks != null && !artworks.isEmpty()) {
                        artData = artworks.get(0).getBinaryData();
                    }
                }

                return new Track(UUID.randomUUID().toString(),
                        title, artist, album, duration, f.getAbsolutePath(), artData);
            }

            /** Returns a minimal Track when tag reading fails. */
            private Track buildFallbackTrack(File f) {
                String name = f.getName().replaceFirst("[.][^.]+$", "");
                return new Track(UUID.randomUUID().toString(),
                        name, "(Unknown Artist)", "(Unknown Album)",
                        0, f.getAbsolutePath(), null);
            }

            /** Safely reads a tag field, returning the default if missing or blank. */
            private String safeTagValue(Tag tag, FieldKey key, String defaultValue) {
                if (tag == null)
                    return defaultValue;
                try {
                    String v = tag.getFirst(key);
                    return (v != null && !v.isBlank()) ? v : defaultValue;
                } catch (Exception e) {
                    return defaultValue;
                }
            }
        };
    }

    // -------------------------------------------------------------------------
    // Static utilities (public — used by drag-and-drop filtering)
    // -------------------------------------------------------------------------

    /**
     * Returns {@code true} if the given file has a supported audio extension.
     *
     * @param f the file to check
     * @return support status
     */
    public static boolean isSupportedAudioFile(File f) {
        if (f == null || !f.isFile())
            return false;
        String name = f.getName().toLowerCase();
        int dot = name.lastIndexOf('.');
        if (dot < 0)
            return false;
        return SUPPORTED_EXTENSIONS.contains(name.substring(dot + 1));
    }

    /**
     * Returns the list of supported audio file extensions (without leading dot).
     *
     * @return unmodifiable extension list
     */
    public static List<String> getSupportedExtensions() {
        return SUPPORTED_EXTENSIONS;
    }
}
