package com.dua3.utility.swing;

import com.dua3.utility.awt.AwtFontUtil;
import com.dua3.utility.awt.AwtGraphics;
import com.dua3.utility.awt.AwtImageUtil;
import com.dua3.utility.awt.AwtUtil;
import com.dua3.utility.data.Image;
import com.dua3.utility.math.MathUtil;
import com.dua3.utility.text.Font;
import com.dua3.utility.text.FontUtil;
import com.dua3.utility.text.FragmentedText;
import com.dua3.utility.text.RichText;
import com.dua3.utility.text.RichTextBuilderExtBase;
import com.dua3.utility.text.Run;
import com.dua3.utility.text.Style;
import com.dua3.utility.text.TextUtil;
import com.dua3.utility.ui.InlineNode;
import com.dua3.utility.ui.RichTextEditorModel;
import com.dua3.utility.ui.RichTextPane;
import com.dua3.utility.ui.RichTextPaneLayoutHelper;
import com.dua3.utility.ui.RichTextTableHelper;
import com.dua3.utility.ui.RichTextTableRenderer;
import com.dua3.utility.ui.RichTextRenderer;
import com.dua3.utility.ui.RichTextVisualLayoutHelper;
import com.dua3.utility.ui.VAnchor;
import com.dua3.utility.ui.VisualLine;
import org.jspecify.annotations.Nullable;

import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.SwingConstants;
import javax.swing.JTextArea;
import javax.swing.JViewport;
import javax.swing.Scrollable;
import javax.swing.plaf.UIResource;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyBoundsAdapter;
import java.awt.event.HierarchyBoundsListener;
import java.awt.event.HierarchyEvent;
import java.awt.event.HierarchyListener;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.Function;

/**
 * Swing rich-text viewer.
 */
public class TextPane extends JScrollPane implements RichTextPane {

    private static final String STYLE_ATTRIBUTE_INLINE_REFERENCE_ASCENT = TextPane.class.getName() + ".inlineReferenceAscent";
    private static final String STYLE_ATTRIBUTE_INLINE_LEADING_WIDTH = TextPane.class.getName() + ".inlineLeadingWidth";
    private static final String CLIENT_PROPERTY_INLINE_TARGET_URI = TextPane.class.getName() + ".inlineTargetUri";

    private final RichTextCanvas textComponent = new RichTextCanvas();
    private boolean wrapText;
    private transient Font textFont = FontUtil.getInstance().getDefaultFont();
    private double displayScale = 1.0;
    private transient Consumer<URI> hyperlinkHandler = TextPane::openUriUsingDesktop;
    private transient @Nullable RenderLayoutCache renderLayoutCache;
    private boolean useTextAreaForeground = true;
    private boolean useTextAreaBackground = true;
    private boolean applyingTextAreaDefaults;

    protected final transient RichTextEditorModel model;

    /**
     * Creates an empty text pane.
     */
    public TextPane() {
        this(null);
    }

