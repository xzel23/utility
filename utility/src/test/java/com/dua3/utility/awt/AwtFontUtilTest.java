package com.dua3.utility.awt;

import com.dua3.utility.data.Color;
import com.dua3.utility.math.geometry.Rectangle2f;
import com.dua3.utility.text.Font;
import com.dua3.utility.text.FontData;
import com.dua3.utility.text.FontDef;
import com.dua3.utility.text.FontUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.awt.GraphicsEnvironment;
import java.awt.font.FontRenderContext;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.SequencedCollection;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the AwtFontUtil class.
 */
class AwtFontUtilTest {

    private AwtFontUtil fontUtil;
    private Font defaultFont;

    @BeforeEach
    void setUp() {
        fontUtil = AwtFontUtil.getInstance();
        defaultFont = fontUtil.getDefaultFont();
    }

    @Test
    void testGetInstance() {
        assertNotNull(fontUtil);
        // Test singleton pattern
        assertSame(fontUtil, AwtFontUtil.getInstance());
    }

    @Test
    void testGetDefaultFont() {
        assertNotNull(defaultFont);
    }

    @Test
    void testStringBounds() {
        String text = "Test String";
        java.awt.geom.Rectangle2D bounds = fontUtil.stringBounds(text, defaultFont);
        assertNotNull(bounds);
        assertTrue(bounds.getWidth() > 0);
        assertTrue(bounds.getHeight() > 0);
    }

    @Test
    void testGetTextDimension() {
        String text = "Test String";
        Rectangle2f dimension = fontUtil.getTextDimension(text, defaultFont);
        assertNotNull(dimension);
        assertTrue(dimension.width() > 0);
        assertTrue(dimension.height() > 0);
    }

    @Test
    void testGetTextHeight() {
        String text = "Test String";
        double height = fontUtil.getTextHeight(text, defaultFont);
        assertTrue(height > 0);
    }

    @Test
    void testGetTextWidth() {
        String text = "Test String";
        double width = fontUtil.getTextWidth(text, defaultFont);
        assertTrue(width > 0);
    }

    @Test
    void testGetUnderlineFontMetrics() {
        float size = 17.5f;
        // Converting supplied font data must not seed the cache for native font metrics.
        FontData supplied = FontData.get(defaultFont.getFamilies(), size, false, false, false, false, false,
                12, 4, 16, 4, new Font.UnderlineMetrics(5, 3));
        var nativeFont = fontUtil.convert(Font.getFont(supplied, Color.BLACK));
        var attributes = Map.of(TextAttribute.FONT, nativeFont, TextAttribute.UNDERLINE, TextAttribute.UNDERLINE_ON);
        var layout = new TextLayout(" ", attributes, new FontRenderContext(null, true, true));
        var underline = layout.getOutline(null).getBounds2D();

        Font font = fontUtil.deriveFont(defaultFont, FontDef.size(size));
        var metrics = font.getUnderlineFontMetrics();

        assertFalse(font.isUnderline());
        assertEquals(metrics, fontUtil.convert(nativeFont).getUnderlineFontMetrics());
        assertTrue(underline.getHeight() > 0);
        assertEquals(underline.getMinY(), metrics.offset(), 0.0001);
        assertEquals(underline.getHeight(), metrics.thickness(), 0.0001);
    }

    @Test
    void testGetFamilies() {
        SequencedCollection<String> families = fontUtil.getFamilies();

        assertNotNull(families);

        // Check if we have at least one font
        if (GraphicsEnvironment.isHeadless()) {
            // In headless mode, we might not have any fonts
            System.out.println("Running in headless mode, skipping font count assertions");
        } else {
            assertFalse(families.isEmpty(), "No fonts found");
        }

        // Test getFamilies with specific types
        SequencedCollection<String> monospacedFamilies = fontUtil.getFamilies(FontUtil.FontTypes.MONOSPACED);
        SequencedCollection<String> proportionalFamilies = fontUtil.getFamilies(FontUtil.FontTypes.PROPORTIONAL);

        assertNotNull(monospacedFamilies);
        assertNotNull(proportionalFamilies);
    }

