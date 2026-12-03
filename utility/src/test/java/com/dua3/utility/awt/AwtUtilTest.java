package com.dua3.utility.awt;

import com.dua3.utility.data.Color;
import com.dua3.utility.data.RGBColor;
import com.dua3.utility.math.geometry.Path2f;
import com.dua3.utility.math.geometry.Scale2f;
import com.dua3.utility.math.geometry.Vector2f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.TextField;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.image.BufferedImage;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Tests for the AwtUtil class.
 * <p>
 * These tests focus on the utility methods without requiring a full GUI setup.
 * They run in headless mode and test the core functionality of the AwtUtil class.
 */
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class AwtUtilTest {

    /**
     * Test the setRenderingQualityHigh method.
     */
    @Test
    void testSetRenderingQualityHigh() {
        // Create a graphics context
        BufferedImage image = new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2d = image.createGraphics();
        g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_SPEED);

        // Set rendering quality high
        AwtUtil.setRenderingQualityHigh(g2d);
        assertEquals(RenderingHints.VALUE_RENDER_QUALITY, g2d.getRenderingHint(RenderingHints.KEY_RENDERING));

        // Clean up
        g2d.dispose();
    }

    @Test
    void testSetRenderingQualityHighSetsAllQualityHints() {
        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();

        try {
            AwtUtil.setRenderingQualityHigh(graphics);

            assertEquals(RenderingHints.VALUE_ANTIALIAS_ON, graphics.getRenderingHint(RenderingHints.KEY_ANTIALIASING));
            assertEquals(RenderingHints.VALUE_TEXT_ANTIALIAS_ON, graphics.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING));
            assertEquals(RenderingHints.VALUE_COLOR_RENDER_QUALITY, graphics.getRenderingHint(RenderingHints.KEY_COLOR_RENDERING));
            assertEquals(RenderingHints.VALUE_STROKE_NORMALIZE, graphics.getRenderingHint(RenderingHints.KEY_STROKE_CONTROL));
            assertEquals(RenderingHints.VALUE_ALPHA_INTERPOLATION_QUALITY, graphics.getRenderingHint(RenderingHints.KEY_ALPHA_INTERPOLATION));
            assertEquals(RenderingHints.VALUE_INTERPOLATION_BICUBIC, graphics.getRenderingHint(RenderingHints.KEY_INTERPOLATION));
        } finally {
            graphics.dispose();
        }
    }

    @Test
    void testGetDisplayScaleForUnrealizedComponent() {
        assumeTrue(!GraphicsEnvironment.isHeadless(), "Test requires a display");
        assertEquals(Scale2f.identity(), AwtUtil.getDisplayScale(new TextField()));
    }

    /**
     * Test the convert method for java.awt.Color to Color conversion.
     */
    @Test
    void testConvertAwtColorToColor() {
        // Test with opaque color
        java.awt.Color awtColor = new java.awt.Color(255, 0, 0);
        Color color = AwtUtil.convert(awtColor);
        RGBColor rgbColor = color.toRGBColor();
        assertEquals(255, rgbColor.r(), "Red component should match");
        assertEquals(0, rgbColor.g(), "Green component should match");
        assertEquals(0, rgbColor.b(), "Blue component should match");
        assertEquals(255, color.a(), "Alpha component should match");

        // Test with transparent color
        java.awt.Color awtColorWithAlpha = new java.awt.Color(255, 0, 0, 128);
        Color colorWithAlpha = AwtUtil.convert(awtColorWithAlpha);
        RGBColor rgbColorWithAlpha = colorWithAlpha.toRGBColor();
        assertEquals(255, rgbColorWithAlpha.r(), "Red component should match");
        assertEquals(0, rgbColorWithAlpha.g(), "Green component should match");
        assertEquals(0, rgbColorWithAlpha.b(), "Blue component should match");
        assertEquals(128, colorWithAlpha.a(), "Alpha component should match");
    }

    /**
     * Test the convert method for Color to java.awt.Color conversion.
     */
    @Test
    void testConvertColorToAwtColor() {
        // Test with opaque color
        Color color = new RGBColor(255, 0, 0);
        java.awt.Color awtColor = AwtUtil.convert(color);
        assertEquals(255, awtColor.getRed(), "Red component should match");
        assertEquals(0, awtColor.getGreen(), "Green component should match");
        assertEquals(0, awtColor.getBlue(), "Blue component should match");
        assertEquals(255, awtColor.getAlpha(), "Alpha component should match");

        // Test with transparent color
        Color colorWithAlpha = new RGBColor(255, 0, 0, 128);
        java.awt.Color awtColorWithAlpha = AwtUtil.convert(colorWithAlpha);
        assertEquals(255, awtColorWithAlpha.getRed(), "Red component should match");
        assertEquals(0, awtColorWithAlpha.getGreen(), "Green component should match");
        assertEquals(0, awtColorWithAlpha.getBlue(), "Blue component should match");
        assertEquals(128, awtColorWithAlpha.getAlpha(), "Alpha component should match");
    }

    /**
     * Test the convertToSwingPath method.
     */
    @Test
    void testConvertToSwingPath() {
        // Create a simple path with a move and a line
        Path2f path = Path2f.builder()
                .moveTo(10, 10)
                .lineTo(20, 20)
                .build();

        // Convert to Swing path
        Path2D swingPath = AwtUtil.convertToAwtPath(path);

        // We can't easily check the path points, but we can verify it's not null
        assertNotNull(swingPath, "Converted path should not be null");
    }

    @Test
    void testConvertToSwingPathPreservesCurvesAndClosePath() {
        Path2f path = Path2f.builder()
                .moveTo(10, 10)
                .lineTo(100, 10)
                .curveTo(new Vector2f(150, 50), new Vector2f(100, 100))
                .curveTo(new Vector2f(80, 120), new Vector2f(40, 120), new Vector2f(10, 100))
                .arcTo(new Vector2f(10, 10), new Vector2f(50, 50), 45, false, false)
                .closePath()
                .build();

        PathIterator iterator = AwtUtil.convertToAwtPath(path).getPathIterator(null);
        int moveCount = 0;
        int lineCount = 0;
        int quadCount = 0;
        int cubicCount = 0;
        int closeCount = 0;
        while (!iterator.isDone()) {
            switch (iterator.currentSegment(new float[6])) {
                case PathIterator.SEG_MOVETO -> moveCount++;
                case PathIterator.SEG_LINETO -> lineCount++;
                case PathIterator.SEG_QUADTO -> quadCount++;
                case PathIterator.SEG_CUBICTO -> cubicCount++;
                case PathIterator.SEG_CLOSE -> closeCount++;
                default -> throw new AssertionError("Unexpected path segment");
            }
            iterator.next();
        }

        assertEquals(2, moveCount, "The arc approximation starts a new subpath");
        assertEquals(1, lineCount);
        assertEquals(1, quadCount);
        assertTrue(cubicCount >= 2, "The cubic curve and arc should produce cubic segments");
        assertEquals(1, closeCount);
    }

    @Test
    void testClipboardOperationsAreSafeInHeadlessMode() {
        assertDoesNotThrow(() -> AwtUtil.copyToClipboard("text"));
        assertDoesNotThrow(() -> AwtUtil.copyToClipboard(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB)));
        assertDoesNotThrow(() -> AwtUtil.copyToClipboard(java.nio.file.Path.of("test.txt")));

        if (GraphicsEnvironment.isHeadless()) {
            assertTrue(AwtUtil.getStringFromClipboard().isEmpty());
            assertTrue(AwtUtil.getTextFromClipboard().isEmpty());
            assertTrue(AwtUtil.getImageFromClipboard().isEmpty());
            assertTrue(AwtUtil.getFilesFromClipboard().isEmpty());
        }
    }
}
