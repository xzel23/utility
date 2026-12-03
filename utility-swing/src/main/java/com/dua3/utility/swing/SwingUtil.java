// Copyright (c) 2019 Axel Howind
//
// This software is released under the MIT License.
// https://opensource.org/licenses/MIT

package com.dua3.utility.swing;

import com.dua3.utility.awt.AwtUtil;
import com.dua3.utility.math.geometry.Scale2f;
import org.jspecify.annotations.Nullable;
import com.dua3.utility.data.Pair;
import com.dua3.utility.lang.Platform;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.LogManager;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.Adjustable;
import java.awt.Component;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsEnvironment;
import java.awt.HeadlessException;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetDragEvent;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.event.ActionEvent;
import java.awt.event.AdjustmentEvent;
import java.awt.event.AdjustmentListener;
import java.io.File;
import java.io.IOException;
import java.io.Serial;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Utility methods for Swing applications.
 */
@SuppressWarnings("NumericCastThatLosesPrecision")
public final class SwingUtil {
    /**
     * Logger instance.
     */
    private static final Logger LOG = LogManager.getLogger(SwingUtil.class);

    static {
        boolean isHeadless = GraphicsEnvironment.isHeadless();
        @SuppressWarnings("AccessOfSystemProperties")
        boolean isJavaAwtHeadless = Boolean.getBoolean("java.awt.headless");
        if (isHeadless) {
            LOG.warn("No GraphicsEnvironment, swing will not work!");
        }
        if (isJavaAwtHeadless) {
            LOG.warn("Headless mode is enabled, swing will not work!");
        }
    }

    // Utility class, should not be instantiated
    private SwingUtil() { /* utility class */ }

