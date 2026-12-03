package com.dua3.utility.swing;

import com.dua3.utility.awt.AwtFontUtil;
import com.dua3.utility.awt.AwtUtil;
import com.dua3.utility.data.Color;
import com.dua3.utility.lang.LangUtil;
import com.dua3.utility.lang.Platform;
import com.dua3.utility.math.MathUtil;
import com.dua3.utility.text.FontUtil;
import com.dua3.utility.text.RichText;
import com.dua3.utility.text.Style;
import com.dua3.utility.ui.DetachableNode;
import com.dua3.utility.ui.RichTextEditorPane;
import com.dua3.utility.ui.RichTextEditorModel;
import com.dua3.utility.ui.RichTextTableHelper;
import com.dua3.utility.ui.RichTextVisualLayoutHelper;
import com.dua3.utility.ui.VisualLine;
import org.jspecify.annotations.Nullable;

import javax.swing.Box;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JList;
import javax.swing.JToggleButton;
import javax.swing.JToolBar;
import javax.swing.Timer;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import java.awt.Component;
import java.awt.Container;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.beans.PropertyChangeListener;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Swing rich-text editor pane backed by a shared {@link com.dua3.utility.ui.RichTextEditorModel}.
 */
@SuppressWarnings("NumericCastThatLosesPrecision")
public class TextEditorPane extends TextPane implements RichTextEditorPane {

    private static final java.awt.Color SELECTION_COLOR = new java.awt.Color(0.25f, 0.45f, 0.85f, 0.35f);
    private static final int CARET_BLINK_DELAY_MS = 500;
    private static final AwtFontUtil FONT_UTIL = AwtFontUtil.getInstance();
    private static final com.dua3.utility.text.Font DEFAULT_FONT = FONT_UTIL.getDefaultFont();
    private static final Float[] DEFAULT_FONT_SIZES = {8.0f, 9.0f, 10.0f, 11.0f, 12.0f, 14.0f, 16.0f, 18.0f, 20.0f, 24.0f, 28.0f, 32.0f, 36.0f, 40.0f, 48.0f, 56.0f, 64.0f};
    private static final Color[] DEFAULT_TEXT_COLORS = {
            Color.BLACK, Color.DARKGRAY, Color.GRAY, Color.LIGHTGRAY, Color.WHITE,
            Color.RED.darker(), Color.RED, Color.RED.brighter(),
            Color.GREEN.darker(), Color.GREEN, Color.GREEN.brighter(),
            Color.BLUE.darker(), Color.BLUE, Color.BLUE.brighter(),
            Color.YELLOW.darker(), Color.YELLOW, Color.YELLOW.brighter(),
            Color.DARKCYAN, Color.DARKCYAN.brighter(), Color.LIGHTCYAN,
            Color.DARKMAGENTA, Color.DARKMAGENTA.brighter(), Color.DARKMAGENTA.brighter().brighter()
    };
    private static final Color[] DEFAULT_BACKGROUND_COLORS = {
            Color.TRANSPARENT_WHITE,
            Color.BLACK, Color.DARKGRAY, Color.GRAY, Color.LIGHTGRAY, Color.WHITE,
            Color.RED.darker(), Color.RED, Color.RED.brighter(),
            Color.GREEN.darker(), Color.GREEN, Color.GREEN.brighter(),
            Color.BLUE.darker(), Color.BLUE, Color.BLUE.brighter(),
            Color.YELLOW.darker(), Color.YELLOW, Color.YELLOW.brighter(),
            Color.DARKCYAN, Color.DARKCYAN.brighter(), Color.LIGHTCYAN,
            Color.DARKMAGENTA, Color.DARKMAGENTA.brighter(), Color.DARKMAGENTA.brighter().brighter()
    };
    private static final Dimension SYMBOL_BUTTON_SIZE = new Dimension(24, 24);

    private volatile boolean editable = true;
    private volatile boolean enterKeyInsertsNewline = true;
    private volatile boolean typingBold;
    private volatile boolean typingItalic;
    private volatile boolean typingUnderline;
    private volatile boolean typingStrikeThrough;
    private transient @Nullable Color typingTextColor;
    private transient @Nullable Color typingBackgroundColor;
    private @Nullable String typingFontFamily;
    private volatile double typingFontSize;
    private volatile int dragAnchor = -1;
    private final AtomicLong documentVersion = new AtomicLong();
    private final AtomicBoolean caretVisible = new AtomicBoolean(true);
    private final Timer caretBlinkTimer;

    private int lastAnchor;
    private int lastCaret;
    private int lastSelectionStart;
    private int lastSelectionEnd;

    private final JToolBar toolbar;
    private final AtomicBoolean synchronizingToolbar = new AtomicBoolean(false);
    private final AtomicBoolean applyingToolbarLocation = new AtomicBoolean(false);
    private final JComboBox<String> fontList;
    private final JComboBox<Float> sizeList;
    private final JComboBox<Color> textColorList;
    private final JComboBox<Color> backgroundColorList;
    private final JButton undoButton;
    private final JButton redoButton;
    private final JToggleButton boldButton;
    private final JToggleButton italicButton;
    private final JToggleButton underlineButton;
    private final JToggleButton strikeButton;
    private final JButton increaseIndentButton;
    private final JButton decreaseIndentButton;
    private @Nullable JDialog toolbarFloatingDialog;
    private @Nullable Container toolbarApplicationParent;
    private DetachableNode.Location toolbarLocation = DetachableNode.Location.EMBEDDED;

    /**
     * Creates an empty editor pane.
     */
    public TextEditorPane() {
        this(null);
    }

