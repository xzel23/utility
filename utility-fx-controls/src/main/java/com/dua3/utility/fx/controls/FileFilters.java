package com.dua3.utility.fx.controls;

import com.dua3.utility.lang.LangUtil;
import javafx.stage.FileChooser;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Collection;
import java.util.LinkedHashSet;

/**
 * Utility class for creating and combining JavaFX file chooser filters.
 * <p>
 * Provides convenience factory methods for constructing
 * {@link FileChooser.ExtensionFilter} instances from varargs or
 * collections, and for combining the extension patterns of multiple filters into
 * a single filter.
 */
public final class FileFilters {
    private static final Logger LOG = LogManager.getLogger(FileFilters.class);

    /**
     * Private utility class constructor
     */
    private FileFilters() {
        // utility class constructor
    }

    /**
     * Creates a JavaFX file chooser extension filter with the specified description
     * and extension patterns.
     *
     * @param description the display name for the extension filter
     * @param extensions the file extension patterns accepted by the filter
     * @return a new {@link FileChooser.ExtensionFilter} using the specified description and extensions
     */
    public static FileChooser.ExtensionFilter createExtensionFilter(String description, String... extensions) {
        return new FileChooser.ExtensionFilter(description, extensions);
    }

    /**
     * Creates a file chooser extension filter with the specified description and
     * collection of extension patterns.
     *
     * @param description the display name for the extension filter
     * @param extensions the extension patterns accepted by the filter
     * @return a new file chooser extension filter containing the specified extension patterns
     */
    public static FileChooser.ExtensionFilter createExtensionFilter(String description, Collection<String> extensions) {
        return createExtensionFilter(description, extensions.toArray(String[]::new));
    }

    /**
     * Combines the extension patterns from the specified file chooser filters into a single
     * extension filter with the given description.
     *
     * @param description the description for the combined extension filter
     * @param filters the extension filters whose extension patterns are to be combined
     * @return a new extension filter containing the combined extension patterns
     */
    public static FileChooser.ExtensionFilter combineExtensionFilters(String description, FileChooser.ExtensionFilter... filters) {
        return combineExtensionFilters(description, LangUtil.asUnmodifiableList(filters));
    }

    /**
     * Combines the extension patterns from the supplied file chooser filters into a single
     * extension filter with the given description.
     * Duplicate extension patterns are removed while preserving their encounter order.
     * If no filters are provided, a warning is logged and an extension filter with no
     * extension patterns is created.
     *
     * @param description the description for the combined extension filter
     * @param filters the extension filters whose extension patterns are to be combined
     * @return a new extension filter containing the combined extension patterns
     */
    public static FileChooser.ExtensionFilter combineExtensionFilters(String description, Collection<FileChooser.ExtensionFilter> filters) {
        Collection<String> extensions = new LinkedHashSet<>();
        if (filters.isEmpty()) {
            LOG.warn("No filters provided for combining");
        }
        for (FileChooser.ExtensionFilter filter : filters) {
            extensions.addAll(filter.getExtensions());
        }
        return createExtensionFilter(description, extensions);
    }
}