    /**
     * Create an action to be used in menus.
     *
     * @param name              the name to display
     * @param onActionPerformed the Consumer that gets called when the Action is
     *                          invoked
     * @return new Action instance
     */
    @SuppressWarnings({"UseOfClone", "java:S2975"})
    public static Action createAction(String name, Consumer<? super ActionEvent> onActionPerformed) {
        return new AbstractAction(name) {
            @Serial
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent evt) {
                onActionPerformed.accept(evt);
            }

            @Override
            public AbstractAction clone() throws CloneNotSupportedException {
                return (AbstractAction) super.clone();
            }
        };
    }

    /**
     * Create an action to be used in menus.
     *
     * @param name              the name to display
     * @param onActionPerformed the Runnable that gets called when the Action is
     *                          invoked
     * @return new Action instance
     */
    @SuppressWarnings({"UseOfClone", "java:S2975"})
    public static Action createAction(String name, Runnable onActionPerformed) {
        return new AbstractAction(name) {
            @Serial
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                onActionPerformed.run();
            }

            @Override
            public AbstractAction clone() throws CloneNotSupportedException {
                return (AbstractAction) super.clone();
            }
        };
    }

    /**
     * Scroll pane to bottom.
     *
     * @param sp a scroll pane
     */
    public static void scrollToBottom(JScrollPane sp) {
        scrollToEnd(sp.getVerticalScrollBar());
    }

    /**
     * Scroll scrollbar to end.
     *
     * @param sb a scroll bar
     */
    public static void scrollToEnd(JScrollBar sb) {
        AdjustmentListener autoScroller = new AdjustmentListener() {
            @Override
            public void adjustmentValueChanged(AdjustmentEvent e) {
                Adjustable adjustable = e.getAdjustable();
                adjustable.setValue(adjustable.getMaximum());
                sb.removeAdjustmentListener(this);
            }
        };
        sb.addAdjustmentListener(autoScroller);
    }

    /**
     * Set the Swing Look&amp;Feel to the native Look&amp;Feel.
     * On macOS, the global menubar is also enabled.
     */
    public static void setNativeLookAndFeel() {
        setNativeLookAndFeelInternal(null);
    }

    /**
     * Set the Swing Look&amp;Feel to the native Look&amp;Feel.
     * On macOS, the global menubar is also enabled.
     *
     * @param applicationName the application name to set
     */
    public static void setNativeLookAndFeel(String applicationName) {
        setNativeLookAndFeelInternal(applicationName);
    }

    @SuppressWarnings("AccessOfSystemProperties")
    private static void setNativeLookAndFeelInternal(@Nullable String applicationName) {
        if (Platform.isMacOS()) {
            if (applicationName != null) {
                System.setProperty("com.apple.mrj.application.apple.menu.about.name", applicationName);
                System.setProperty("apple.awt.application.name", applicationName);
            }
            // Need for macos global menubar
            System.setProperty("apple.laf.useScreenMenuBar", "true");
        }

        try {
            // Set system L&F
            String lafName = UIManager.getSystemLookAndFeelClassName();
            UIManager.setLookAndFeel(lafName);
        } catch (UnsupportedLookAndFeelException | ClassNotFoundException | InstantiationException
                 | IllegalAccessException e) {
            LOG.warn("could not set look&feel", e);
        }
    }

    /**
     * Show directory open dialog.
     *
     * @param parent  the parent component for the dialog
     * @param current the current file, it determines the folder shown when the
     *                dialog opens
     * @return Optional containing the path to the selected file.
     */
    public static Optional<Path> showDirectoryOpenDialog(@Nullable Component parent, Path current) {
        return showOpenDialog(parent, current, JFileChooser.DIRECTORIES_ONLY);
    }

    /**
     * Show file open dialog.
     *
     * @param parent  the parent component for the dialog
     * @param current the current file, it determines the folder shown when the
     *                dialog opens
     * @param types   the selectable file name filters, given as pairs of
     *                description
     *                and one or more extensions
     * @return Optional containing the path to the selected file.
     */
    @SafeVarargs
    public static Optional<Path> showFileOpenDialog(@Nullable Component parent, Path current, Pair<String, String[]>... types) {
        return showOpenDialog(parent, current, JFileChooser.FILES_ONLY, types);
    }

    /**
     * Show file save dialog.
     *
     * @param parent  the parent component for the dialog
     * @param current the current file, it determines the folder shown when the
     *                dialog opens
     * @param types   the selectable file name filters, given as pairs of
     *                description and one or more extensions
     * @return Optional containing the path to the selected file.
     */
    @SafeVarargs
    public static Optional<Path> showFileSaveDialog(@Nullable Component parent, Path current, Pair<String, String[]>... types) {
        return showFileDialog(parent, current, JFileChooser.FILES_ONLY, JFileChooser::showSaveDialog, types);
    }

    /**
     * Execute update and scroll to bottom.
     * <p>
     * If the JScrollPane given as parameter is scrolled to the bottom prior to
     * performing the update,
     * it will be scrolled to the bottom after executing the update. Otherwise, only
     * the update is performed.
     * </p>
     *
     * @param sp     a scroll pane
     * @param update Runnable to do the update
     */
    public static void updateAndScrollToBottom(JScrollPane sp, Runnable update) {
        updateAndScrollToEnd(sp.getVerticalScrollBar(), update);
    }

    /**
     * Execute update and scroll to end.
     * <p>
     * If the JScrollBar given as parameter is scrolled to the end prior to
     * performing the update,
     * it will be scrolled to the end again after executing the update. Otherwise,
     * only the update is performed.
     * </p>
     *
     * @param sb     a scroll bar
     * @param update Runnable to do the update
     */
    public static void updateAndScrollToEnd(JScrollBar sb, Runnable update) {
        boolean atEnd = sb.getMaximum() == sb.getValue() + sb.getVisibleAmount();

        update.run();

        if (atEnd) {
            scrollToEnd(sb);
        }
    }

    /**
     * Show open dialog.
     *
     * @param parent        the parent component for the dialog
     * @param current       the current path selected when the dialog opens
     * @param selectionMode the selection mode as used in {@link JFileChooser#setFileSelectionMode(int)}
     * @param types         pairs(description, list of extensions) used to create {@link FileNameExtensionFilter} instances
     * @return an Optional holding the selected path or an empty Optional if nothing was selected
     */
    @SafeVarargs
    public static Optional<Path> showOpenDialog(@Nullable Component parent, Path current, int selectionMode,
                                                Pair<String, String[]>... types) {
        return showFileDialog(parent, current, selectionMode, JFileChooser::showOpenDialog, types);
    }

    @SafeVarargs
    private static Optional<Path> showFileDialog(@Nullable Component parent, Path current, int selectionMode, BiFunction<? super JFileChooser, ? super @Nullable Component, Integer> showDialog,
                                                 Pair<String, String[]>... types) {
        boolean isFileOnlySelection = selectionMode == JFileChooser.FILES_ONLY;
        File file;
        File directory = null;
        try {
            if (!Files.exists(current)) {
                file = current.toFile().getAbsoluteFile();
                directory = file;
            } else {
                if (Files.isDirectory(current)) {
                    directory = current.toFile().getAbsoluteFile();
                    file = isFileOnlySelection ? null : directory;
                } else {
                    file = current.toFile().getAbsoluteFile();
                }
            }
        } catch (UnsupportedOperationException | SecurityException e) {
            LOG.warn("path cannot be converted to file: {}", current, e);
            file = new File(".").getAbsoluteFile();
        }

        JFileChooser jfc = new JFileChooser(directory);
        for (var entry : types) {
            jfc.addChoosableFileFilter(new FileNameExtensionFilter(
                    entry.first(),
                    Objects.requireNonNull(entry.second(), "internal error, extensions must not be null")
            ));
        }

        jfc.setSelectedFile(file);
        jfc.setFileSelectionMode(selectionMode);

        int rc = showDialog.apply(jfc, parent);

        if (rc != JFileChooser.APPROVE_OPTION) {
            return Optional.empty();
        }

        Path path = jfc.getSelectedFile().toPath();

        return Optional.of(path);
    }

    /**
     * Set the unit increment.
     *
     * @param sb            the scroll bar, {@code null} is allowed
     * @param unitIncrement the unit increment
     */
    public static void setUnitIncrement(JScrollBar sb, int unitIncrement) {
        sb.setUnitIncrement(unitIncrement);
    }

    /**
     * Set the unit increment.
     *
     * @param jsp           the scroll pane
     * @param unitIncrement the unit increment
     */
    public static void setUnitIncrement(JScrollPane jsp, int unitIncrement) {
        setUnitIncrement(jsp.getHorizontalScrollBar(), unitIncrement);
        setUnitIncrement(jsp.getVerticalScrollBar(), unitIncrement);
    }

    /**
     * Create JScrollPane with unit increment set.
     *
     * @param unitIncrement the unit increment
     * @return new JScrollPane
     */
    public static JScrollPane createJScrollPane(int unitIncrement) {
        JScrollPane jsp = new JScrollPane();
        setUnitIncrement(jsp, unitIncrement);
        return jsp;
    }

    /**
     * Create JScrollPane with unit increment set.
     *
     * @param unitIncrement the unit increment
     * @param view          the view
     * @return new JScrollPane
     */
    public static JScrollPane createJScrollPane(int unitIncrement, Component view) {
        JScrollPane jsp = new JScrollPane(view);
        setUnitIncrement(jsp, unitIncrement);
        return jsp;
    }

    /**
     * Create JScrollPane with unit increment set.
     *
     * @param unitIncrement the unit increment
     * @param vsbPolicy     vertical scroll bar policy
     * @param hsbPolicy     horizontal scroll bar policy
     * @return new JScrollPane
     */
    public static JScrollPane createJScrollPane(int unitIncrement, int vsbPolicy, int hsbPolicy) {
        @SuppressWarnings("MagicConstant")
        JScrollPane jsp = new JScrollPane(vsbPolicy, hsbPolicy);
        setUnitIncrement(jsp, unitIncrement);
        return jsp;
    }

    /**
     * Create JScrollPane with unit increment set.
     *
     * @param unitIncrement the unit increment
     * @param view          the view
     * @param vsbPolicy     vertical scroll bar policy
     * @param hsbPolicy     horizontal scroll bar policy
     * @return new JScrollPane
     */
    public static JScrollPane createJScrollPane(int unitIncrement, Component view, int vsbPolicy, int hsbPolicy) {
        @SuppressWarnings("MagicConstant")
        JScrollPane jsp = new JScrollPane(view, vsbPolicy, hsbPolicy);
        setUnitIncrement(jsp, unitIncrement);
        return jsp;
    }

    /**
     * Add support for dropping Files on a component.
     *
     * @param component the component to add drop support to
     * @param action    the action to perform when files are dropped
     */
    public static void addDropFilesSupport(JComponent component, Consumer<? super Collection<File>> action) {
        addDropFilesSupport(component, action, files -> !files.isEmpty(), e -> {
        });
    }

    /**
     * Add support for dropping Files on a component.
     *
     * @param component        the component to add drop support to
     * @param action           the action to perform when files are dropped
     * @param test             Predicate to decide whether dropping is allowed (should execute fast; called frequently during drag)
     * @param exceptionHandler handler to call when an exception is caught
     */
    public static void addDropFilesSupport(JComponent component, Consumer<? super Collection<File>> action, Predicate<? super Collection<File>> test, Consumer<? super Exception> exceptionHandler) {
        if (GraphicsEnvironment.isHeadless()) {
            LOG.warn("addDropFilesSupport(): cannot add drop support in headless mode");
            return;
        }
        component.setDropTarget(new SwingDropFilesTarget(test, action, exceptionHandler));
    }

    /**
     * Add support for dropping text on a component.
     *
     * @param component the component to add drop support to
     * @param action    the action to perform when text is dropped
     */
    public static void addDropTextSupport(JComponent component, Consumer<? super String> action) {
        addDropTextSupport(component, action, text -> !text.isEmpty(), e -> {});
    }

    /**
     * Add support for dropping text on a component.
     *
     * @param component        the component to add drop support to
     * @param action           the action to perform when files are dropped
     * @param test             Predicate to decide whether dropping is allowed (should execute fast; called frequently during drag)
     * @param exceptionHandler handler to call when an exception is caught
     */
    public static void addDropTextSupport(JComponent component, Consumer<? super String> action, Predicate<? super String> test, Consumer<? super Exception> exceptionHandler) {
        if (GraphicsEnvironment.isHeadless()) {
            LOG.warn("addDropTextSupport(): cannot add drop support in headless mode");
            return;
        }

        component.setDropTarget(new SwingDropTextTarget(test, action, exceptionHandler));
    }

    /**
     * Retrieves the display scale of a given {@code Component}.
     *
     * @param component the component for which to retrieve the display scale
     * @return the display scale of the component, or the default scale if no {@link GraphicsConfiguration} is set
     * for the component
     */
    public static Scale2f getDisplayScale(JComponent component) {
        return AwtUtil.getDisplayScale(component);
    }

    private static class SwingDropFilesTarget extends DropTarget {
        private final Predicate<? super Collection<File>> test;
        private final Consumer<? super Collection<File>> action;
        private final Consumer<? super Exception> exceptionHandler;

        SwingDropFilesTarget(Predicate<? super Collection<File>> test, Consumer<? super Collection<File>> action, Consumer<? super Exception> exceptionHandler) throws HeadlessException {
            this.test = test;
            this.action = action;
            this.exceptionHandler = exceptionHandler;
        }

        @Override
        public synchronized void dragEnter(DropTargetDragEvent evt) {
            try {
                if (test.test(getFiles(evt.getTransferable()))) {
                    evt.acceptDrag(DnDConstants.ACTION_COPY);
                } else {
                    evt.rejectDrag();
                }
            } catch (Exception e) {
                LOG.warn("exception on drag enter", e);
                evt.rejectDrag();
            }
            super.dragEnter(evt);
        }

        @Override
        public synchronized void dragOver(DropTargetDragEvent evt) {
            try {
                if (test.test(getFiles(evt.getTransferable()))) {
                    evt.acceptDrag(DnDConstants.ACTION_COPY);
                } else {
                    evt.rejectDrag();
                }
            } catch (Exception e) {
                LOG.warn("exception on drag over", e);
                evt.rejectDrag();
            }
            super.dragOver(evt);
        }

        @Override
        public synchronized void drop(DropTargetDropEvent evt) {
            try {
                evt.acceptDrop(DnDConstants.ACTION_COPY);
                Collection<File> files = getFiles(evt.getTransferable());
                if (test.test(files)) {
                    action.accept(files);
                }
            } catch (Exception e) {
                LOG.warn("exception on drop", e);
            }
        }

        @SuppressWarnings("unchecked")
        private Collection<File> getFiles(Transferable transferable) {
            try {
                return (Collection<File>) transferable.getTransferData(DataFlavor.javaFileListFlavor);
            } catch (UnsupportedFlavorException | IOException e) {
                LOG.warn("exception getting data", e);
                exceptionHandler.accept(e);
                return Collections.emptyList();
            }
        }

        @Serial
        private void readObject(java.io.ObjectInputStream in) throws IOException, ClassNotFoundException {throw new java.io.NotSerializableException(getClass().getName());}

        @Serial
        private void writeObject(java.io.ObjectOutputStream out) throws IOException {throw new java.io.NotSerializableException(getClass().getName());}
    }

    private static class SwingDropTextTarget extends DropTarget {
        private final transient Predicate<? super String> test;
        private final transient Consumer<? super String> action;
        private final transient Consumer<? super Exception> exceptionHandler;

        SwingDropTextTarget(Predicate<? super String> test, Consumer<? super String> action, Consumer<? super Exception> exceptionHandler) throws HeadlessException {
            this.test = test;
            this.action = action;
            this.exceptionHandler = exceptionHandler;
        }

        @Override
        public synchronized void dragEnter(DropTargetDragEvent evt) {
            try {
                if (test.test(getText(evt.getTransferable()))) {
                    evt.acceptDrag(DnDConstants.ACTION_COPY);
                } else {
                    evt.rejectDrag();
                }
            } catch (Exception e) {
                LOG.warn("exception on drag enter", e);
                evt.rejectDrag();
            }

            super.dragEnter(evt);
        }

        @Override
        public synchronized void dragOver(DropTargetDragEvent evt) {
            try {
                if (evt.getTransferable().isDataFlavorSupported(DataFlavor.stringFlavor) && test.test(getText(evt.getTransferable()))) {
                    evt.acceptDrag(DnDConstants.ACTION_COPY);
                } else {
                    evt.rejectDrag();
                }
            } catch (Exception e) {
                LOG.warn("exception on drag over", e);
                evt.rejectDrag();
            }

            super.dragOver(evt);
        }

        @Override
        public synchronized void drop(DropTargetDropEvent evt) {
            try {
                evt.acceptDrop(DnDConstants.ACTION_COPY);
                String text = getText(evt.getTransferable());
                if (test.test(text)) {
                    action.accept(text);
                }
            } catch (Exception e) {
                LOG.warn("exception on drop", e);
            }
        }

        private String getText(Transferable transferable) {
            try {
                return (String) transferable.getTransferData(DataFlavor.stringFlavor);
            } catch (UnsupportedFlavorException | IOException e) {
                LOG.warn("exception getting data", e);
                exceptionHandler.accept(e);
                return "";
            }
        }
    }
}