    /**
     * Creates an editor pane with initial text.
     *
     * @param text initial text
     */
    public TextEditorPane(@Nullable CharSequence text) {
        super(text);

        getTextComponent().setFocusable(true);
        getTextComponent().setFocusTraversalKeysEnabled(false);
        caretBlinkTimer = new Timer(CARET_BLINK_DELAY_MS, e -> onCaretBlinkTick());
        caretBlinkTimer.setRepeats(true);
        caretBlinkTimer.setInitialDelay(CARET_BLINK_DELAY_MS);

        toolbar = new JToolBar();
        toolbar.setFloatable(true);
        toolbar.setFocusable(false);
        toolbar.setRequestFocusEnabled(false);
        toolbar.addHierarchyListener(this::onToolbarHierarchyChanged);

        JButton cutButton = editButton("✂", this::cut);
        JButton copyButton = editButton("⧉", this::copy);
        JButton pasteButton = editButton("\uD83D\uDCCB", this::paste);
        undoButton = editButton("⟲", this::undo);
        redoButton = editButton("⟳", this::redo);
        boldButton = fontStyleButton("B", DEFAULT_FONT.withBold(true), this::markBold);
        italicButton = fontStyleButton("I", DEFAULT_FONT.withItalic(true), this::markItalic);
        underlineButton = fontStyleButton("U", DEFAULT_FONT.withUnderline(true), this::markUnderline);
        strikeButton = fontStyleButton("S", DEFAULT_FONT.withStrikeThrough(true), this::markStrikeThrough);
        increaseIndentButton = editButton("⇥", this::increaseIndentation);
        decreaseIndentButton = editButton("⇤", this::decreaseIndentation);
        fontList = new JComboBox<>(FONT_UTIL.getFamilies(FontUtil.FontTypes.ALL).toArray(String[]::new));
        sizeList = new JComboBox<>(DEFAULT_FONT_SIZES);
        textColorList = new JComboBox<>(DEFAULT_TEXT_COLORS);
        backgroundColorList = new JComboBox<>(DEFAULT_BACKGROUND_COLORS);
        textColorList.setRenderer(createColorRenderer());
        backgroundColorList.setRenderer(createColorRenderer());
        configureToolbarControl(cutButton);
        configureToolbarControl(copyButton);
        configureToolbarControl(pasteButton);
        configureToolbarControl(undoButton);
        configureToolbarControl(redoButton);
        configureToolbarControl(boldButton);
        configureToolbarControl(italicButton);
        configureToolbarControl(underlineButton);
        configureToolbarControl(strikeButton);
        configureToolbarControl(increaseIndentButton);
        configureToolbarControl(decreaseIndentButton);
        configureToolbarControl(fontList);
        configureToolbarControl(sizeList);
        configureToolbarControl(textColorList);
        configureToolbarControl(backgroundColorList);

        toolbar.add(cutButton);
        toolbar.add(copyButton);
        toolbar.add(pasteButton);
        toolbar.add(Box.createHorizontalStrut(4));
        toolbar.add(undoButton);
        toolbar.add(redoButton);
        toolbar.add(Box.createHorizontalStrut(8));
        toolbar.add(fontList);
        toolbar.add(sizeList);
        toolbar.add(boldButton);
        toolbar.add(italicButton);
        toolbar.add(underlineButton);
        toolbar.add(strikeButton);
        toolbar.add(increaseIndentButton);
        toolbar.add(decreaseIndentButton);
        toolbar.add(Box.createHorizontalStrut(4));
        toolbar.add(textColorList);
        toolbar.add(backgroundColorList);
        toolbar.add(Box.createHorizontalGlue());

        installInteractionHandlers();
        installToolbarHandlers();
        syncToolbar();
        applyToolbarLocation();
        syncTypingStylesFromCaret();
    }

    /**
     * Retrieves the current location of the toolbar.
     *
     * @return the location of the toolbar as a DetachableNode.Location object
     */
    public DetachableNode.Location getToolbarLocation() {
        return toolbarLocation;
    }

    /**
     * Sets the location of the toolbar to the specified value. The method updates
     * the toolbar position and triggers necessary actions such as applying the new
     * location and notifying listeners of the change in property.
     *
     * @param value the new location for the toolbar. It must be an instance of
     *              {@code DetachableNode.Location}.
     */
    public void setToolbarLocation(DetachableNode.Location value) {
        if (toolbarLocation == value) {
            return;
        }
        DetachableNode.Location old = toolbarLocation;
        toolbarLocation = value;
        applyToolbarLocation();
        firePropertyChange("toolbarLocation", old, value);
    }

    /**
     * Retrieves the parent container for the toolbar application, if available.
     *
     * @return the parent container for the toolbar application, or null if no parent container is set.
     */
    public @Nullable Container getToolbarApplicationParent() {
        return toolbarApplicationParent;
    }

    /**
     * Sets the parent container for the toolbar application.
     *
     * @param value the container to set as the toolbar application parent.
     *              Can be null to remove the current parent.
     */
    public void setToolbarApplicationParent(@Nullable Container value) {
        if (toolbarApplicationParent == value) {
            return;
        }
        toolbarApplicationParent = value;
        if (toolbarLocation == DetachableNode.Location.APPLICATION) {
            applyToolbarLocation();
        }
    }

    /**
     * Returns the current document text.
     *
     * @return current document text
     */
    public RichText getDocumentText() {
        return model.getText();
    }

    /**
     * Returns current document version.
     *
     * @return document version, incremented on each document mutation
     */
    public long getDocumentVersion() {
        return documentVersion.get();
    }

    @Override
    public boolean isEditable() {
        return editable;
    }

    /**
     * Enables or disables editing.
     *
     * @param value true to enable editing
     */
    public void setEditable(boolean value) {
        if (editable == value) {
            return;
        }

        boolean old = editable;
        editable = value;
        getTextComponent().setFocusable(value);
        if (value) {
            caretVisible.set(true);
            restartCaretBlink();
        } else {
            stopCaretBlink();
        }
        firePropertyChange("editable", old, value);
        repaint();
    }

    @Override
    public void setVisible(boolean value) {
        boolean oldVisible = isVisible();
        if (oldVisible == value) {
            super.setVisible(value);
            return;
        }

        super.setVisible(value);
        if (value && editable) {
            caretVisible.set(true);
            restartCaretBlink();
        } else if (!value) {
            stopCaretBlink();
        }
    }

    @Override
    public boolean isEnterKeyInsertsNewline() {
        return enterKeyInsertsNewline;
    }

    @Override
    public void setEnterKeyInsertsNewline(boolean value) {
        enterKeyInsertsNewline = value;
    }

    /**
     * Returns current selection start.
     *
     * @return selection start
     */
    public int getSelectionStart() {
        return model.getSelection().start();
    }

    /**
     * Returns current selection end.
     *
     * @return selection end
     */
    public int getSelectionEnd() {
        return model.getSelection().end();
    }

    /**
     * Returns current anchor position.
     *
     * @return anchor position
     */
    public int getAnchorPosition() {
        return model.getAnchor();
    }

    /**
     * Returns whether edits can be undone.
     *
     * @return true if undo is possible
     */
    public boolean canUndo() {
        return model.canUndo();
    }

    /**
     * Returns whether edits can be redone.
     *
     * @return true if redo is possible
     */
    public boolean canRedo() {
        return model.canRedo();
    }