    /**
     * Creates a text pane with initial text.
     *
     * @param text initial text
     */
    public TextPane(@Nullable CharSequence text) {
        model = new RichTextEditorModel(text, AwtFontUtil.getInstance());
        model.setPageWidthProvider(m -> resolvePageWidthFromView());
        model.setPageHeightProvider(m -> resolvePageHeightFromView());
        model.setWrapWidthProvider(m -> resolveCurrentWrapWidthFromView());
        setViewportView(textComponent);
        setWrapText(false);
        textComponent.setLayout(null);
        textComponent.setFocusable(false);
        textComponent.setOpaque(true);
        textComponent.setFont(com.dua3.utility.awt.AwtFontUtil.getInstance().convert(textFont));
        installColorSynchronization();
        applyTextAreaDefaults();

        // keep layout cache in sync with viewport geometry changes
        JViewport vp = Objects.requireNonNull(getViewport(), "viewport not initialized");
        vp.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                invalidateRenderLayout();
            }
        });

        // viewport changes after reparenting should also invalidate layout
        addHierarchyBoundsListener(new HierarchyBoundsAdapter() {
            @Override
            public void ancestorResized(HierarchyEvent e) {
                invalidateRenderLayout();
            }
        });
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.PARENT_CHANGED) != 0) {
                invalidateRenderLayout();
            }
        });
    }

    @Override
    public final void setViewportView(Component view) {
        super.setViewportView(view);
    }

    /**
     * Returns the current {@link JViewport}.
     * <p>
     * This final overload is added to make using the method sage in constructors.
     *
     * @return the {@code viewport}
     * @see JScrollPane#getViewport()
     **/
    @Override
    public final @Nullable JViewport getViewport() {
        return super.getViewport();
    }

    @Override
    public final void addHierarchyBoundsListener(HierarchyBoundsListener l) {
        super.addHierarchyBoundsListener(l);
    }

    @Override
    public final void addHierarchyListener(HierarchyListener l) {
        super.addHierarchyListener(l);
    }

    /**
     * Returns the underlying text component.
     *
     * @return underlying text component
     */
    public final JComponent getTextComponent() {
        return textComponent;
    }

    @Override
    public RichText getText() {
        return model.getText();
    }

    @Override
    public final void setText(@Nullable CharSequence value) {
        model.setText(value == null ? RichText.emptyText() : RichText.valueOf(value));
        onModelChanged();
    }

    @Override
    public boolean isWrapText() {
        return wrapText;
    }

    @Override
    public final void setWrapText(boolean value) {
        if (wrapText == value) {
            return;
        }
        wrapText = value;
        setHorizontalScrollBarPolicy(value ? HORIZONTAL_SCROLLBAR_NEVER : HORIZONTAL_SCROLLBAR_AS_NEEDED);
        invalidateRenderLayout();
        revalidate();
        repaint();
    }

    @Override
    public Font getTextFont() {
        return textFont;
    }

    @Override
    public final void setTextFont(Font value) {
        textFont = value;
        useTextAreaForeground = false;
        textComponent.setFont(com.dua3.utility.awt.AwtFontUtil.getInstance().convert(textFont));
        invalidateRenderLayout();
    }

    /**
     * Hook for editor panes to synchronize their typing attributes after the default colors change.
     */
    protected void onTextAreaColorsChanged() {
        // default no-op
    }

    /**
     * Synchronizes the rendering component after Swing has changed this pane's UI properties.
     *
     * <p>A property listener is used instead of overriding {@code updateUI}, {@code setForeground}, or
     * {@code setBackground}: {@link JScrollPane}'s constructor invokes those methods before this class's fields
     * have been initialized.
     */
    private void installColorSynchronization() {
        addPropertyChangeListener("foreground", event -> applyForeground((java.awt.Color) event.getNewValue()));
        addPropertyChangeListener("background", event -> applyBackground((java.awt.Color) event.getNewValue()));
        addPropertyChangeListener("UI", event -> {
            applyTextAreaDefaults();
            onTextAreaColorsChanged();
        });
    }

    private void applyForeground(java.awt.Color color) {
        if (!applyingTextAreaDefaults && !(color instanceof UIResource)) {
            useTextAreaForeground = false;
        }
        textComponent.setForeground(color);
        if (!applyingTextAreaDefaults || useTextAreaForeground) {
            textFont = textFont.withColor(AwtUtil.convert(color));
            invalidateRenderLayout();
        }
        if (!applyingTextAreaDefaults) {
            onTextAreaColorsChanged();
        }
    }

    private void applyBackground(java.awt.Color color) {
        if (!applyingTextAreaDefaults && !(color instanceof UIResource)) {
            useTextAreaBackground = false;
        }
        textComponent.setBackground(color);
        JViewport vp = getViewport();
        if (vp != null) {
            vp.setBackground(color);
        }
    }

    private void applyTextAreaDefaults() {
        JTextArea textArea = new JTextArea();
        applyingTextAreaDefaults = true;
        try {
            if (useTextAreaForeground) {
                setForeground(textArea.getForeground());
            }
            if (useTextAreaBackground) {
                setBackground(textArea.getBackground());
            }
        } finally {
            applyingTextAreaDefaults = false;
        }
    }

    /**
     * Returns the display scale used for rendering and layout conversion.
     *
     * @return display scale
     */
    @Override
    public final double getDisplayScale() {
        return displayScale;
    }

    /**
     * Sets the display scale used for rendering and layout conversion.
     *
     * @param value display scale (> 0)
     */
    @Override
    public final void setDisplayScale(double value) {
        if (!Double.isFinite(value) || value <= 0.0) {
            throw new IllegalArgumentException("displayScale must be > 0: " + value);
        }
        if (Math.abs(displayScale - value) < 1.0e-6) {
            return;
        }

        displayScale = value;
        invalidateRenderLayout();
        revalidate();
        repaint();
    }

    @Override
    public Consumer<URI> getHyperlinkHandler() {
        return hyperlinkHandler;
    }

    @Override
    public void setHyperlinkHandler(Consumer<URI> handler) {
        hyperlinkHandler = handler;
    }

    /**
     * Indicates whether this pane supports editing.
     *
     * @return false for read-only viewer
     */
    public boolean isEditable() {
        return false;
    }

    /**
     * Hook called after text/model updates.
     */
    protected void onModelChanged() {
        invalidateRenderLayout();
    }

    /**
     * Hook for subclasses to paint overlays such as selection/caret.
     *
     * @param g2 graphics
     * @param layout current layout
     */
    protected void paintOverlay(Graphics2D g2, RenderLayout layout) {
        // default no-op
    }

    /**
     * Returns the current render layout used by the view component.
     *
     * @return current layout
     */
    protected final RenderLayout getRenderLayout() {
        return layoutForWidth(textComponent.getLayoutWidthHint(false));
    }

    /**
     * Maps a point in text-component coordinates to the nearest source index.
     *
     * @param point point in component coordinates
     * @return nearest source index
     */
    protected final int indexForPoint(Point point) {
        RenderLayout layout = getRenderLayout();
        double scale = getDisplayScale();
        float x = (float) (point.getX() / scale);
        float y = (float) (point.getY() / scale);
        for (TablePlacement table : layout.tablePlacements()) {
            var position = RichTextTableHelper.sourcePositionForPoint(
                    table.layout(), x - table.x(), y - table.y(), AwtFontUtil.getInstance()
            );
            if (position.isPresent()) {
                return position.getAsInt();
            }
        }
        return RichTextVisualLayoutHelper.indexForPoint(layout.visualLines(), x, y);
    }

    /**
     * Explicitly invalidates cached layout and repaints.
     */
    protected final void invalidateRenderLayout() {
        renderLayoutCache = null;
        textComponent.invalidateInlineLayout();
        textComponent.revalidate();
        textComponent.repaint();
    }

    private RenderLayout layoutForWidth(double widthHint) {
        double width = model.resolveAvailableWidth(widthHint);
        double widthKey = wrapText ? width : Double.POSITIVE_INFINITY;
        RichText text = model.getText();
        RenderLayoutCache cache = renderLayoutCache;
        if (cache != null
                && Double.compare(cache.widthKey(), widthKey) == 0
                && cache.wrapText() == wrapText
                && Objects.equals(cache.text(), text)
                && Objects.equals(cache.font(), textFont)) {
            return cache.layout();
        }

        RenderLayout layout = createLayout(text, width);
        renderLayoutCache = new RenderLayoutCache(widthKey, wrapText, text, textFont, layout);
        return layout;
    }

    private double resolveCurrentWrapWidthFromView() {
        if (!wrapText) {
            return Double.POSITIVE_INFINITY;
        }
        return resolvePageWidthFromView();
    }

    private double resolvePageWidthFromView() {
        double scale = getDisplayScale();
        JViewport viewport = getViewport();
        if (viewport != null) {
            double viewportWidth = viewport.getExtentSize().getWidth();
            if (Double.isFinite(viewportWidth) && viewportWidth > 1.0) {
                return viewportWidth / scale;
            }
        }

        double componentWidth = textComponent.getWidth();
        if (Double.isFinite(componentWidth) && componentWidth > 1.0) {
            return componentWidth / scale;
        }

        double fallback = (double) getWidth() - getInsets().left - getInsets().right;
        return Double.isFinite(fallback) && fallback > 1.0 ? fallback / scale : 1.0;
    }

    private double resolvePageHeightFromView() {
        double scale = getDisplayScale();
        JViewport viewport = getViewport();
        if (viewport != null) {
            double viewportHeight = viewport.getExtentSize().getHeight();
            if (Double.isFinite(viewportHeight) && viewportHeight > 1.0) {
                return viewportHeight / scale;
            }
        }

        double componentHeight = textComponent.getHeight();
        if (Double.isFinite(componentHeight) && componentHeight > 1.0) {
            return componentHeight / scale;
        }

        double fallback = (double) getHeight() - getInsets().top - getInsets().bottom;
        return Double.isFinite(fallback) && fallback > 1.0 ? fallback / scale : 0.0;
    }

    private RenderLayout createLayout(RichText richText, double availableWidth) {
        RichText renderText = RichTextTableHelper.replaceTablesWithInlineNodes(
                inheritParagraphIndentationForRendering(richText)
        );
        RichTextPaneLayoutHelper.LayoutPreparation prepared = RichTextPaneLayoutHelper.prepareLayout(
                renderText,
                textFont,
                wrapText,
                availableWidth,
                STYLE_ATTRIBUTE_INLINE_LEADING_WIDTH,
                (run, runFont) -> createInlineComponent(run, runFont, availableWidth),
                TextPane::measureComponentWidth
        );

        FragmentedText renderFragments = applyParagraphIndentation(prepared.renderFragments());

        List<InlineComponentPlacement> placements = collectInlinePlacements(renderFragments, availableWidth);
        LineShiftData lineShiftData = computeLineShifts(renderFragments, placements);
        Map<Float, Float> lineShiftByY = lineShiftData.lineShiftByY();
        List<InlineComponentPlacement> shiftedPlacements = shiftPlacements(placements, lineShiftByY);
        List<List<FragmentedText.Fragment>> shiftedRenderLines = shiftRenderLines(renderFragments, lineShiftByY);

        double defaultLineHeight = Math.max(1.0, textFont.getFontData().height());
        List<VisualLine> visualLines = model.buildVisualLines(
                availableWidth,
                wrapText,
                textFont,
                blockText -> createVisualBlockLayout(blockText, availableWidth, defaultLineHeight)
        );

        double renderHeight = Math.max(defaultLineHeight, computeRenderedHeight(shiftedRenderLines, lineShiftData.tailOverflowBelow(), textFont));
        // Fragment-rendered height can miss synthetic visual lines (e.g. trailing empty source line).
        // Ensure the overall layout height always contains the full visual caret/selection space.
        if (!visualLines.isEmpty()) {
            VisualLine lastLine = visualLines.getLast();
            renderHeight = Math.max(renderHeight, lastLine.top() + lastLine.height());
        }
        RichTextPaneLayoutHelper.Layout<InlineComponentPlacement> layout = new RichTextPaneLayoutHelper.Layout<>(
                shiftedRenderLines,
                shiftedPlacements,
                prepared.renderWidth(),
                renderHeight,
                prepared.layoutTextData()
        );
        return new RenderLayout(layout, visualLines, tablePlacements(shiftedPlacements));
    }

    private List<TablePlacement> tablePlacements(List<InlineComponentPlacement> placements) {
        List<TablePlacement> tables = new ArrayList<>();
        for (InlineComponentPlacement placement : placements) {
            if (placement.component() instanceof TableComponent component) {
                Dimension preferredSize = component.getPreferredSize();
                int baseline = component.getBaseline(preferredSize.width, preferredSize.height);
                tables.add(new TablePlacement(
                        component,
                        component.tableLayout(),
                        placement.x(),
                        (float) computeInlineComponentY(placement, preferredSize.height, baseline)
                ));
            }
        }
        return List.copyOf(tables);
    }

    private RichTextVisualLayoutHelper.BlockLayout createVisualBlockLayout(
            RichText blockText,
            double availableWidth,
            double defaultLineHeight
    ) {
        RichText renderText = RichTextTableHelper.replaceTablesWithInlineNodes(
                inheritParagraphIndentationForRendering(blockText)
        );
        RichTextPaneLayoutHelper.LayoutPreparation prepared = RichTextPaneLayoutHelper.prepareLayout(
                renderText,
                textFont,
                wrapText,
                availableWidth,
                STYLE_ATTRIBUTE_INLINE_LEADING_WIDTH,
                (run, runFont) -> createInlineComponent(run, runFont, availableWidth),
                TextPane::measureComponentWidth
        );

        FragmentedText blockRenderFragments = applyParagraphIndentation(prepared.renderFragments());
        List<InlineComponentPlacement> blockPlacements = collectInlinePlacements(blockRenderFragments, availableWidth);

        LineShiftData lineShiftData = computeLineShifts(blockRenderFragments, blockPlacements);
        List<List<FragmentedText.Fragment>> shiftedLines = shiftRenderLines(blockRenderFragments, lineShiftData.lineShiftByY());
        double height = Math.max(defaultLineHeight, computeRenderedHeight(shiftedLines, lineShiftData.tailOverflowBelow(), textFont));

        return new RichTextVisualLayoutHelper.BlockLayout(
                shiftedLines,
                height,
                prepared.layoutTextData()::layoutToSourcePosition
        );
    }

    private static RichText inheritParagraphIndentationForRendering(RichText source) {
        RichText rendered = source;
        int start = 0;
        while (start < source.length()) {
            int end = start;
            while (end < source.length() && source.charAt(end) != '\n') {
                end++;
            }
            if (start < end) {
                Object indent = source.attributesAt(start).get(Style.TEXT_INDENT_LEFT);
                Number effectiveIndent = indent instanceof Number number ? number : 0.0f;
                rendered = rendered.apply(Map.of(Style.TEXT_INDENT_LEFT, effectiveIndent), start, end);
            }
            start = end + 1;
        }
        return rendered;
    }

    private static FragmentedText applyParagraphIndentation(FragmentedText fragments) {
        List<List<FragmentedText.Fragment>> lines = new ArrayList<>();
        float maximumIndent = 0.0f;
        List<@Nullable Number> indents = fragments.lines().stream()
                .map(TextPane::findFragmentLineIndent)
                .toList();
        for (int i = 0; i < fragments.lines().size(); i++) {
            List<FragmentedText.Fragment> line = fragments.lines().get(i);
            Number value = indents.get(i);
            if (value == null) {
                value = nextIndent(indents, i + 1);
            }
            float dx = value.floatValue();
            maximumIndent = Math.max(maximumIndent, dx);
            lines.add(line.stream().map(fragment -> new FragmentedText.Fragment(
                    fragment.x() + dx, fragment.y(), fragment.w(), fragment.h(),
                    fragment.baseLine(), fragment.font(), fragment.text()
            )).toList());
        }
        return new FragmentedText(
                lines,
                fragments.width() + maximumIndent,
                fragments.height(),
                fragments.baseLine(),
                fragments.actualWidth() + maximumIndent,
                fragments.actualHeight()
        );
    }

    private static @Nullable Number findFragmentLineIndent(List<FragmentedText.Fragment> line) {
        return line.stream()
                .map(FragmentedText.Fragment::text)
                .filter(Run.class::isInstance)
                .map(Run.class::cast)
                .map(Run::getAttributes)
                .map(attributes -> attributes.get(Style.TEXT_INDENT_LEFT))
                .filter(Number.class::isInstance)
                .map(Number.class::cast)
                .findFirst()
                .orElse(null);
    }

    private static double nextIndent(List<@Nullable Number> indents, int start) {
        for (int i = start; i < indents.size(); i++) {
            Number indent = indents.get(i);
            if (indent != null) {
                return indent.doubleValue();
            }
        }
        return 0.0;
    }

    private List<InlineComponentPlacement> collectInlinePlacements(FragmentedText renderFragments, double availableWidth) {
        List<InlineComponentPlacement> placements = new ArrayList<>();

        for (List<FragmentedText.Fragment> line : renderFragments.lines()) {
            if (line.isEmpty()) {
                continue;
            }

            float lineTop = line.getFirst().y();
            float lineBottom = lineTop;
            double lineAscent = 0.0;
            for (FragmentedText.Fragment fragment : line) {
                lineBottom = Math.max(lineBottom, fragment.y() + fragment.h());
                double fragmentAscent = fragment.font().getAscent();
                if (fragment.text() instanceof Run run) {
                    fragmentAscent = getInlineReferenceAscent(run, fragment.font());
                }
                lineAscent = Math.max(lineAscent, fragmentAscent);
            }

            float lineHeight = Math.max(0.0f, lineBottom - lineTop);
            lineAscent = Math.clamp(lineAscent, 0.0, lineHeight);
            double lineDescent = Math.max(0.0, lineHeight - lineAscent);
            float baselineY = (float) (lineTop + lineAscent);

            for (FragmentedText.Fragment fragment : line) {
                if (fragment.text() instanceof Run run) {
                    Component component = createInlineComponent(run, fragment.font(), availableWidth);
                    if (component != null) {
                        VAnchor vAnchor = getInlineNodeVAnchor(run);
                        double descent = getInlineNodeDescent(run);
                        placements.add(new InlineComponentPlacement(
                                component,
                                fragment.x(),
                                lineTop,
                                fragment.w(),
                                lineHeight,
                                baselineY,
                                fragment.font(),
                                vAnchor,
                                lineAscent,
                                lineDescent,
                                descent
                        ));
                    }
                }
            }
        }

        return placements;
    }

    private @Nullable Component createInlineComponent(Run run, Font runFont, double availableWidth) {
        if (TextUtil.isWhitespaceOnly(run)) {
            return null;
        }

        String text = run.toString();
        for (int i = run.getStyles().size() - 1; i >= 0; i--) {
            Style style = run.getStyles().get(i);

            Object factory = style.get(RichTextBuilderExtBase.STYLE_ATTRIBUTE_INLINE_NODE_FACTORY);
            if (factory instanceof Function<?, ?> f) {
                @SuppressWarnings("unchecked")
                Function<String, ?> fn = (Function<String, ?>) f;
                Component component = toSwingInlineComponent(fn.apply(text), style, availableWidth);
                if (component != null) {
                    initializeInlineComponent(component, runFont);
                    return component;
                }
            }

            Component component = toSwingInlineComponent(
                    style.get(RichTextBuilderExtBase.STYLE_ATTRIBUTE_INLINE_NODE), style, availableWidth
            );
            if (component != null) {
                initializeInlineComponent(component, runFont);
                return component;
            }
        }
        return null;
    }

    private void initializeInlineComponent(Component component, Font runFont) {
        setInlineComponentFont(component, runFont);
        if (component instanceof JComponent jc) {
            jc.setFocusable(false);
        }
        if (component instanceof AbstractButton button) {
            wireButtonAction(this, button);
        }
    }

    private static @Nullable Component toSwingInlineComponent(@Nullable Object value, Style style, double availableWidth) {
        double maxWidth = getPositiveStyleValue(style, RichTextBuilderExtBase.STYLE_ATTRIBUTE_INLINE_NODE_MAX_WIDTH);
        double maxHeight = getPositiveStyleValue(style, RichTextBuilderExtBase.STYLE_ATTRIBUTE_INLINE_NODE_MAX_HEIGHT);

        Object wrapped = value;
        switch (wrapped) {
            case RichTextTableHelper.InlineTable inlineTable -> {
                return new TableComponent(inlineTable.table(), tableAvailableWidth(availableWidth));
            }
            case InlineNode<?> inlineNode -> {
                if (RichTextBuilderExtBase.INLINE_NODE_MIME_TYPE_BUTTON.equals(inlineNode.getMimeType())) {
                    RichTextBuilderExtBase.ButtonData buttonData = RichTextBuilderExtBase.decodeInlineButtonData(inlineNode.getData());
                    String text = inlineNode.getWrapped() instanceof CharSequence cs && !cs.isEmpty()
                            ? cs.toString()
                            : (buttonData.text().isBlank() ? buttonData.target() : buttonData.text());
                    JButton button = new JButton(text);
                    button.setFocusable(false);
                    toUri(buttonData.target()).ifPresent(uri -> button.putClientProperty(CLIENT_PROPERTY_INLINE_TARGET_URI, uri));
                    return button;
                }

                if (RichTextBuilderExtBase.INLINE_NODE_MIME_TYPE_HYPERLINK.equals(inlineNode.getMimeType())) {
                    RichTextBuilderExtBase.HyperlinkData hyperlinkData = RichTextBuilderExtBase.decodeInlineHyperlinkData(inlineNode.getData());
                    String text = inlineNode.getWrapped() instanceof CharSequence cs && !cs.isEmpty()
                            ? cs.toString()
                            : (hyperlinkData.text().isBlank() ? hyperlinkData.target() : hyperlinkData.text());
                    JButton hyperlink = createHyperlinkButton(text);
                    hyperlink.setFocusable(false);
                    toUri(hyperlinkData.target()).ifPresent(uri -> hyperlink.putClientProperty(CLIENT_PROPERTY_INLINE_TARGET_URI, uri));
                    return hyperlink;
                }

                Image decodedImage = decodeInlineImage(inlineNode);
                wrapped = decodedImage != null ? decodedImage : inlineNode.getWrapped();
            }
            case null, default -> {/* do nothing */}
        }

        switch (wrapped) {
            case JComponent jc -> {
                applyImageScaling(jc, maxWidth, maxHeight);
                return jc;
            }
            case Component component -> {
                return component;
            }
            case Image image -> {
                return createImageLabel(new ImageIcon(AwtImageUtil.getInstance().toImage(image)), maxWidth, maxHeight);
            }
            case java.awt.Image awtImage -> {
                return createImageLabel(new ImageIcon(awtImage), maxWidth, maxHeight);
            }
            case Icon icon -> {
                return createImageLabel(icon, maxWidth, maxHeight);
            }
            case null, default -> {/* do nothing */}
        }
        return null;
    }

    private static float tableAvailableWidth(double availableWidth) {
        return Double.isFinite(availableWidth) && availableWidth > 0.0
                ? (float) Math.min(Float.MAX_VALUE, availableWidth)
                : Float.MAX_VALUE;
    }

    protected static final class TableComponent extends JComponent {
        private static final float CELL_PADDING = 4.0f;

        private final RichTextTableHelper.Table table;
        private final float availableWidth;
        private List<com.dua3.utility.math.geometry.Rectangle2f> selectionBounds = List.of();
        private RichTextTableHelper.@Nullable Caret caret;

        private TableComponent(RichTextTableHelper.Table table, float availableWidth) {
            this.table = table;
            this.availableWidth = availableWidth;
            setOpaque(false);
        }

        @Override
        public Dimension getPreferredSize() {
            RichTextTableHelper.TableLayout layout = tableLayout();
            return new Dimension(
                    Math.max(1, (int) Math.ceil(layout.bounds().width())),
                    Math.max(1, (int) Math.ceil(layout.bounds().height()))
            );
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D graphics2d = (Graphics2D) graphics.create();
            try (AwtGraphics tableGraphics = new AwtGraphics(
                    graphics2d,
                    new Rectangle(0, 0, Math.max(1, getWidth()), Math.max(1, getHeight()))
            )) {
                tableGraphics.reset();
                RichTextTableRenderer.render(tableGraphics, tableLayout());
            } finally {
                graphics2d.dispose();
            }
            Graphics2D overlay = (Graphics2D) graphics.create();
            try {
                overlay.setColor(new java.awt.Color(64, 115, 217, 90));
                for (com.dua3.utility.math.geometry.Rectangle2f bounds : selectionBounds) {
                    overlay.fillRect(
                            (int) Math.floor(bounds.x()),
                            (int) Math.floor(bounds.y()),
                            Math.max(1, (int) Math.ceil(bounds.width())),
                            Math.max(1, (int) Math.ceil(bounds.height()))
                    );
                }
                if (caret != null) {
                    overlay.setColor(java.awt.Color.BLACK);
                    int x = Math.round(caret.x());
                    overlay.drawLine(x, (int) Math.floor(caret.y()), x,
                            (int) Math.ceil(caret.y() + caret.height()));
                }
            } finally {
                overlay.dispose();
            }
        }

        private void setSelection(List<com.dua3.utility.math.geometry.Rectangle2f> value) {
            if (!selectionBounds.equals(value)) {
                selectionBounds = value;
                repaint();
            }
        }

        private void setCaret(RichTextTableHelper.@Nullable Caret value) {
            if (!Objects.equals(caret, value)) {
                caret = value;
                repaint();
            }
        }

        private RichTextTableHelper.TableLayout tableLayout() {
            java.awt.Font componentFont = getFont();
            Font font = componentFont == null
                    ? FontUtil.getInstance().getDefaultFont()
                    : AwtFontUtil.getInstance().convert(componentFont);
            return RichTextTableHelper.layout(
                    table,
                    AwtFontUtil.getInstance(),
                    font,
                    availableWidth,
                    availableWidth < Float.MAX_VALUE,
                    CELL_PADDING
            );
        }
    }

    private static JButton createHyperlinkButton(String text) {
        JButton hyperlink = new JButton(text);
        hyperlink.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
        hyperlink.setBorderPainted(false);
        hyperlink.setContentAreaFilled(false);
        hyperlink.setOpaque(false);
        hyperlink.setHorizontalAlignment(SwingConstants.LEFT);
        hyperlink.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        hyperlink.setForeground(new java.awt.Color(0x1D, 0x4E, 0x89));
        hyperlink.setMargin(new Insets(0, 0, 0, 0));
        return hyperlink;
    }

    private static @Nullable Image decodeInlineImage(InlineNode<?> inlineNode) {
        try {
            return InlineNode.decodeArgbImageData(inlineNode.getData());
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static JLabel createImageLabel(Icon icon, double maxWidth, double maxHeight) {
        JLabel label = new JLabel(icon);
        label.setFocusable(false);
        applyImageScaling(label, maxWidth, maxHeight);
        return label;
    }

    private static double getPositiveStyleValue(Style style, String key) {
        Object value = style.get(key);
        if (value instanceof Number n) {
            double d = n.doubleValue();
            if (Double.isFinite(d) && d > 0.0) {
                return d;
            }
        }
        return Double.NaN;
    }

    @SuppressWarnings("ChainOfInstanceofChecks")
    private static void applyImageScaling(Component component, double maxWidth, double maxHeight) {
        if (!(component instanceof JLabel label)) {
            return;
        }
        if (!(label.getIcon() instanceof ImageIcon imageIcon)) {
            return;
        }

        ImageIcon scaled = scaleImageIcon(imageIcon, maxWidth, maxHeight);
        if (scaled != imageIcon) {
            label.setIcon(scaled);
        }
    }

    private static ImageIcon scaleImageIcon(ImageIcon icon, double maxWidth, double maxHeight) {
        boolean hasWidth = Double.isFinite(maxWidth) && maxWidth > 0.0;
        boolean hasHeight = Double.isFinite(maxHeight) && maxHeight > 0.0;
        if (!hasWidth && !hasHeight) {
            return icon;
        }

        int sourceWidth = Math.max(1, icon.getIconWidth());
        int sourceHeight = Math.max(1, icon.getIconHeight());
        double scale = 1.0;
        if (hasWidth) {
            scale = Math.min(scale, maxWidth / sourceWidth);
        }
        if (hasHeight) {
            scale = Math.min(scale, maxHeight / sourceHeight);
        }
        if (!Double.isFinite(scale) || scale <= 0.0 || Math.abs(scale - 1.0) < 0.01) {
            return icon;
        }

        int targetWidth = Math.max(1, MathUtil.roundToInt(sourceWidth * scale));
        int targetHeight = Math.max(1, MathUtil.roundToInt(sourceHeight * scale));
        java.awt.Image scaledImage = icon.getImage().getScaledInstance(targetWidth, targetHeight, java.awt.Image.SCALE_SMOOTH);
        return new ImageIcon(scaledImage);
    }

    private static void setInlineComponentFont(Component component, Font runFont) {
        if (!(component instanceof JLabel) && !(component instanceof AbstractButton)) {
            return;
        }
        component.setFont(AwtFontUtil.getInstance().convert(runFont));
    }

    private static double measureComponentWidth(Component component) {
        return Math.max(1.0, component.getPreferredSize().getWidth());
    }

    private static Optional<URI> toUri(@Nullable Object value) {
        return switch (value) {
            case URI uri -> Optional.of(uri);
            case CharSequence cs -> {
                String text = cs.toString().trim();
                if (text.isEmpty()) {
                    yield Optional.empty();
                }
                try {
                    yield Optional.of(new URI(text));
                } catch (URISyntaxException ex) {
                    yield Optional.empty();
                }
            }
            case null, default -> Optional.empty();
        };
    }

    private static void wireButtonAction(TextPane control, AbstractButton button) {
        if (button.getActionListeners().length > 0) {
            return;
        }

        Object targetValue = button.getClientProperty(CLIENT_PROPERTY_INLINE_TARGET_URI);
        Optional<URI> target = toUri(targetValue);
        if (target.isEmpty()) {
            return;
        }

        button.addActionListener(evt -> control.getHyperlinkHandler().accept(target.get()));
    }

    private static VAnchor getInlineNodeVAnchor(Run run) {
        for (int i = run.getStyles().size() - 1; i >= 0; i--) {
            Style style = run.getStyles().get(i);
            Object anchor = style.get(RichTextBuilderExtBase.STYLE_ATTRIBUTE_INLINE_NODE_V_ANCHOR);
            if (anchor instanceof VAnchor vAnchor) {
                return vAnchor;
            }
        }
        return VAnchor.BASELINE;
    }

    private static double getInlineReferenceValue(Run run, String styleName, DoubleSupplier fallbackValueSupplier) {
        for (int i = run.getStyles().size() - 1; i >= 0; i--) {
            Style style = run.getStyles().get(i);
            Object value = style.get(styleName);
            if (value instanceof Number n) {
                return n.doubleValue();
            }
        }
        return fallbackValueSupplier.getAsDouble();
    }

    private static double getInlineReferenceAscent(Run run, Font fallbackFont) {
        return getInlineReferenceValue(run, STYLE_ATTRIBUTE_INLINE_REFERENCE_ASCENT, fallbackFont::getAscent);
    }

    private static double getInlineNodeDescent(Run run) {
        return getInlineReferenceValue(run, RichTextBuilderExtBase.STYLE_ATTRIBUTE_INLINE_NODE_DESCENT, () -> Double.NaN);
    }

    private static double computeInlineDescent(InlineComponentPlacement placement, double prefH, int baselineOffset) {
        return Double.isFinite(placement.descent())
                ? Math.max(0.0, placement.descent())
                : (baselineOffset >= 0 ? Math.max(0.0, prefH - baselineOffset) : 0.0);
    }

    private static double computeInlineComponentY(InlineComponentPlacement placement, double prefH, int baselineOffset) {
        double lineTop = placement.y();
        double lineBottom = placement.y() + placement.h();
        double inlineDescent = computeInlineDescent(placement, prefH, baselineOffset);
        return switch (placement.vAnchor()) {
            case TOP -> lineTop;
            case BOTTOM -> lineBottom - prefH;
            case MIDDLE -> {
                double textCenterY = placement.baselineY() + (placement.referenceDescent() - placement.referenceAscent()) / 2.0;
                yield textCenterY - prefH / 2.0;
            }
            case BASELINE -> placement.baselineY() - (prefH - inlineDescent);
        };
    }

    private static LineShiftData computeLineShifts(FragmentedText renderFragments, List<InlineComponentPlacement> placements) {
        Map<Float, Float> overflowAboveByLineY = new java.util.HashMap<>();
        Map<Float, Float> overflowBelowByLineY = new java.util.HashMap<>();

        for (InlineComponentPlacement placement : placements) {
            Component component = placement.component();
            Dimension prefSize = component.getPreferredSize();
            double prefW = Math.max(1.0, prefSize.getWidth());
            double prefH = Math.max(1.0, prefSize.getHeight());
            int baselineOffset = component.getBaseline((int) Math.ceil(prefW), (int) Math.ceil(prefH));
            double componentY = computeInlineComponentY(placement, prefH, baselineOffset);
            double componentBottom = componentY + prefH;
            float overflowAbove = (float) Math.max(0.0, placement.y() - componentY);
            float overflowBelow = (float) Math.max(0.0, componentBottom - (placement.y() + placement.h()));
            if (overflowAbove > 0.0f) {
                overflowAboveByLineY.merge(placement.y(), overflowAbove, Math::max);
            }
            if (overflowBelow > 0.0f) {
                overflowBelowByLineY.merge(placement.y(), overflowBelow, Math::max);
            }
        }

        Map<Float, Float> lineShiftByY = new java.util.HashMap<>();
        float cumulativeShift = 0.0f;
        float lastLineShift = 0.0f;
        for (List<FragmentedText.Fragment> line : renderFragments.lines()) {
            if (!line.isEmpty()) {
                float lineY = line.getFirst().y();
                cumulativeShift += overflowAboveByLineY.getOrDefault(lineY, 0.0f);
                lineShiftByY.put(lineY, cumulativeShift);
                lastLineShift = cumulativeShift;
                cumulativeShift += overflowBelowByLineY.getOrDefault(lineY, 0.0f);
            }
        }
        float tailOverflowBelow = Math.max(0.0f, cumulativeShift - lastLineShift);
        return new LineShiftData(lineShiftByY, tailOverflowBelow);
    }

    private static List<InlineComponentPlacement> shiftPlacements(
            List<InlineComponentPlacement> placements,
            Map<Float, Float> lineShiftByY
    ) {
        if (lineShiftByY.isEmpty()) {
            return placements;
        }

        List<InlineComponentPlacement> shifted = new ArrayList<>(placements.size());
        for (InlineComponentPlacement placement : placements) {
            float dy = lineShiftByY.getOrDefault(placement.y(), 0.0f);
            shifted.add(new InlineComponentPlacement(
                    placement.component(),
                    placement.x(),
                    placement.y() + dy,
                    placement.w(),
                    placement.h(),
                    placement.baselineY() + dy,
                    placement.font(),
                    placement.vAnchor(),
                    placement.referenceAscent(),
                    placement.referenceDescent(),
                    placement.descent()
            ));
        }
        return shifted;
    }

    private static List<List<FragmentedText.Fragment>> shiftRenderLines(
            FragmentedText fragments,
            Map<Float, Float> lineShiftByY
    ) {
        if (lineShiftByY.isEmpty()) {
            return fragments.lines();
        }

        List<List<FragmentedText.Fragment>> shiftedLines = new ArrayList<>(fragments.lines().size());
        for (List<FragmentedText.Fragment> line : fragments.lines()) {
            if (line.isEmpty()) {
                shiftedLines.add(List.of());
                continue;
            }
            float lineY = line.getFirst().y();
            float dy = lineShiftByY.getOrDefault(lineY, 0.0f);
            if (dy == 0.0f) {
                shiftedLines.add(line);
                continue;
            }
            List<FragmentedText.Fragment> shiftedLine = new ArrayList<>(line.size());
            for (FragmentedText.Fragment fragment : line) {
                shiftedLine.add(new FragmentedText.Fragment(
                        fragment.x(),
                        fragment.y() + dy,
                        fragment.w(),
                        fragment.h(),
                        fragment.baseLine(),
                        fragment.font(),
                        fragment.text()
                ));
            }
            shiftedLines.add(shiftedLine);
        }
        return shiftedLines;
    }

    private static float computeRenderedHeight(List<List<FragmentedText.Fragment>> lines, float tailOverflowBelow, Font fallbackFont) {
        float maxBottom = 0.0f;
        for (List<FragmentedText.Fragment> line : lines) {
            for (FragmentedText.Fragment fragment : line) {
                maxBottom = Math.max(maxBottom, fragment.y() + fragment.h());
            }
        }
        return (float) Math.max(fallbackFont.getFontData().height(), maxBottom + Math.max(0.0f, tailOverflowBelow));
    }

    private static void openUriUsingDesktop(URI uri) {
        if (!java.awt.Desktop.isDesktopSupported()) {
            return;
        }

        java.awt.Desktop desktop = java.awt.Desktop.getDesktop();
        try {
            String scheme = uri.getScheme();
            if ("mailto".equalsIgnoreCase(scheme) && desktop.isSupported(java.awt.Desktop.Action.MAIL)) {
                desktop.mail(uri);
            } else if (desktop.isSupported(java.awt.Desktop.Action.BROWSE)) {
                desktop.browse(uri);
            }
        } catch (IOException | UnsupportedOperationException ignored) {
            // ignore failures from user-supplied or unsupported URI schemes
        }
    }

    protected record RenderLayout(
            RichTextPaneLayoutHelper.Layout<InlineComponentPlacement> layout,
            List<VisualLine> visualLines,
            List<TablePlacement> tablePlacements
    ) {
        public List<List<FragmentedText.Fragment>> renderLines() {
            return layout.renderLines();
        }

        public List<InlineComponentPlacement> placements() {
            return layout.placements();
        }

        public double width() {
            return layout.width();
        }

        public double height() {
            return layout.height();
        }

        protected boolean intersectsTable(int start, int end) {
            return tablePlacements.stream().anyMatch(table -> start < table.layout().table().end()
                    && table.layout().table().start() < end);
        }

        protected @Nullable TablePlacement tableAtSourcePosition(int sourcePosition) {
            return tablePlacements.stream()
                    .filter(table -> sourcePosition >= table.layout().table().start()
                            && sourcePosition <= table.layout().table().end())
                    .findFirst()
                    .orElse(null);
        }

        protected void setTableSelection(int start, int end) {
            for (TablePlacement table : tablePlacements) {
                table.component().setSelection(RichTextTableHelper.selectionBounds(table.layout(), start, end));
            }
        }

        protected void setTableCaret(int sourcePosition) {
            for (TablePlacement table : tablePlacements) {
                table.component().setCaret(RichTextTableHelper.caretForSourcePosition(
                        table.layout(), sourcePosition, AwtFontUtil.getInstance()
                ).orElse(null));
            }
        }
    }

    /**
     * Table geometry positioned in canvas coordinates, retaining the original source range.
     *
     * @param component the Swing component being placed inline
     * @param layout the layout of the table
     * @param x the x-coordinate for the placement of the component
     * @param y the y-coordinate for the placement of the component
     */
    protected record TablePlacement(TableComponent component, RichTextTableHelper.TableLayout layout, float x, float y) {}

    /**
     * Represents the placement and dimensions of an inline component within a rendered text layout.
     * This record is used to encapsulate the positioning information and styling details specific to
     * the inline component in a text rendering context.
     *
     * @param component the Swing component being placed inline
     * @param x the x-coordinate for the placement of the component
     * @param y the y-coordinate for the placement of the component
     * @param w the width of the component
     * @param h the height of the component
     * @param baselineY the y-coordinate for the baseline alignment of the component
     * @param font the font used for the text surrounding or related to the component
     * @param vAnchor the vertical anchoring position of the component relative to text
     * @param referenceAscent the ascent reference value used for positioning relative to font metrics
     * @param referenceDescent the descent reference value used for positioning relative to font metrics
     * @param descent the descent of the component, potentially affecting its layout relative to text flow
     */
    protected record InlineComponentPlacement(
            Component component,
            float x,
            float y,
            float w,
            float h,
            float baselineY,
            Font font,
            VAnchor vAnchor,
            double referenceAscent,
            double referenceDescent,
            double descent
    ) {}

    private record LineShiftData(Map<Float, Float> lineShiftByY, float tailOverflowBelow) {}

    private record RenderLayoutCache(
            double widthKey,
            boolean wrapText,
            RichText text,
            Font font,
            RenderLayout layout
    ) {}

    private final class RichTextCanvas extends JComponent implements Scrollable {

        private transient @Nullable RenderLayout appliedInlineLayout;

        private void invalidateInlineLayout() {
            appliedInlineLayout = null;
            if (getComponentCount() > 0) {
                removeAll();
            }
        }

        private double getLayoutWidthHint(boolean forPreferredSize) {
            double scale = getDisplayScale();
            if (wrapText) {
                JViewport viewport = TextPane.this.getViewport();
                if (viewport != null) {
                    double viewportWidth = viewport.getExtentSize().getWidth();
                    if (viewportWidth > 1.0) {
                        return viewportWidth / scale;
                    }
                }

                if (!forPreferredSize && getWidth() > 1.0) {
                    return getWidth() / scale;
                }
            }

            if (getWidth() > 1.0) {
                return getWidth() / scale;
            }

            JViewport viewport = TextPane.this.getViewport();
            if (viewport != null && viewport.getExtentSize().width > 1) {
                return viewport.getExtentSize().width / scale;
            }

            return Math.max(1.0, ((double) TextPane.this.getWidth() - TextPane.this.getInsets().left - TextPane.this.getInsets().right) / scale);
        }

        @Override
        public Dimension getPreferredSize() {
            double scale = getDisplayScale();
            double widthHint = getLayoutWidthHint(true);
            RenderLayout layout = layoutForWidth(widthHint);
            int prefWidth = (int) Math.ceil(Math.max(1.0, (wrapText ? widthHint : layout.width()) * scale));
            int prefHeight = (int) Math.ceil(Math.max(1.0, layout.height() * scale));
            return new Dimension(prefWidth, prefHeight);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);

            RenderLayout layout = layoutForWidth(getLayoutWidthHint(false));
            if (appliedInlineLayout != layout) {
                syncInlineComponents(layout);
            }

            Graphics2D g2 = (Graphics2D) g.create();
            try {
                double scale = getDisplayScale();
                int logicalWidth = (int) Math.max(1L, Math.round(Math.ceil(getWidth() / scale)));
                int logicalHeight = (int) Math.max(1L, Math.round(Math.ceil(getHeight() / scale)));
                g2.scale(scale, scale);

                try (AwtGraphics graphics = new AwtGraphics(g2, new Rectangle(0, 0, logicalWidth, logicalHeight))) {
                    graphics.reset();
                    graphics.setFont(textFont);
                    RichTextRenderer.renderFragmentLines(graphics, layout.renderLines());
                }
                paintOverlay(g2, layout);
            } finally {
                g2.dispose();
            }
        }

        private void syncInlineComponents(RenderLayout layout) {
            if (appliedInlineLayout == layout) {
                return;
            }

            double scale = getDisplayScale();
            Set<Component> used = Collections.newSetFromMap(new IdentityHashMap<>());

            for (InlineComponentPlacement placement : layout.placements()) {
                Component component = placement.component();
                if (used.add(component)) {
                    if (component.getParent() != this) {
                        add(component);
                    }
                    if (component instanceof AbstractButton button) {
                        wireButtonAction(TextPane.this, button);
                    }

                    Dimension pref = component.getPreferredSize();
                    int prefW = Math.max(1, (int) Math.ceil(pref.getWidth()));
                    int prefH = Math.max(1, (int) Math.ceil(pref.getHeight()));
                    int baselineOffset = component.getBaseline(prefW, prefH);
                    double y = computeInlineComponentY(placement, prefH, baselineOffset);
                    int x = (int) Math.floor(placement.x() * scale);
                    int yPx = (int) Math.floor(y * scale);
                    int widthPx = Math.max(1, (int) Math.ceil(prefW * scale));
                    int heightPx = Math.max(1, (int) Math.ceil(prefH * scale));
                    component.setBounds(x, yPx, widthPx, heightPx);
                    component.setVisible(true);
                }

            }

            for (Component child : getComponents()) {
                if (!used.contains(child)) {
                    remove(child);
                }
            }

            appliedInlineLayout = layout;
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return Math.max(1, (int) Math.ceil(textFont.getFontData().height() * getDisplayScale()));
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            int lineHeight = getScrollableUnitIncrement(visibleRect, orientation, direction);
            return Math.max(lineHeight, visibleRect.height - lineHeight);
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return wrapText;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }
}
