package com.dua3.utility.awt;

import com.dua3.utility.data.Color;
import com.dua3.utility.lang.LangUtil;
import com.dua3.utility.math.geometry.Rectangle2f;
import com.dua3.utility.text.Font;
import com.dua3.utility.text.FontData;
import com.dua3.utility.text.FontDef;
import com.dua3.utility.text.FontType;
import com.dua3.utility.text.FontUtil;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.Nullable;

import javax.swing.JLabel;
import java.awt.FontFormatException;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.font.FontRenderContext;
import java.awt.font.TextAttribute;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Utility class for getting font properties through AWT. This class should normally not be used directly by user code
 * as the functionality should be available in the {@link com.dua3.utility.text.TextUtil} utility class which
 * in turn uses this class via SPI (Java ServiceProvider interface).
 * See usage of {@link FontUtil} in {@link com.dua3.utility.text.TextUtil} for details.
 */
@SuppressWarnings("NumericCastThatLosesPrecision")
public final class AwtFontUtil implements FontUtil {
    private static final Logger LOG = LogManager.getLogger(AwtFontUtil.class);

    private static final String DEFAULT_FAMILY;
    private static final float DEFAULT_SIZE;
    private static final FontRenderContext METRICS_CONTEXT = new FontRenderContext(null, true, true);

    static {
        java.awt.Font font = new JLabel().getFont();
        DEFAULT_FAMILY = font.getFamily();
        DEFAULT_SIZE = font.getSize();
    }

    static {
        boolean isHeadless = GraphicsEnvironment.isHeadless();
        boolean isJavaAwtHeadless = Boolean.getBoolean("java.awt.headless");
        if (isHeadless && !isJavaAwtHeadless) {
            LOG.warn("The environment is headless, but the property java.awt.headless is not set to \"true\", expect problems!");
        }
        if (isJavaAwtHeadless) {
            LOG.debug("headless mode is enabled");
        }
    }

    private final Map<FontData, java.awt.Font> fontData2awtFont = new ConcurrentHashMap<>();
    private final Map<java.awt.Font, FontData> awtFont2FontData = new ConcurrentHashMap<>();

    private final Font defaultFont;
    private final Graphics2D graphics;

    private static java.awt.Font getAwtFont(List<String> families, float size, boolean bold, boolean italic, boolean underline, boolean strikethrough) {
        String family = families.stream().filter(FontList.ALL_FONTS::contains).findFirst().orElse(families.getFirst());
        Map<TextAttribute, Object> attributes = fontAttributes(size, bold, italic, underline, strikethrough);
        attributes.put(TextAttribute.FAMILY, family);
        return new java.awt.Font(attributes);
    }

    private static Map<TextAttribute, Object> fontAttributes(float size, boolean bold, boolean italic, boolean underline, boolean strikethrough) {
        Map<TextAttribute, Object> attributes = new HashMap<>();
        attributes.put(TextAttribute.SIZE, size);

        if (bold) attributes.put(TextAttribute.WEIGHT, TextAttribute.WEIGHT_BOLD);
        if (italic) attributes.put(TextAttribute.POSTURE, TextAttribute.POSTURE_OBLIQUE);
        if (underline) attributes.put(TextAttribute.UNDERLINE, TextAttribute.UNDERLINE_ON);
        if (strikethrough) attributes.put(TextAttribute.STRIKETHROUGH, TextAttribute.STRIKETHROUGH_ON);

        return attributes;
    }

    private static java.awt.Font getAwtFont(FontData font) {
        return getAwtFont(
                font.families(),
                font.size(),
                font.bold(),
                font.italic(),
                font.underline(),
                font.strikeThrough()
        );
    }

    private static final class SingletonHolder {
        private static final AwtFontUtil INSTANCE = new AwtFontUtil();
    }