    /**
     * Undo last edit.
     */
    public void undo() {
        if (model.undo()) {
            onModelChanged();
        }
    }

    /**
     * Redo last undone edit.
     */
    public void redo() {
        if (model.redo()) {
            onModelChanged();
        }
    }

    /**
     * Replaces text in a range.
     *
     * @param start start offset (inclusive)
     * @param end end offset (exclusive)
     * @param replacement replacement text
     */
    public void replaceText(int start, int end, @Nullable CharSequence replacement) {
        if (model.replaceText(start, end, replacement)) {
            onModelChanged();
        } else {
            onSelectionChanged(false);
        }
    }

    /**
     * Replaces the current selection with text.
     *
     * @param value replacement text or {@code null}
     */
    public void replaceSelection(@Nullable CharSequence value) {
        RichText replacement = toRichTextWithTypingStyles(value);
        if (model.replaceSelection(replacement)) {
            onModelChanged();
        } else {
            onSelectionChanged(false);
        }
    }

    /**
     * Marks the current selection as bold.
     *
     * @param value true to apply bold, false to remove
     */
    public void markBold(boolean value) {
        if (model.markBold(value)) {
            onModelChanged();
        }
        if (model.getSelection().length() == 0) {
            typingBold = value;
        }
    }

    /**
     * Increases the indentation level within the internal model by a predefined value.
     */
    public void increaseIndentation() {
        if (model.adjustIndentation(40.0)) {
            onModelChanged();
        }
    }

    /**
     * Decreases the indentation level of the model by a fixed amount.
     */
    public void decreaseIndentation() {
        if (model.adjustIndentation(-40.0)) {
            onModelChanged();
        }
    }

    /**
     * Toggles bold style.
     */
    public void markBold() {
        markBold(model.getSelection().length() == 0 ? !typingBold : !model.isSelectionStyled(Style.BOLD));
    }

    /**
     * Marks the current selection as italic.
     *
     * @param value true to apply italic, false to remove
     */
    public void markItalic(boolean value) {
        if (model.markItalic(value)) {
            onModelChanged();
        }
        if (model.getSelection().length() == 0) {
            typingItalic = value;
        }
    }

    /**
     * Toggles italic style.
     */
    public void markItalic() {
        markItalic(model.getSelection().length() == 0 ? !typingItalic : !model.isSelectionStyled(Style.ITALIC));
    }

    /**
     * Marks the current selection as underlined.
     *
     * @param value true to apply underline, false to remove
     */
    public void markUnderline(boolean value) {
        if (model.markUnderline(value)) {
            onModelChanged();
        }
        if (model.getSelection().length() == 0) {
            typingUnderline = value;
        }
    }

    /**
     * Toggles underline style.
     */
    public void markUnderline() {
        markUnderline(model.getSelection().length() == 0 ? !typingUnderline : !model.isSelectionStyled(Style.UNDERLINE));
    }

    /**
     * Marks the current selection as strike-through.
     *
     * @param value true to apply strike-through, false to remove
     */
    public void markStrikeThrough(boolean value) {
        if (model.markStrikeThrough(value)) {
            onModelChanged();
        }
        if (model.getSelection().length() == 0) {
            typingStrikeThrough = value;
        }
    }

    /**
     * Toggles strike-through style.
     */
    public void markStrikeThrough() {
        markStrikeThrough(model.getSelection().length() == 0 ? !typingStrikeThrough : !model.isSelectionStyled(Style.LINE_THROUGH));
    }

    /**
     * Returns whether bold is active at current caret/selection.
     *
     * @return true if bold is active
     */
    public boolean isBold() {
        return model.getSelection().length() == 0 ? typingBold : model.isSelectionStyled(Style.BOLD);
    }

    /**
     * Returns whether italic is active at current caret/selection.
     *
     * @return true if italic is active
     */
    public boolean isItalic() {
        return model.getSelection().length() == 0 ? typingItalic : model.isSelectionStyled(Style.ITALIC);
    }

    /**
     * Returns whether underline is active at current caret/selection.
     *
     * @return true if underline is active
     */
    public boolean isUnderline() {
        return model.getSelection().length() == 0 ? typingUnderline : model.isSelectionStyled(Style.UNDERLINE);
    }

    /**
     * Returns whether strike-through is active at current caret/selection.
     *
     * @return true if strike-through is active
     */
    public boolean isStrikeThrough() {
        return model.getSelection().length() == 0 ? typingStrikeThrough : model.isSelectionStyled(Style.LINE_THROUGH);
    }

    /**
     * Returns current typing text color.
     *
     * @return text color
     */
    public @Nullable Color getTextColor() {
        if (model.getSelection().length() > 0) {
            RichTextEditorModel.CaretProperties properties = model.resolveCaretProperties(getTextFont());
            if (properties != null) {
                return properties.textColor();
            }
        }
        return typingTextColor;
    }

    /**
     * Sets text color for selection or typing style.
     *
     * @param value text color
     */
    public void setTextColor(@Nullable Color value) {
        if (value == null) {
            return;
        }
        if (model.getSelection().length() == 0) {
            typingTextColor = value;
            return;
        }
        if (model.applyAttributeToSelection(Style.COLOR, value)) {
            onModelChanged();
        }
    }

    /**
     * Returns current typing background color.
     *
     * @return background color
     */
    public @Nullable Color getBackgroundColor() {
        if (model.getSelection().length() > 0) {
            RichTextEditorModel.CaretProperties properties = model.resolveCaretProperties(getTextFont());
            if (properties != null) {
                return properties.backgroundColor();
            }
        }
        return typingBackgroundColor;
    }

    /**
     * Sets background color for selection or typing style.
     *
     * @param value background color
     */
    public void setBackgroundColor(@Nullable Color value) {
        if (value == null) {
            return;
        }
        if (model.getSelection().length() == 0) {
            typingBackgroundColor = value;
            return;
        }
        if (model.applyAttributeToSelection(Style.BACKGROUND_COLOR, value)) {
            onModelChanged();
        }
    }

    /**
     * Returns current typing font family.
     *
     * @return font family
     */
    public @Nullable String getFontFamily() {
        if (model.getSelection().length() > 0) {
            RichTextEditorModel.CaretProperties properties = model.resolveCaretProperties(getTextFont());
            if (properties != null) {
                return properties.fontFamily();
            }
        }
        return typingFontFamily;
    }

    /**
     * Sets font family for selection or typing style.
     *
     * @param value font family
     */
    public void setFontFamily(@Nullable String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        if (model.getSelection().length() == 0) {
            typingFontFamily = value;
            return;
        }
        if (model.applyAttributeToSelection(Style.FONT_FAMILIES, List.of(value))) {
            onModelChanged();
        }
    }