    @Test
    void testConvert() {
        // Test convert from AWT Font to Font
        java.awt.Font awtFont = new java.awt.Font("Arial", java.awt.Font.PLAIN, 12);
        Font font = fontUtil.convert(awtFont);
        assertNotNull(font);

        // Test convert from Font to AWT Font
        java.awt.Font convertedAwtFont = fontUtil.convert(font);
        assertNotNull(convertedAwtFont);
    }

    @Test
    void testDeriveFont() {
        // Create a font definition with different properties
        FontDef fontDef = new FontDef();
        fontDef.setFamily("Arial");
        fontDef.setSize(16.0f);
        fontDef.setBold(true);
        fontDef.setItalic(true);
        fontDef.setUnderline(true);
        fontDef.setStrikeThrough(true);
        fontDef.setColor(com.dua3.utility.data.Color.RED);
        fontDef.setBackgroundColor(com.dua3.utility.data.Color.YELLOW);

        // Derive a new font from the default font
        Font derivedFont = fontUtil.deriveFont(defaultFont, fontDef);

        assertNotNull(derivedFont);
        assertEquals(16.0f, derivedFont.getSizeInPoints(), 0.001);
        assertTrue(derivedFont.isBold());
        assertTrue(derivedFont.isItalic());
        assertTrue(derivedFont.isUnderline());
        assertTrue(derivedFont.isStrikeThrough());
        assertEquals(com.dua3.utility.data.Color.RED, derivedFont.getColor());
        assertEquals(com.dua3.utility.data.Color.YELLOW, derivedFont.getBackgroundColor());
    }

    @Test
    void testGetTextDimensionForAwtFont() {
        java.awt.Font awtFont = fontUtil.convert(defaultFont);
        String text = "Test String";

        Rectangle2f dimension = fontUtil.getTextDimension(text, awtFont);
        assertNotNull(dimension);
        assertTrue(dimension.width() > 0);
        assertTrue(dimension.height() > 0);

        double width = fontUtil.getTextWidth(text, awtFont);
        double height = fontUtil.getTextHeight(text, awtFont);
        assertTrue(width > 0);
        assertTrue(height > 0);
    }

    @Test
    void testGetTextDimension_RichText() {
        com.dua3.utility.text.RichText rt = com.dua3.utility.text.RichText.valueOf("Hello World");
        Rectangle2f dimension = fontUtil.getTextDimension(rt, defaultFont);
        assertNotNull(dimension);
        assertTrue(dimension.width() > 0);
        assertTrue(dimension.height() > 0);
    }

    // Note: getFontData is a private method, so we test it indirectly through convert
    @Test
    void testConvertFontProperties() {
        java.awt.Font awtFont = new java.awt.Font("Arial", java.awt.Font.PLAIN, 12);
        Font font = fontUtil.convert(awtFont);

        assertNotNull(font);
        assertEquals(12.0f, font.getSizeInPoints(), 0.001);
        assertFalse(font.isBold());
        assertFalse(font.isItalic());

        // Test with bold and italic
        java.awt.Font boldItalicFont = new java.awt.Font("Arial", java.awt.Font.BOLD | java.awt.Font.ITALIC, 14);
        Font boldItalicConverted = fontUtil.convert(boldItalicFont);

        assertNotNull(boldItalicConverted);
        assertEquals(14.0f, boldItalicConverted.getSizeInPoints(), 0.001);
        assertTrue(boldItalicConverted.isBold());
        assertTrue(boldItalicConverted.isItalic());
    }

    @Test
    void testLoadFonts() throws Exception {
        try (InputStream in = AwtFontUtilTest.class.getResourceAsStream("NotoSansCJK-Regular.ttc")) {
            List<Font> fonts = fontUtil.loadFonts(in);
            assertEquals(10, fonts.size());
        }
    }

    @Test
    void testLoadFontAs() throws Exception {
        try (InputStream in = AwtFontUtilTest.class.getResourceAsStream("bitstream_vera_sans/Vera.ttf")) {
            Font font = fontUtil.loadFontAs(in, defaultFont);
            assertNotNull(font);
            assertEquals(defaultFont.fontspec(), font.fontspec());
        }
    }
}
