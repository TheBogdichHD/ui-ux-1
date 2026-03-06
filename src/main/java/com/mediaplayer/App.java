package com.mediaplayer;

import java.io.File;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Paths;
import java.util.Objects;

import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.media.Media;
import javafx.scene.media.MediaException;
import javafx.scene.media.MediaPlayer;
import javafx.scene.media.MediaPlayer.Status;
import javafx.scene.paint.Color;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

public class App extends Application {

    private final String APP_TITLE = "JavaFX Media Player";
    private final String CSS_PATH = "/com/mediaplayer/styles/styles.css";
    private final String SAMPLE_MEDIA_PATH = "/com/mediaplayer/media/413.4 The Mastermind.mp3";

    private final String STATUS_NO_MEDIA = "No media loaded.";
    private final String STATUS_READY = "Ready";
    private final String STATUS_PLAYING = "Playing.";
    private final String STATUS_PAUSED = "Paused.";
    private final String STATUS_STOPPED = "Stopped.";
    private final String STATUS_FINISHED = "Finished playback.";
    private final String STATUS_SELECT_MEDIA = "Select a media file first.";
    private final String STATUS_PLAYBACK_ERROR_PREFIX = "Playback error: ";
    private final String STATUS_LOAD_ERROR_PREFIX = "Unable to load media: ";

    private final String TIME_DEFAULT = "0:00 / 0:00";

    private final String OPEN_BUTTON_TEXT = "⏏  Open";
    private final String PLAY_BUTTON_TEXT = "▶  Play";
    private final String PAUSE_BUTTON_TEXT = "⏸  Pause";
    private final String STOP_BUTTON_TEXT = "⏹  Stop";

    private final Duration PLAYBACK_TRANSITION_DELAY = Duration.millis(10);
    private final Duration SEEK_UNMUTE_DELAY = Duration.millis(40);

    private MediaPlayer mediaPlayer;
    private Slider seekSlider;
    private Slider volumeSlider;
    private Label timeLabel;
    private Label fileNameLabel;
    private Label statusLabel;
    private Button playPauseButton;
    private Button stopButton;
    private boolean seeking = false;

    private double xOffset = 0;
    private double yOffset = 0;

    @Override
    public void start(Stage stage) {
        HBox titleBar = createTitleBar(stage);

        initializeUiComponents();
        Button openButton = createOpenButton();
        HBox seekRow = createSeekRow();
        HBox bottomRow = createBottomRow(openButton);

        wireUiActions(stage, openButton);

        VBox content = new VBox(10, statusLabel, fileNameLabel, seekRow, bottomRow);
        content.setPadding(new Insets(18));

        VBox root = new VBox(titleBar, content);
        root.setId("root");

        Scene scene = new Scene(root, 500, 185);
        scene.setFill(Color.TRANSPARENT);
        scene.getStylesheets()
                .add(Objects.requireNonNull(getClass().getResource(CSS_PATH))
                        .toExternalForm());

        stage.setTitle(APP_TITLE);
        stage.setScene(scene);
        stage.initStyle(StageStyle.TRANSPARENT);
        stage.setOnCloseRequest(event -> disposePlayer());
        stage.show();

        loadSampleMediaIfAvailable();
    }

    private void initializeUiComponents() {
        statusLabel = new Label(STATUS_NO_MEDIA);
        statusLabel.setId("status-label");

        fileNameLabel = new Label("");
        fileNameLabel.setId("file-name-label");

        playPauseButton = new Button(PLAY_BUTTON_TEXT);
        playPauseButton.setId("play-button");
        playPauseButton.setDisable(true);

        stopButton = new Button(STOP_BUTTON_TEXT);
        stopButton.setId("stop-button");
        stopButton.setDisable(true);

        seekSlider = new Slider(0, 1, 0);
        seekSlider.setId("seek-slider");
        seekSlider.setDisable(true);
        seekSlider.setMaxWidth(Double.MAX_VALUE);

        timeLabel = new Label(TIME_DEFAULT);
        timeLabel.setId("time-label");

        volumeSlider = new Slider(0.0, 1.0, 0.6);
        volumeSlider.setId("volume-slider");
        volumeSlider.setPrefWidth(120);
    }

    private Button createOpenButton() {
        Button openButton = new Button(OPEN_BUTTON_TEXT);
        openButton.setId("open-button");
        return openButton;
    }

    private HBox createSeekRow() {
        HBox seekRow = new HBox(10, seekSlider, timeLabel);
        seekRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(seekSlider, Priority.ALWAYS);
        return seekRow;
    }