    /**
     * Returns current typing font size.
     *
     * @return font size in points
     */
    public double getFontSize() {
        if (model.getSelection().length() > 0) {
            RichTextEditorModel.CaretProperties properties = model.resolveCaretProperties(getTextFont());
            if (properties != null) {
                return properties.fontSize();
            }
        }
        return typingFontSize;
    }

    /**
     * Sets font size for selection or typing style.
     *
     * @param value font size in points
     */
    public void setFontSize(double value) {
        if (!Double.isFinite(value) || value <= 0.0) {
            return;
        }
        if (model.getSelection().length() == 0) {
            typingFontSize = value;
            return;
        }
        if (model.applyAttributeToSelection(Style.FONT_SIZE, (float) value)) {
            onModelChanged();
        }
    }

    /**
     * Returns caret position.
     *
     * @return caret position
     */
    public int getCaretPosition() {
        return model.getCaretPosition();
    }

    /**
     * Sets caret position.
     *
     * @param position caret position
     */
    public void setCaretPosition(int position) {
        model.positionCaret(position);
        onSelectionChanged(false);
    }

    /**
     * Selects the text range {@code [start, end)}.
     *
     * @param start selection start
     * @param end selection end
     */
    public void selectRange(int start, int end) {
        model.selectRange(start, end);
        onSelectionChanged(true);
    }

    /**
     * Selects all text.
     */
    public void selectAll() {
        model.selectAll();
        onSelectionChanged(true);
    }

    /**
     * Returns selected text as {@link RichText}.
     *
     * @return selected text
     */
    public RichText getSelectedText() {
        return model.getSelectedText();
    }

    /**
     * Copies selected plain text to the clipboard.
     */
    public void copy() {
        RichText selected = model.getSelectedText();
        if (selected.isEmpty()) {
            return;
        }
        AwtUtil.copyToClipboard(selected);
    }

    /**
     * Cuts selected text to clipboard.
     */
    public void cut() {
        if (!editable) {
            return;
        }
        if (model.getSelection().length() == 0) {
            return;
        }
        copy();
        replaceSelection("");
    }

    /**
     * Pastes plain text from clipboard.
     */
    public void paste() {
        if (!editable) {
            return;
        }
        AwtUtil.getTextFromClipboard().ifPresent(this::replaceSelection);
    }

    /**
     * Deletes selection or previous character.
     *
     * @return true if text was deleted
     */
    public boolean deletePreviousChar() {
        if (model.deletePreviousChar()) {
            onModelChanged();
            return true;
        }
        return false;
    }

    /**
     * Deletes selection or next character.
     *
     * @return true if text was deleted
     */
    public boolean deleteNextChar() {
        if (model.deleteNextChar()) {
            onModelChanged();
            return true;
        }
        return false;
    }

    @Override
    protected void onModelChanged() {
        super.onModelChanged();

        long oldVersion = documentVersion.getAndIncrement();
        firePropertyChange("documentVersion", oldVersion, oldVersion + 1L);
        firePropertyChange("text", null, model.getText());
        onSelectionChanged(true);
    }

    @Override
    protected void onTextAreaColorsChanged() {
        syncTypingStylesFromCaret();
    }

    @Override
    protected void paintOverlay(Graphics2D g2, RenderLayout layout) {
        List<VisualLine> lines = layout.visualLines();
        if (lines.isEmpty()) {
            return;
        }

        var selection = model.getSelection();
        layout.setTableSelection(selection.start(), selection.end());
        if (selection.length() > 0) {
            g2.setColor(SELECTION_COLOR);
            for (VisualLine line : lines) {
                if (!layout.intersectsTable(line.start(), line.end())) {
                    int from = Math.max(selection.start(), line.start());
                    int to = Math.min(selection.end(), line.end());
                    if (from < to) {
                        double x1 = RichTextVisualLayoutHelper.xForIndex(line, from);
                        double x2 = RichTextVisualLayoutHelper.xForIndex(line, to);
                        double left = Math.min(x1, x2);
                        double width = Math.max(1.0, Math.abs(x2 - x1));
                        int y = (int) Math.floor(line.top());
                        int h = Math.max(1, (int) Math.ceil(line.height()));
                        g2.fillRect((int) Math.floor(left), y, (int) Math.ceil(width), h);
                    }
                }
            }
        }

        if (shouldPaintCaret() && isCaretVisible()) {
            int caret = model.getCaretPosition();
            TablePlacement table = layout.tableAtSourcePosition(caret);
            if (table != null) {
                layout.setTableCaret(caret);
                return;
            }
            layout.setTableCaret(-1);
            int lineIndex = RichTextVisualLayoutHelper.lineIndexForCaret(lines, caret);
            if (lineIndex >= 0 && lineIndex < lines.size()) {
                VisualLine line = lines.get(lineIndex);
                int x = MathUtil.roundToInt(RichTextVisualLayoutHelper.xForIndex(line, caret));
                int y1 = (int) Math.floor(line.top());
                int y2 = (int) Math.ceil(line.top() + line.height());
                g2.setColor(getForeground());
                g2.drawLine(x, y1, x, y2);
            }
        } else {
            layout.setTableCaret(-1);
        }
    }

    private boolean isCaretVisible() {
        return caretVisible.get();
    }

    private void installInteractionHandlers() {
        getTextComponent().addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                restartCaretBlink();
            }

