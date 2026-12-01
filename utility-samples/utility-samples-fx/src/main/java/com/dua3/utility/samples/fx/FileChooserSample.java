package com.dua3.utility.samples.fx;

import com.dua3.utility.fx.controls.Dialogs;
import javafx.application.Application;
import javafx.scene.control.Alert;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.nio.file.Path;
import java.util.Optional;

/** Demonstrates a file chooser with extension filters. */
public class FileChooserSample extends Application {

    private static final FileChooser.ExtensionFilter FILTER_TEXT_FILES = new FileChooser.ExtensionFilter("text files", "*.txt", "*.text");
    private static final FileChooser.ExtensionFilter FILTER_MARKDOWN_FILES = new FileChooser.ExtensionFilter("markdown files", "*.md", "*.markdown");
    private static final FileChooser.ExtensionFilter FILTER_ALL_FILES = new FileChooser.ExtensionFilter("all files", "*.*", "*");

    /**
     * Launch the sample.
     *
     * @param args command line arguments
     */
    public static void main(String[] args) {
        launch(args);
    }

    /** Constructor. */
    public FileChooserSample() { /* nothing to do */ }

    @Override
    public void start(Stage stage) {
        Optional<Path> selection = Dialogs.chooseFile(stage)
                .filter(FILTER_ALL_FILES, FILTER_TEXT_FILES, FILTER_MARKDOWN_FILES)
                .selectedFilter(FILTER_TEXT_FILES)
                .showOpenDialog();

        selection.ifPresentOrElse(
                path -> Dialogs.alert(null, Alert.AlertType.INFORMATION).title("File Selected").text("selected file: " + path).build().showAndWait(),
                () -> Dialogs.alert(null, Alert.AlertType.INFORMATION).title("No File Selected").text("No file selected").build().showAndWait()
        );
    }
}