    private HBox createBottomRow(Button openButton) {
        Label volumeLabel = new Label("🔊");
        volumeLabel.setId("volume-icon");

        HBox controls = new HBox(10, openButton, playPauseButton, stopButton);
        controls.setAlignment(Pos.CENTER_LEFT);

        HBox volumeRow = new HBox(8, volumeLabel, volumeSlider);
        volumeRow.setAlignment(Pos.CENTER_LEFT);

        HBox bottomRow = new HBox(20, controls, volumeRow);
        bottomRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(controls, Priority.ALWAYS);
        return bottomRow;
    }

    private void wireUiActions(Stage stage, Button openButton) {
        openButton.setOnAction(event -> openAndLoadMedia(stage));
        playPauseButton.setOnAction(event -> togglePlayPause());
        stopButton.setOnAction(event -> stopPlayback());

        seekSlider.setOnMousePressed(e -> {
            seeking = true;
            if (mediaPlayer != null) {
                mediaPlayer.setMute(true);
            }
        });

        seekSlider.setOnMouseReleased(e -> {
            if (mediaPlayer != null) {
                mediaPlayer.seek(Duration.seconds(seekSlider.getValue()));
                PauseTransition unmute = new PauseTransition(SEEK_UNMUTE_DELAY);
                unmute.setOnFinished(ev -> mediaPlayer.setMute(false));
                unmute.play();
            }
            seeking = false;
        });

        volumeSlider.valueProperty().addListener((observable, oldValue, newValue) -> {
            if (mediaPlayer != null) {
                mediaPlayer.setVolume(newValue.doubleValue());
            }
        });
    }

    private void loadSampleMediaIfAvailable() {
        URL sampleMediaUrl = App.class.getResource(SAMPLE_MEDIA_PATH);
        if (sampleMediaUrl != null) {
            loadMedia(sampleMediaUrl.toExternalForm());
        }
    }

    private void openAndLoadMedia(Stage stage) {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Open Audio or Video File");
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Media Files", "*.mp3", "*.m4a", "*.wav", "*.mp4", "*.m4v"));

        URL mediaFolderUrl = getClass().getResource("/com/mediaplayer/media/");
        if (mediaFolderUrl != null) {
            try {
                File mediaDir = Paths.get(mediaFolderUrl.toURI()).toFile();
                if (mediaDir.isDirectory()) {
                    fileChooser.setInitialDirectory(mediaDir);
                }
            } catch (URISyntaxException | IllegalArgumentException exception) {
            }
        }

        File selectedFile = fileChooser.showOpenDialog(stage);
        if (selectedFile == null) {
            return;
        }

        loadMedia(selectedFile.toURI().toString());
    }

    private void loadMedia(String mediaSource) {
        try {
            disposePlayer();

            prepareUiForNewMedia();
            String displayName = extractDisplayName(mediaSource);

            Media media = new Media(mediaSource);
            mediaPlayer = new MediaPlayer(media);
            mediaPlayer.setVolume(volumeSlider.getValue());

            mediaPlayer.setOnReady(() -> handleMediaReady(displayName));

            mediaPlayer.currentTimeProperty().addListener((obs, oldTime, newTime) -> {
                if (!seeking) {
                    seekSlider.setValue(newTime.toSeconds());
                }
                Duration total = mediaPlayer.getTotalDuration();
                timeLabel.setText(formatDuration(newTime) + " / " + formatDuration(total));
            });

            mediaPlayer.setOnError(this::handlePlaybackError);
            mediaPlayer.setOnEndOfMedia(this::handleEndOfMedia);
        } catch (MediaException exception) {
            applyErrorState(STATUS_LOAD_ERROR_PREFIX + exception.getMessage());
        }
    }

    private void prepareUiForNewMedia() {
        seekSlider.setDisable(true);
        seekSlider.setValue(0);
        timeLabel.setText(TIME_DEFAULT);
        fileNameLabel.setText("");
        setPlayButtonState(false, PLAY_BUTTON_TEXT);
        stopButton.setDisable(true);
    }

    private String extractDisplayName(String mediaSource) {
        try {
            return Paths.get(new URI(mediaSource)).getFileName().toString();
        } catch (URISyntaxException | IllegalArgumentException exception) {
            return mediaSource.substring(mediaSource.lastIndexOf('/') + 1);
        }
    }

    private void handleMediaReady(String displayName) {
        Duration total = mediaPlayer.getTotalDuration();
        seekSlider.setMax(total.toSeconds());
        seekSlider.setValue(0);
        seekSlider.setDisable(false);
        timeLabel.setText("0:00 / " + formatDuration(total));
        fileNameLabel.setText(displayName);
        statusLabel.setText(STATUS_READY);
        setPlayButtonState(true, PLAY_BUTTON_TEXT);
        stopButton.setDisable(false);
    }

    private void handlePlaybackError() {
        MediaException error = mediaPlayer.getError();
        String message = "Unknown playback error";
        if (error != null && error.getMessage() != null && !error.getMessage().isBlank()) {
            message = error.getMessage();
        }
        applyErrorState(STATUS_PLAYBACK_ERROR_PREFIX + message);
    }