            @Override
            public void focusLost(FocusEvent e) {
                stopCaretBlink();
            }
        });

        getTextComponent().addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                processMousePressed(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                processMouseReleased(e);
            }
        });

        getTextComponent().addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseDragged(MouseEvent e) {
                processMouseDragged(e);
            }
        });

        getTextComponent().addKeyListener(new KeyAdapter() {
            @Override
            public void keyTyped(KeyEvent e) {
                handleKeyTyped(e);
            }

            @Override
            public void keyPressed(KeyEvent e) {
                handleKeyPressed(e);
            }
        });
    }

    private void processMousePressed(MouseEvent event) {
        if (!SwingUtilities.isLeftMouseButton(event)) {
            return;
        }

        getTextComponent().requestFocusInWindow();

        int index = pointToIndex(event.getPoint());
        if (event.getClickCount() >= 3) {
            selectLineAt(index);
            dragAnchor = model.getAnchor();
            onSelectionChanged(true);
            return;
        }

        if (event.isShiftDown()) {
            model.selectRange(model.getAnchor(), index);
        } else {
            model.selectRange(index, index);
        }

        if (event.getClickCount() >= 2) {
            selectWordAt(index);
        }

        dragAnchor = model.getAnchor();
        onSelectionChanged(true);
    }

    private void processMouseReleased(MouseEvent event) {
        if (!SwingUtilities.isLeftMouseButton(event)) {
            return;
        }
        dragAnchor = -1;
    }

    private void processMouseDragged(MouseEvent event) {
        if ((event.getModifiersEx() & InputEvent.BUTTON1_DOWN_MASK) == 0) {
            return;
        }
        int anchor = dragAnchor >= 0 ? dragAnchor : model.getAnchor();
        int index = pointToIndex(event.getPoint());
        model.selectRange(anchor, index);
        onSelectionChanged(false);
    }

    private void selectWordAt(int position) {
        var range = model.wordSelectionRangeAt(position);
        model.selectRange(range.start(), range.end());
        model.resetPreferredCaretX();
    }

    private void selectLineAt(int position) {
        var range = model.lineRangeAt(position);
        model.selectRange(range.start(), range.end());
        model.resetPreferredCaretX();
    }

    private int pointToIndex(Point point) {
        return indexForPoint(point);
    }

    private void handleKeyTyped(KeyEvent event) {
        if (event.isConsumed()) {
            return;
        }
        if (!editable) {
            return;
        }
        if (isShortcutDown(event) || event.isAltDown()) {
            return;
        }

        char c = event.getKeyChar();
        if (c == KeyEvent.CHAR_UNDEFINED || c == '\b' || c == 0x7f) {
            return;
        }

        if (c >= 0x20 || c == '\t') {
            replaceSelection(String.valueOf(c));
            event.consume();
        }
    }

    private void handleKeyPressed(KeyEvent event) {
        handleKeyPressed(event, Platform.currentPlatform());
    }

    /**
     * Handles a key press using the bindings of the supplied platform.
     *
     * <p>The platform argument keeps the binding rules independently testable. Production event handling always
     * supplies the platform on which the application is running.
     */
    void handleKeyPressed(KeyEvent event, Platform platform) {
        if (handleStandardShortcut(event, platform) || handleNavigationKey(event, platform)) {
            return;
        }

        switch (event.getKeyCode()) {
            case KeyEvent.VK_BACK_SPACE -> {
                if (editable) {
                    deletePreviousChar();
                }
                event.consume();
            }
            case KeyEvent.VK_DELETE -> {
                if (editable) {
                    deleteNextChar();
                }
                event.consume();
            }
            case KeyEvent.VK_ENTER -> {
                if (editable && enterKeyInsertsNewline) {
                    replaceSelection("\n");
                    event.consume();
                }
            }
            default -> {
                // no-op
            }
        }
    }

    private boolean handleStandardShortcut(KeyEvent event, Platform platform) {
        if (!isPrimaryShortcutDown(event, platform)) {
            return false;
        }

        switch (event.getKeyCode()) {
            case KeyEvent.VK_C -> copy();
            case KeyEvent.VK_X -> cut();
            case KeyEvent.VK_V -> paste();
            case KeyEvent.VK_A -> selectAll();
            case KeyEvent.VK_B -> markBold();
            case KeyEvent.VK_I -> markItalic();
            case KeyEvent.VK_U -> markUnderline();
            case KeyEvent.VK_Z -> {
                if (event.isShiftDown() && platform != Platform.WINDOWS) {
                    redo();
                } else if (!event.isShiftDown()) {
                    undo();
                } else {
                    return false;
                }
            }
            case KeyEvent.VK_Y -> {
                if (platform != Platform.WINDOWS) {
                    return false;
                }
                redo();
            }
            default -> {
                return false;
            }
        }

        event.consume();
        return true;
    }

    private boolean handleNavigationKey(KeyEvent event, Platform platform) {
        int keyCode = normalizeNavigationKey(event.getKeyCode());
        boolean shift = event.isShiftDown();

        if (platform == Platform.MACOS) {
            if (event.isMetaDown() && !event.isAltDown()) {
                switch (keyCode) {
                    case KeyEvent.VK_LEFT -> moveCaretLineBoundary(false, shift);
                    case KeyEvent.VK_RIGHT -> moveCaretLineBoundary(true, shift);
                    case KeyEvent.VK_UP, KeyEvent.VK_HOME -> moveCaretDocumentBoundary(false, shift);
                    case KeyEvent.VK_DOWN, KeyEvent.VK_END -> moveCaretDocumentBoundary(true, shift);
                    default -> {
                        return false;
                    }
                }
                event.consume();
                return true;
            }
            if (event.isAltDown() && !event.isMetaDown() && !event.isControlDown()) {
                switch (keyCode) {
                    case KeyEvent.VK_LEFT -> moveCaretWord(false, shift, true);
                    case KeyEvent.VK_RIGHT -> moveCaretWord(true, shift, true);
                    case KeyEvent.VK_UP -> moveCaretParagraph(false, shift, platform);
                    case KeyEvent.VK_DOWN -> moveCaretParagraph(true, shift, platform);
                    default -> {
                        return false;
                    }
                }
                event.consume();
                return true;
            }
        } else if (event.isControlDown() && !event.isAltDown()) {
            switch (keyCode) {
                case KeyEvent.VK_LEFT -> moveCaretWord(false, shift, false);
                case KeyEvent.VK_RIGHT -> moveCaretWord(true, shift, platform == Platform.LINUX);
                case KeyEvent.VK_UP -> moveCaretParagraph(false, shift, platform);
                case KeyEvent.VK_DOWN -> moveCaretParagraph(true, shift, platform);
                case KeyEvent.VK_HOME -> moveCaretDocumentBoundary(false, shift);
                case KeyEvent.VK_END -> moveCaretDocumentBoundary(true, shift);
                default -> {
                    return false;
                }
            }
            event.consume();
            return true;
        }

        if (event.isControlDown() || event.isAltDown() || event.isMetaDown()) {
            return false;
        }

        switch (keyCode) {
            case KeyEvent.VK_LEFT -> moveCaretCharacter(false, shift);
            case KeyEvent.VK_RIGHT -> moveCaretCharacter(true, shift);
            case KeyEvent.VK_UP -> moveCaretVertical(-1, shift);
            case KeyEvent.VK_DOWN -> moveCaretVertical(1, shift);
            case KeyEvent.VK_PAGE_UP -> moveCaretPage(-1, shift);
            case KeyEvent.VK_PAGE_DOWN -> moveCaretPage(1, shift);
            case KeyEvent.VK_HOME -> moveCaretLineBoundary(false, shift);
            case KeyEvent.VK_END -> moveCaretLineBoundary(true, shift);
            default -> {
                return false;
            }
        }
        event.consume();
        return true;
    }

    private static boolean isPrimaryShortcutDown(KeyEvent event, Platform platform) {
        return !event.isAltDown() && (platform == Platform.MACOS ? event.isMetaDown() : event.isControlDown());
    }

    private static boolean isShortcutDown(KeyEvent event) {
        return event.isControlDown() || event.isMetaDown();
    }

    private static int normalizeNavigationKey(int keyCode) {
        return switch (keyCode) {
            case KeyEvent.VK_KP_LEFT -> KeyEvent.VK_LEFT;
            case KeyEvent.VK_KP_RIGHT -> KeyEvent.VK_RIGHT;
            case KeyEvent.VK_KP_UP -> KeyEvent.VK_UP;
            case KeyEvent.VK_KP_DOWN -> KeyEvent.VK_DOWN;
            default -> keyCode;
        };
    }

    private void moveCaretCharacter(boolean forward, boolean extendSelection) {
        if (model.moveHorizontal(forward ? 1 : -1, extendSelection, false)) {
            onSelectionChanged(false);
        }
    }

    private void moveCaretWord(boolean forward, boolean extendSelection, boolean toWordEnd) {
        int caret = model.getCaretPosition();
        int target = forward
                ? (toWordEnd ? model.nextWordEnd(caret) : model.nextWordStart(caret))
                : model.previousWordStart(caret);
        if (extendSelection) {
            model.selectPositionCaret(target);
        } else {
            model.positionCaret(target);
        }
        model.resetPreferredCaretX();
        onSelectionChanged(false);
    }

    private void moveCaretDocumentBoundary(boolean toEnd, boolean extendSelection) {
        if (extendSelection) {
            model.selectPositionCaret(toEnd ? model.length() : 0);
        } else {
            model.positionCaret(toEnd ? model.length() : 0);
        }
        model.resetPreferredCaretX();
        onSelectionChanged(false);
    }

    private void moveCaretParagraph(boolean forward, boolean extendSelection, Platform platform) {
        RichText text = model.getText();
        int caret = model.getCaretPosition();
        int target = caret;

        if (forward) {
            boolean startedAtParagraphEnd = caret < text.length() && text.charAt(caret) == '\n';
            if (startedAtParagraphEnd) {
                target++;
            }
            if (!(platform == Platform.WINDOWS && startedAtParagraphEnd)) {
                while (target < text.length() && text.charAt(target) != '\n') {
                    target++;
                }
                if (platform == Platform.WINDOWS && target < text.length()) {
                    target++;
                }
            }
        } else if (caret > 0) {
            if (text.charAt(caret - 1) == '\n') {
                target--;
            }
            while (target > 0 && text.charAt(target - 1) != '\n') {
                target--;
            }
        }

        if (target != caret) {
            if (extendSelection) {
                model.selectPositionCaret(target);
            } else {
                model.positionCaret(target);
            }
            model.resetPreferredCaretX();
            onSelectionChanged(false);
        }
    }

    private void moveCaretVertical(int deltaLines, boolean extendSelection) {
        List<VisualLine> lines = getRenderLayout().visualLines();
        if (model.moveLine(lines, deltaLines, extendSelection)) {
            onSelectionChanged(false);
        }
    }

    private void moveCaretPage(int deltaPages, boolean extendSelection) {
        List<VisualLine> lines = getRenderLayout().visualLines();
        if (model.movePage(lines, deltaPages, extendSelection)) {
            onSelectionChanged(false);
        }
    }

    private void moveCaretLineBoundary(boolean toEnd, boolean extendSelection) {
        List<VisualLine> lines = getRenderLayout().visualLines();
        if (model.moveLineBoundary(lines, toEnd, extendSelection)) {
            onSelectionChanged(false);
        }
    }

    private void onSelectionChanged(boolean resetPreferredX) {
        if (resetPreferredX) {
            model.resetPreferredCaretX();
        }

        var selection = model.getSelection();
        if (selection.length() == 0) {
            syncTypingStylesFromCaret();
        }

        int anchor = model.getAnchor();
        int caret = model.getCaretPosition();
        int selectionStart = selection.start();
        int selectionEnd = selection.end();

        if (anchor != lastAnchor) {
            firePropertyChange("anchor", lastAnchor, anchor);
            lastAnchor = anchor;
        }
        if (caret != lastCaret) {
            firePropertyChange("caretPosition", lastCaret, caret);
            lastCaret = caret;
        }
        if (selectionStart != lastSelectionStart) {
            firePropertyChange("selectionStart", lastSelectionStart, selectionStart);
            lastSelectionStart = selectionStart;
        }
        if (selectionEnd != lastSelectionEnd) {
            firePropertyChange("selectionEnd", lastSelectionEnd, selectionEnd);
            lastSelectionEnd = selectionEnd;
        }

        ensureCaretVisible();
        restartCaretBlink();
        getTextComponent().repaint();
    }

    private void ensureCaretVisible() {
        RenderLayout layout = getRenderLayout();
        TablePlacement table = layout.tableAtSourcePosition(model.getCaretPosition());
        if (table != null) {
            RichTextTableHelper.caretForSourcePosition(table.layout(), model.getCaretPosition(), AwtFontUtil.getInstance())
                    .ifPresent(caret -> {
                        double scale = getDisplayScale();
                        getTextComponent().scrollRectToVisible(new Rectangle(
                                (int) Math.floor((table.x() + caret.x()) * scale),
                                (int) Math.floor((table.y() + caret.y()) * scale),
                                2,
                                Math.max(1, (int) Math.ceil(caret.height() * scale))
                        ));
                    });
            return;
        }
        List<VisualLine> lines = layout.visualLines();
        if (lines.isEmpty()) {
            return;
        }

        int caret = model.getCaretPosition();
        int lineIndex = RichTextVisualLayoutHelper.lineIndexForCaret(lines, caret);
        if (lineIndex < 0 || lineIndex >= lines.size()) {
            return;
        }

        VisualLine line = lines.get(lineIndex);
        double scale = getDisplayScale();
        int x = (int) Math.floor(RichTextVisualLayoutHelper.xForIndex(line, caret) * scale);
        int y = (int) Math.floor(line.top() * scale);
        int h = Math.max(1, (int) Math.ceil(line.height() * scale));
        getTextComponent().scrollRectToVisible(new Rectangle(x, y, 2, h));
    }

    private RichText toRichTextWithTypingStyles(@Nullable CharSequence text) {
        return RichTextEditorModel.toRichText(
                text,
                typingBold,
                typingItalic,
                typingUnderline,
                typingStrikeThrough,
                typingTextColor,
                typingBackgroundColor,
                typingFontFamily,
                typingFontSize
        );
    }

    private void syncTypingStylesFromCaret() {
        RichTextEditorModel.CaretProperties properties = model.resolveCaretProperties(getTextFont());
        if (properties == null) {
            typingBold = false;
            typingItalic = false;
            typingUnderline = false;
            typingStrikeThrough = false;
            typingTextColor = getTextFont().getColor();
            typingBackgroundColor = getTextFont().getBackgroundColor();
            typingFontFamily = getTextFont().getFamily();
            typingFontSize = getTextFont().getSizeInPoints();
            return;
        }
        typingBold = properties.bold();
        typingItalic = properties.italic();
        typingUnderline = properties.underline();
        typingStrikeThrough = properties.strikeThrough();
        typingTextColor = properties.textColor();
        typingBackgroundColor = properties.backgroundColor();
        typingFontFamily = properties.fontFamily();
        typingFontSize = properties.fontSize();
    }

    private boolean shouldPaintCaret() {
        return editable
                && (getTextComponent().isFocusOwner()
                || (toolbarLocation == DetachableNode.Location.FLOATING && isVisible()));
    }

    private void restartCaretBlink() {
        if (!shouldPaintCaret()) {
            return;
        }
        caretVisible.set(true);
        caretBlinkTimer.restart();
    }

    private void stopCaretBlink() {
        caretBlinkTimer.stop();
        caretVisible.set(false);
        getTextComponent().repaint();
    }

    private void onCaretBlinkTick() {
        if (shouldPaintCaret()) {
            LangUtil.getAndnegate(caretVisible);
            getTextComponent().repaint();
        } else {
            caretBlinkTimer.stop();
            caretVisible.set(false);
        }
    }

    private void installToolbarHandlers() {
        PropertyChangeListener syncOnEditorChange = evt -> syncToolbar();
        addPropertyChangeListener("documentVersion", syncOnEditorChange);
        addPropertyChangeListener("caretPosition", syncOnEditorChange);
        addPropertyChangeListener("selectionStart", syncOnEditorChange);
        addPropertyChangeListener("selectionEnd", syncOnEditorChange);

        fontList.addActionListener(e -> {
            if (synchronizingToolbar.get()) {
                return;
            }
            setFontFamily((String) fontList.getSelectedItem());
            focusTextComponent();
            syncToolbar();
        });
        sizeList.addActionListener(e -> {
            if (synchronizingToolbar.get()) {
                return;
            }
            Float size = (Float) sizeList.getSelectedItem();
            if (size != null) {
                setFontSize(size);
            }
            focusTextComponent();
            syncToolbar();
        });
        textColorList.addActionListener(e -> {
            if (synchronizingToolbar.get()) {
                return;
            }
            setTextColor((Color) textColorList.getSelectedItem());
            focusTextComponent();
            syncToolbar();
        });
        backgroundColorList.addActionListener(e -> {
            if (synchronizingToolbar.get()) {
                return;
            }
            setBackgroundColor((Color) backgroundColorList.getSelectedItem());
            focusTextComponent();
            syncToolbar();
        });
    }

    private void focusTextComponent() {
        getTextComponent().requestFocusInWindow();
    }

    private void syncToolbar() {
        synchronizingToolbar.set(true);
        try {
            boldButton.setSelected(isBold());
            italicButton.setSelected(isItalic());
            underlineButton.setSelected(isUnderline());
            strikeButton.setSelected(isStrikeThrough());
            undoButton.setEnabled(canUndo());
            redoButton.setEnabled(canRedo());
            fontList.setSelectedItem(getFontFamily());
            float editorFontSize = (float) getFontSize();
            ensureSortedFontSizeEntry(sizeList, editorFontSize);
            sizeList.setSelectedItem(editorFontSize);
            textColorList.setSelectedItem(getTextColor());
            backgroundColorList.setSelectedItem(getBackgroundColor());
        } finally {
            synchronizingToolbar.set(false);
        }
    }

    private void onToolbarHierarchyChanged(HierarchyEvent event) {
        long flags = event.getChangeFlags();
        long relevantFlags = HierarchyEvent.PARENT_CHANGED | HierarchyEvent.SHOWING_CHANGED | HierarchyEvent.DISPLAYABILITY_CHANGED;
        if ((flags & relevantFlags) == 0) {
            return;
        }
        if (applyingToolbarLocation.get()) {
            return;
        }

        refreshToolbarLocationFromUi();
    }

    private void refreshToolbarLocationFromUi() {
        Container parent = toolbar.getParent();
        DetachableNode.Location newLocation = detectToolbarLocation(parent);

        if (toolbarLocation == DetachableNode.Location.APPLICATION && newLocation == DetachableNode.Location.FLOATING) {
            if (toolbarApplicationParent != null && SwingUtilities.isDescendingFrom(toolbar, toolbarApplicationParent)) {
                toolbarApplicationParent.remove(toolbar);
            }
            if (toolbarApplicationParent != null) {
                toolbarApplicationParent.invalidate();
                toolbarApplicationParent.revalidate();
                toolbarApplicationParent.repaint();

                Container applicationParentContainer = toolbarApplicationParent.getParent();
                if (applicationParentContainer != null) {
                    applicationParentContainer.invalidate();
                    applicationParentContainer.revalidate();
                    applicationParentContainer.repaint();
                }
                Window appWindow = SwingUtilities.getWindowAncestor(toolbarApplicationParent);
                if (appWindow != null) {
                    appWindow.invalidate();
                    appWindow.validate();
                    appWindow.repaint();
                }
            }
        }

        if (newLocation != toolbarLocation) {
            DetachableNode.Location old = toolbarLocation;
            toolbarLocation = newLocation;
            firePropertyChange("toolbarLocation", old, newLocation);
        }
    }

    private DetachableNode.Location detectToolbarLocation(@Nullable Container parent) {
        if (parent == null) {
            return DetachableNode.Location.HIDDEN;
        }
        Container embeddedParent = getColumnHeader();
        if (embeddedParent != null && (parent == embeddedParent || SwingUtilities.isDescendingFrom(parent, embeddedParent))) {
            return DetachableNode.Location.EMBEDDED;
        }
        if (toolbarApplicationParent != null && (parent == toolbarApplicationParent || SwingUtilities.isDescendingFrom(parent, toolbarApplicationParent))) {
            return DetachableNode.Location.APPLICATION;
        }
        if (!toolbar.isVisible()) {
            return DetachableNode.Location.HIDDEN;
        }
        return DetachableNode.Location.FLOATING;
    }

    private void applyToolbarLocation() {
        applyingToolbarLocation.set(true);
        try {
            Window oldFloatingHost = SwingUtilities.getWindowAncestor(toolbar);

            if (toolbarLocation == DetachableNode.Location.FLOATING) {
                Container currentParent = toolbar.getParent();
                if (currentParent != null) {
                    currentParent.remove(toolbar);
                }
                setColumnHeaderView(null);
                showToolbarFloatingWindow();
                hideNativeFloatingHost(oldFloatingHost);
                return;
            }

            hideToolbarFloatingWindow();

            Container currentParent = toolbar.getParent();
            if (currentParent != null) {
                currentParent.remove(toolbar);
            }

            if (toolbarLocation == DetachableNode.Location.EMBEDDED) {
                setColumnHeaderView(toolbar);
                toolbar.setVisible(true);
            } else if (toolbarLocation == DetachableNode.Location.APPLICATION && toolbarApplicationParent != null) {
                setColumnHeaderView(null);
                if (toolbarApplicationParent.getLayout() instanceof BorderLayout) {
                    toolbarApplicationParent.add(toolbar, BorderLayout.NORTH);
                } else {
                    toolbarApplicationParent.add(toolbar, 0);
                }
                toolbar.setVisible(true);
            } else {
                setColumnHeaderView(null);
                toolbar.setVisible(false);
            }

            if (toolbarApplicationParent != null) {
                toolbarApplicationParent.revalidate();
                toolbarApplicationParent.repaint();
            }
            hideNativeFloatingHost(oldFloatingHost);
            revalidate();
            repaint();
        } finally {
            applyingToolbarLocation.set(false);
            refreshToolbarLocationFromUi();
        }
    }

    private void showToolbarFloatingWindow() {
        if (toolbarFloatingDialog == null || !toolbarFloatingDialog.isDisplayable()) {
            toolbarFloatingDialog = new JDialog(SwingUtilities.getWindowAncestor(this));
            toolbarFloatingDialog.setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
            toolbarFloatingDialog.setAutoRequestFocus(false);
            toolbarFloatingDialog.setFocusableWindowState(false);
            toolbarFloatingDialog.getContentPane().setLayout(new java.awt.BorderLayout());
        }

        if (toolbar.getParent() != toolbarFloatingDialog.getContentPane()) {
            toolbarFloatingDialog.getContentPane().add(toolbar, java.awt.BorderLayout.NORTH);
        }
        toolbar.setVisible(true);
        toolbarFloatingDialog.pack();
        if (!toolbarFloatingDialog.isShowing()) {
            toolbarFloatingDialog.setLocationRelativeTo(this);
        }
        toolbarFloatingDialog.setVisible(true);
        focusTextComponent();
    }

    private void hideToolbarFloatingWindow() {
        if (toolbarFloatingDialog != null) {
            toolbarFloatingDialog.setVisible(false);
        }
    }

    private void hideNativeFloatingHost(@Nullable Window oldFloatingHost) {
        if (oldFloatingHost == null || oldFloatingHost == toolbarFloatingDialog) {
            return;
        }

        Window editorWindow = SwingUtilities.getWindowAncestor(this);
        if (oldFloatingHost == editorWindow) {
            return;
        }

        oldFloatingHost.setVisible(false);
        oldFloatingHost.dispose();
    }

    private static JButton editButton(String text, Runnable action) {
        JButton button = new JButton(text);
        button.setPreferredSize(SYMBOL_BUTTON_SIZE);
        button.setMinimumSize(SYMBOL_BUTTON_SIZE);
        button.setMaximumSize(SYMBOL_BUTTON_SIZE);
        button.setMargin(new Insets(0, 0, 0, 0));
        button.addActionListener(evt -> action.run());
        return button;
    }

    private static JToggleButton fontStyleButton(String text, com.dua3.utility.text.Font font, java.util.function.Consumer<Boolean> action) {
        JToggleButton button = new JToggleButton(text);
        button.setFont(FONT_UTIL.convert(font));
        button.setPreferredSize(SYMBOL_BUTTON_SIZE);
        button.setMinimumSize(SYMBOL_BUTTON_SIZE);
        button.setMaximumSize(SYMBOL_BUTTON_SIZE);
        button.addActionListener(evt -> action.accept(button.isSelected()));
        return button;
    }

    private static void configureToolbarControl(JComponent control) {
        control.setFocusable(false);
        control.setRequestFocusEnabled(false);
    }

    private static void ensureSortedFontSizeEntry(JComboBox<Float> sizeList, float size) {
        if (!Float.isFinite(size) || size <= 0.0f) {
            return;
        }

        DefaultComboBoxModel<Float> model = (DefaultComboBoxModel<Float>) sizeList.getModel();

        int insertAt = model.getSize();
        for (int i = 0; i < model.getSize(); i++) {
            Float existing = model.getElementAt(i);
            //noinspection ConstantValue -- false postive
            if (existing != null) {
                int compare = Float.compare(existing, size);
                if (compare == 0) {
                    return;
                }
                if (compare > 0) {
                    insertAt = i;
                    break;
                }
            }
        }
        model.insertElementAt(size, insertAt);
    }

    private static DefaultListCellRenderer createColorRenderer() {
        return new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, @Nullable Object value, int index, boolean isSelected, boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof Color c) {
                    setText(c.toArgb());
                    setIcon(new ColorIcon(c));
                } else {
                    setText("");
                    setIcon(null);
                }
                return this;
            }
        };
    }

    private record ColorIcon(Color color) implements Icon {
        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            java.awt.Color awt = AwtUtil.convert(color);
            g.setColor(awt);
            g.fillRect(x, y, getIconWidth(), getIconHeight());
            g.setColor(Objects.equals(awt, java.awt.Color.BLACK) ? java.awt.Color.WHITE : java.awt.Color.BLACK);
            g.drawRect(x, y, getIconWidth() - 1, getIconHeight() - 1);
        }

        @Override
        public int getIconWidth() {
            return 14;
        }

        @Override
        public int getIconHeight() {
            return 14;
        }
    }

}
