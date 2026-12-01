package com.dua3.utility.fx.controls;

import javafx.stage.FileChooser.ExtensionFilter;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FileFiltersTest {

    @Test
    void createsFilterFromVarargs() {
        ExtensionFilter filter = FileFilters.createExtensionFilter("Images", "*.png", "*.jpg");

        assertEquals("Images", filter.getDescription());
        assertEquals(List.of("*.png", "*.jpg"), filter.getExtensions());
    }

    @Test
    void createsFilterFromCollectionInEncounterOrder() {
        var extensions = new LinkedHashSet<>(List.of("*.txt", "*.md", "*.log"));

        ExtensionFilter filter = FileFilters.createExtensionFilter("Text files", extensions);

        assertEquals("Text files", filter.getDescription());
        assertEquals(List.of("*.txt", "*.md", "*.log"), filter.getExtensions());
    }

    @Test
    void combinesVarargsAndKeepsFirstOccurrenceOfEachPattern() {
        ExtensionFilter images = new ExtensionFilter("Images", "*.png", "*.png", "*.jpg");
        ExtensionFilter artwork = new ExtensionFilter("Artwork", "*.svg", "*.jpg", "*.gif");

        ExtensionFilter combined = FileFilters.combineExtensionFilters("Graphics", images, artwork);

        assertEquals("Graphics", combined.getDescription());
        assertEquals(List.of("*.png", "*.jpg", "*.svg", "*.gif"), combined.getExtensions());
    }

    @Test
    void combinesCollectionInEncounterOrder() {
        ExtensionFilter text = new ExtensionFilter("Documents", "*.md", "*.txt");
        ExtensionFilter formatted = new ExtensionFilter("Documents", "*.pdf", "*.md");
        var filters = new LinkedHashSet<>(List.of(formatted, text));

        ExtensionFilter combined = FileFilters.combineExtensionFilters("Supported documents", filters);

        assertEquals("Supported documents", combined.getDescription());
        assertEquals(List.of("*.pdf", "*.md", "*.txt"), combined.getExtensions());
    }

    @Test
    void rejectsEmptyExtensionPatterns() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> FileFilters.createExtensionFilter("Empty")),
                () -> assertThrows(IllegalArgumentException.class, () -> FileFilters.createExtensionFilter("Empty", List.of()))
        );
    }

    @Test
    void rejectsEmptyFilterCombinations() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> FileFilters.combineExtensionFilters("Empty")),
                () -> assertThrows(IllegalArgumentException.class, () -> FileFilters.combineExtensionFilters("Empty", List.of()))
        );
    }
}