    private void handleEndOfMedia() {
        mediaPlayer.stop();
        statusLabel.setText(STATUS_FINISHED);
        seekSlider.setValue(0);
        timeLabel.setText("0:00 / " + formatDuration(mediaPlayer.getTotalDuration()));
        setPlayButtonState(true, PLAY_BUTTON_TEXT);
    }

    private void applyErrorState(String message) {
        statusLabel.setText(message);
        setPlayButtonState(false, PLAY_BUTTON_TEXT);
        stopButton.setDisable(true);
        seekSlider.setDisable(true);
    }

    private void setPlayButtonState(boolean enabled, String text) {
        playPauseButton.setDisable(!enabled);
        playPauseButton.setText(text);
    }

    private void togglePlayPause() {
        if (mediaPlayer == null) {
            statusLabel.setText(STATUS_SELECT_MEDIA);
            return;
        }

        Status status = mediaPlayer.getStatus();
        if (status == Status.PLAYING) {
            mediaPlayer.setMute(true);
            PauseTransition delay = new PauseTransition(PLAYBACK_TRANSITION_DELAY);
            delay.setOnFinished(e -> {
                mediaPlayer.pause();
                mediaPlayer.setMute(false);
                setPlayButtonState(true, PLAY_BUTTON_TEXT);
                statusLabel.setText(STATUS_PAUSED);
            });
            delay.play();
        } else {
            Duration currentPos = mediaPlayer.getCurrentTime();
            mediaPlayer.setMute(true);
            mediaPlayer.seek(currentPos);
            mediaPlayer.play();
            setPlayButtonState(true, PAUSE_BUTTON_TEXT);
            statusLabel.setText(STATUS_PLAYING);

            PauseTransition delay = new PauseTransition(PLAYBACK_TRANSITION_DELAY);
            delay.setOnFinished(e -> {
                double target = volumeSlider.getValue();
                mediaPlayer.setVolume(0);
                mediaPlayer.setMute(false);
                Timeline fadeIn = new Timeline(
                        new KeyFrame(Duration.ZERO, new KeyValue(mediaPlayer.volumeProperty(), 0.0)),
                        new KeyFrame(PLAYBACK_TRANSITION_DELAY, new KeyValue(mediaPlayer.volumeProperty(), target)));
                fadeIn.play();
            });
            delay.play();
        }
    }

    private void stopPlayback() {
        if (mediaPlayer == null) {
            statusLabel.setText(STATUS_SELECT_MEDIA);
            return;
        }

        mediaPlayer.setMute(true);
        PauseTransition delay = new PauseTransition(PLAYBACK_TRANSITION_DELAY);
        delay.setOnFinished(e -> {
            mediaPlayer.stop();
            mediaPlayer.setMute(false);
            setPlayButtonState(true, PLAY_BUTTON_TEXT);
            statusLabel.setText(STATUS_STOPPED);
            seekSlider.setValue(0);
            timeLabel.setText("0:00 / " + formatDuration(mediaPlayer.getTotalDuration()));
        });
        delay.play();
    }

    private String formatDuration(Duration duration) {
        if (duration == null || duration.isUnknown() || duration.isIndefinite()) {
            return "0:00";
        }
        int totalSeconds = (int) duration.toSeconds();
        return String.format("%d:%02d", totalSeconds / 60, totalSeconds % 60);
    }

    private void disposePlayer() {
        if (mediaPlayer != null) {
            mediaPlayer.stop();
            mediaPlayer.dispose();
            mediaPlayer = null;
        }
    }

    private HBox createTitleBar(Stage stage) {
        Label titleLabel = new Label("  Media Player");
        titleLabel.setId("title-label");
        titleLabel.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(titleLabel, Priority.ALWAYS);

        Button minimizeButton = new Button("—");
        minimizeButton.getStyleClass().add("title-bar-btn");
        minimizeButton.setOnAction(e -> stage.setIconified(true));

        Button closeButton = new Button("✕");
        closeButton.getStyleClass().add("title-bar-btn");
        closeButton.setId("close-btn");
        closeButton.setOnAction(e -> {
            disposePlayer();
            Platform.exit();
        });

        HBox titleBar = new HBox(titleLabel, minimizeButton, closeButton);
        titleBar.setId("title-bar");
        titleBar.setAlignment(Pos.CENTER_LEFT);

        titleBar.setOnMousePressed(event -> {
            xOffset = event.getSceneX();
            yOffset = event.getSceneY();
        });

        titleBar.setOnMouseDragged(event -> {
            stage.setX(event.getScreenX() - xOffset);
            stage.setY(event.getScreenY() - yOffset);
        });

        return titleBar;
    }

    public static void main(String[] args) {
        Application.launch(args);
    }
}
