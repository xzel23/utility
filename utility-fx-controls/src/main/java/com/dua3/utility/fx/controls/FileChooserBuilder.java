// Copyright 2019 Axel Howind
// 
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
// 
//     http://www.apache.org/licenses/LICENSE-2.0
// 
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

package com.dua3.utility.fx.controls;

import com.dua3.utility.io.IoUtil;
import com.dua3.utility.lang.LangUtil;
import javafx.stage.FileChooser;
import javafx.stage.FileChooser.ExtensionFilter;
import javafx.stage.Window;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.Nullable;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.SequencedMap;
import java.util.Set;

/**
 * Builder for file open/save dialogs.
 * <p>
 * Provides a fluent interface to create file dialogs.
 */
public class FileChooserBuilder {
    private static final Logger LOG = LogManager.getLogger(FileChooserBuilder.class);

    private final @Nullable Window parentWindow;
    private Path initialDir = IoUtil.getUserHome();
    private @Nullable String title = null;
    private @Nullable String initialFileName = null;
    private SequencedMap<FilterKey, ExtensionFilter> filters = new LinkedHashMap<>();
    private @Nullable FilterKey selectedFilter = null;

    FileChooserBuilder(@Nullable Window parentWindow) {
        this.parentWindow = parentWindow;
    }

    /**
     * Show "Open" dialog.
     *
     * @return an Optional containing the selected file.
     */
    public Optional<Path> showOpenDialog() {
        FileChooser chooser = build();
        return Optional.ofNullable(chooser.showOpenDialog(parentWindow)).map(File::toPath);
    }

    FileChooser build() {
        FileChooser chooser = new FileChooser();

        LangUtil.applyIfNonNull(title, chooser::setTitle);

        configureFilters(chooser);

        Controls.setInitialDirectory(chooser::setInitialDirectory, initialDir);
        LOG.trace("initial directory: {}", chooser::getInitialDirectory);

        LangUtil.applyIfNonNull(initialFileName, chooser::setInitialFileName);

        return chooser;
    }

    private void configureFilters(FileChooser chooser) {
        // AppKit removes duplicate popup titles, so JavaFX can report the wrong filter index.
        Set<String> reservedDescriptions = new HashSet<>();
        filters.keySet().forEach(key -> reservedDescriptions.add(key.description()));
        Set<String> usedDescriptions = new HashSet<>();
        ExtensionFilter selection = null;

        for (var entry : filters.entrySet()) {
            FilterKey key = entry.getKey();
            ExtensionFilter filter = entry.getValue();
            String description = key.description();
            if (!usedDescriptions.add(description)) {
                int suffix = 2;
                String uniqueDescription;
                do {
                    uniqueDescription = description + " (" + suffix++ + ")";
                } while (!reservedDescriptions.add(uniqueDescription));
                LOG.warn("Duplicate file chooser filter description '{}' for extensions {}. Displaying it as '{}'.",
                        description, key.extensions(), uniqueDescription);
                filter = new ExtensionFilter(uniqueDescription, key.extensions());
            }
            chooser.getExtensionFilters().add(filter);
            if (key.equals(selectedFilter)) {
                selection = filter;
            }
        }

        chooser.setSelectedExtensionFilter(selection);
    }

    private static void addFilter(SequencedMap<FilterKey, ExtensionFilter> filters, ExtensionFilter filter) {
        FilterKey key = new FilterKey(filter);
        if (filters.putIfAbsent(key, filter) != null) {
            LOG.warn("Ignoring duplicate file chooser filter '{}' for extensions {}.", key.description(), key.extensions());
        }
    }

    private record FilterKey(String description, List<String> extensions) {
        private FilterKey(ExtensionFilter filter) {
            this(filter.getDescription(), filter.getExtensions());
        }
    }

    /**
     * Show "Open multiple" dialog.
     *
     * @return a List containing the selected files, or an empty list if no files were selected
     */
    public List<Path> showOpenMultipleDialog() {
        FileChooser chooser = build();
        List<File> files = chooser.showOpenMultipleDialog(parentWindow);
        return files == null ? Collections.emptyList() : files.stream().map(File::toPath).toList();
    }

    /**
     * Show "Save" dialog.
     *
     * @return an Optional containing the selected file.
     */
    public Optional<Path> showSaveDialog() {
        FileChooser chooser = build();
        return Optional.ofNullable(chooser.showSaveDialog(parentWindow)).map(File::toPath);
    }

    /**
     * Set initial filename and directory.
     *
     * @param file the file
     * @return this instance
     */
    public FileChooserBuilder initialFile(Path file) {
        if (Files.isDirectory(file)) {
            initialDir(file);
        } else {
            Path fileName = file.getFileName();
            initialFileName(fileName == null ? null : fileName.toString());
            initialDir(file.getParent());
        }
        return this;
    }

    /**
     * Set title.
     *
     * @param title the title
     * @return this instance
     */
    public FileChooserBuilder title(@Nullable String title) {
        this.title = title;
        return this;
    }

    /**
     * Set initial filename.
     *
     * @param initialFileName the initial filename
     * @return this instance
     */
    public FileChooserBuilder initialFileName(@Nullable String initialFileName) {
        this.initialFileName = initialFileName;
        return this;
    }

    /**
     * Set initial directory. If the initial directory is inaccessible or non-existent, it will be ignored when
     * creating the dialog. If it exists, but is a regular file, the dialog will be created with the file's parent
     * directory set as its initial directory.
     *
     * @param initialDir the initial directory
     * @return this instance
     */
    public FileChooserBuilder initialDir(@Nullable Path initialDir) {
        this.initialDir = initialDir != null ? initialDir : IoUtil.getUserHome();
        return this;
    }

    /**
     * Add filter to the list of filters.
     *
     * @param name    the filter name
     * @param pattern the pattern(s) to use for this filter
     * @return this instance
     */
    public FileChooserBuilder addFilter(String name, String... pattern) {
        addFilter(filters, FileFilters.createExtensionFilter(name, pattern));
        return this;
    }

    /**
     * Set filters.
     * <p>
     * The current filters will be replaced.
     *
     * @param filters the filters to set
     * @return this instance
     */
    public FileChooserBuilder filter(Collection<ExtensionFilter> filters) {
        SequencedMap<FilterKey, ExtensionFilter> replacement = new LinkedHashMap<>();
        filters.forEach(filter -> addFilter(replacement, filter));
        this.filters = replacement;
        return this;
    }

    /**
     * Set filters.
     * <p>
     * The current filters will be replaced.
     *
     * @param filters the filters to set
     * @return this instance
     */
    public FileChooserBuilder filter(ExtensionFilter... filters) {
        return filter(List.of(filters));
    }

    /**
     * Set selected filter.
     * <p>
     * The dialog reuses an existing filter with the same description and extensions,
     * or appends the selected filter if there is no match.
     *
     * @param filter the selected filter
     * @return this instance
     */
    public FileChooserBuilder selectedFilter(@Nullable ExtensionFilter filter) {
        if (filter == null) {
            selectedFilter = null;
        } else {
            FilterKey key = new FilterKey(filter);
            selectedFilter = key;
            if (filters.putIfAbsent(key, filter) != null) {
                LOG.debug("Reusing file chooser filter '{}' for extensions {}.", key.description(), key.extensions());
            }
        }
        return this;
    }

}