    private AwtFontUtil() {
        graphics = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB_PRE).createGraphics();
        defaultFont = convert(getAwtFont(List.of(DEFAULT_FAMILY), DEFAULT_SIZE, false, false, false, false));
    }

    /**
     * Retrieves an instance of the AwtFontUtil class.
     *
     * @return an instance of AwtFontUtil
     */
    public static AwtFontUtil getInstance() {
        return SingletonHolder.INSTANCE;
    }

    /**
     * Calculate the string bounds of a text using the font passed as argument.
     *
     * @param text the text
     * @param font the font
     * @return the text's bounds (positioned at the origin)
     */
    public Rectangle2D stringBounds(CharSequence text, Font font) {
        java.awt.Font awtFont = convert(font);
        return stringBounds(text, awtFont);
    }

    /**
     * Calculate the string bounds of a text using the font passed as argument.
     *
     * @param text    the text
     * @param awtFont the font
     * @return the text's bounds (positioned at the origin)
     */
    @SuppressWarnings("MethodMayBeStatic")
    public Rectangle2D stringBounds(CharSequence text, java.awt.Font awtFont) {
        FontRenderContext frc = new FontRenderContext(awtFont.getTransform(), false, true);
        return awtFont.getStringBounds(text.toString(), frc);
    }

    /**
     * Calculate the string bounds of a text using the font passed as argument.
     *
     * @param text    the text
     * @param awtFont the font
     * @return the text's bounds (positioned at the origin)
     */
    public Rectangle2f getTextDimension(CharSequence text, java.awt.Font awtFont) {
        Rectangle2D r = stringBounds(text, awtFont);
        return new Rectangle2f((float) r.getX(), (float) r.getY(), (float) r.getWidth(), (float) r.getHeight());
    }

    /**
     * Calculate the height of a text using the font passed as argument.
     *
     * @param text    the text
     * @param awtFont the font
     * @return the text's bounds (positioned at the origin)
     */
    public double getTextHeight(CharSequence text, java.awt.Font awtFont) {
        return stringBounds(text, awtFont).getHeight();
    }

    /**
     * Calculate the width of a text using the font passed as argument.
     *
     * @param text    the text
     * @param awtFont the font
     * @return the text's bounds (positioned at the origin)
     */
    public double getTextWidth(CharSequence text, java.awt.Font awtFont) {
        return stringBounds(text, awtFont).getWidth();
    }

    @Override
    public Rectangle2f getTextDimension(CharSequence s, Font f) {
        Rectangle2D r = stringBounds(s, f);
        return new Rectangle2f((float) r.getX(), (float) r.getY(), (float) r.getWidth(), (float) r.getHeight());
    }

    @Override
    public double getTextHeight(CharSequence s, Font f) {
        return stringBounds(s, f).getHeight();
    }

    @Override
    public List<Font> loadFonts(InputStream in) throws IOException {
        try {
            java.awt.Font[] awtFonts = java.awt.Font.createFonts(in);
            return Arrays.stream(awtFonts).map(this::embeddedFont).toList();
        } catch (FontFormatException e) {
            throw new IOException(e);
        }
    }

    /**
     * Loads a PostScript Type 1 font, retaining its face when deriving other sizes or colors.
     *
     * @param in the stream containing the font program
     * @return the embedded font
     * @throws IOException if the font program cannot be read or is invalid
     */
    public Font loadType1Font(InputStream in) throws IOException {
        try {
            return embeddedFont(java.awt.Font.createFont(java.awt.Font.TYPE1_FONT, in));
        } catch (FontFormatException e) {
            throw new IOException(e);
        }
    }

    private Font embeddedFont(java.awt.Font face) {
        FontData data = getFontData(face, List.of(face.getFamily(Locale.ROOT)), false, false);
        return new EmbeddedFont(face, face, data, Color.BLACK, Color.TRANSPARENT_WHITE);
    }

    private static class FontList {
        // map containing all known font families as keys, with mapping family -> monospaced
        private static final Map<String, Boolean> AVAILABLE_FONTS;
        // alphabetically sorted list of all know font families
        private static final List<String> ALL_FONTS;
        // alphabetically sorted list of all know monospaced font families
        private static final List<String> MONOSPACE_FONTS;
        // alphabetically sorted list of all know proportional font families
        private static final List<String> PROPORTIONAL_FONTS;

        static {
            AVAILABLE_FONTS = Arrays.stream(GraphicsEnvironment.getLocalGraphicsEnvironment()
                            .getAvailableFontFamilyNames())
                    .collect(Collectors.toUnmodifiableMap(Function.identity(), FontList::isMonospaced, (a, b) -> b));
            ALL_FONTS = AVAILABLE_FONTS.keySet().stream().sorted().toList();
            MONOSPACE_FONTS = ALL_FONTS.stream().filter(AVAILABLE_FONTS::get).toList();
            PROPORTIONAL_FONTS = ALL_FONTS.stream().filter(Predicate.not(AVAILABLE_FONTS::get)).toList();
        }

        private static boolean isMonospaced(String family) {
            java.awt.Font font = new java.awt.Font(family, java.awt.Font.PLAIN, 14);
            return AwtFontUtil.isMonospaced(font);
        }
    }

    private static boolean isMonospaced(java.awt.Font font) {
        FontRenderContext frc = new FontRenderContext(font.getTransform(), false, true);
        return Objects.equals(font.getStringBounds("1 l", frc), font.getStringBounds("M_W", frc));
    }

    @Override
    public List<String> getFamilies(FontTypes types) {
        return switch (types) {
            case ALL -> FontList.ALL_FONTS;
            case MONOSPACED -> FontList.MONOSPACE_FONTS;
            case PROPORTIONAL -> FontList.PROPORTIONAL_FONTS;
        };
    }

    @Override
    public double getTextWidth(CharSequence s, Font f) {
        return stringBounds(s, f).getWidth();
    }

    /**
     * Converts a {@code Font} object into a {@code java.awt.Font} representation.
     *
     * @param font the {@code Font} object to be converted
     * @return the corresponding {@code java.awt.Font} instance
     */
    public java.awt.Font convert(Font font) {
        if (font instanceof EmbeddedFont embedded) {
            return embedded.awtFont;
        }
        return fontData2awtFont.computeIfAbsent(font.getFontData(), AwtFontUtil::getAwtFont);
    }

    /**
     * Converts a {@code java.awt.Font} object into a corresponding {@code Font} representation.
     *
     * @param awtFont the {@code java.awt.Font} object to be converted
     * @return the corresponding {@code Font} instance
     */
    public Font convert(java.awt.Font awtFont) {
        FontData fontData = awtFont2FontData.computeIfAbsent(awtFont, this::getFontData);
        fontData2awtFont.putIfAbsent(fontData, awtFont);
        return Font.getFont(fontData, Color.BLACK);
    }

    @Override
    public Font loadFontAs(InputStream in, Font font) throws IOException {
        try {
            java.awt.Font[] awtFonts = java.awt.Font.createFonts(in);
            LangUtil.check(awtFonts.length > 0, () -> new IOException("no font loaded"));
            java.awt.Font awtFont = awtFonts[0].deriveFont(font.getSizeInPoints());
            FontData loadedFont = getFontData(awtFont);
            fontData2awtFont.putIfAbsent(loadedFont, awtFont);
            awtFont2FontData.putIfAbsent(awtFont, loadedFont);
            return font;
        } catch (FontFormatException e) {
            throw new IOException(e);
        }
    }

    @Override
    @SuppressWarnings({"java:S2259", "java:S4449"}) // false positives
    public Font deriveFont(Font font, FontDef fontDef) {
        List<String> families = Objects.requireNonNullElseGet(fontDef.getFamilies(), font::getFamilies);
        float size = Objects.requireNonNullElseGet(fontDef.getSize(), font::getSizeInPoints);
        boolean bold = Objects.requireNonNullElseGet(fontDef.getBold(), font::isBold);
        boolean italic = Objects.requireNonNullElseGet(fontDef.getItalic(), font::isItalic);
        boolean underline = Objects.requireNonNullElseGet(fontDef.getUnderline(), font::isUnderline);
        boolean strikethrough = Objects.requireNonNullElseGet(fontDef.getStrikeThrough(), font::isStrikeThrough);
        Color color = Objects.requireNonNullElseGet(fontDef.getColor(), font::getColor);
        Color backgroundColor = Objects.requireNonNullElseGet(fontDef.getBackgroundColor(), font::getBackgroundColor);

        if (font instanceof EmbeddedFont embedded && families.equals(font.getFamilies())) {
            if (size == font.getSizeInPoints() && bold == font.isBold() && italic == font.isItalic()
                    && underline == font.isUnderline() && strikethrough == font.isStrikeThrough()) {
                return new EmbeddedFont(embedded.face, embedded.awtFont, font.getFontData(), color, backgroundColor);
            }
            java.awt.Font awtFont = embedded.face.deriveFont(fontAttributes(size, bold, italic, underline, strikethrough));
            FontData data = getFontData(awtFont, families, underline, strikethrough);
            return new EmbeddedFont(embedded.face, awtFont, data, color, backgroundColor);
        }

        Font baseFont = convert(getAwtFont(
                families,
                size,
                bold,
                italic,
                underline,
                strikethrough
        ));

        FontData fontData = FontData.get(
                families,
                size,
                baseFont.getType() == FontType.MONOSPACED,
                bold,
                italic,
                underline,
                strikethrough,
                baseFont.getAscent(),
                baseFont.getDescent(),
                baseFont.getHeight(),
                baseFont.getSpaceWidth(),
                baseFont.getUnderlineFontMetrics()
        );

        if (fontData.equals(baseFont.getFontData())
                && Objects.equals(color, baseFont.getColor())
                && Objects.equals(backgroundColor, baseFont.getBackgroundColor())) {
            return baseFont; // avoid creating unnecessary instance
        } else {
            return Font.getFont(fontData, color, backgroundColor);
        }
    }

    @Override
    public Font getDefaultFont() {
        return defaultFont;
    }

    private FontData getFontData(java.awt.Font awtFont) {
        return getFontData(awtFont, List.of(awtFont.getName()), false, false);
    }

    private FontData getFontData(java.awt.Font awtFont, List<String> families, boolean underline, boolean strikethrough) {
        float size = awtFont.getSize2D();

        // a sufficient large font size is needed for the fontmetrics because stringwidth() returns int values
        float vSize = 100.0f;
        float factor = size / vSize;

        boolean bold = awtFont.isBold();
        boolean monospaced = isMonospaced(awtFont);
        FontMetrics fontMetrics = graphics.getFontMetrics(awtFont.deriveFont(vSize));
        var lineMetrics = awtFont.getLineMetrics(" ", METRICS_CONTEXT);
        double underlineThickness = lineMetrics.getUnderlineThickness();
        // AWT centers its underline stroke on the offset reported by LineMetrics.
        double underlineOffset = lineMetrics.getUnderlineOffset() - underlineThickness / 2;
        return FontData.get(
                families,
                size,
                monospaced,
                bold,
                awtFont.isItalic(),
                underline,
                strikethrough,
                factor * fontMetrics.getAscent(),
                factor * fontMetrics.getDescent(),
                factor * fontMetrics.getHeight(),
                factor * fontMetrics.stringWidth(" "),
                new Font.UnderlineMetrics(underlineOffset, underlineThickness)
        );
    }

    private static final class EmbeddedFont extends Font {
        private final java.awt.Font face;
        private final java.awt.Font awtFont;

        private EmbeddedFont(java.awt.Font face, java.awt.Font awtFont, FontData data, Color color, Color backgroundColor) {
            super(data, color, backgroundColor);
            this.face = face;
            this.awtFont = awtFont;
        }

        @Override
        protected Font derive(FontDef fontDef) {
            return getInstance().deriveFont(this, fontDef);
        }

        @Override
        public boolean equals(@Nullable Object obj) {
            return obj instanceof EmbeddedFont other && face == other.face && super.equals(other);
        }

        @Override
        public int hashCode() {
            return 31 * super.hashCode() + System.identityHashCode(face);
        }
    }
}
