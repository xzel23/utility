package com.dua3.utility.fx.controls;

import com.dua3.utility.data.Color;
import com.dua3.utility.math.geometry.AffineTransformation2f;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Scale;
import javafx.stage.Screen;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TiledCanvasTest extends FxTestBase {
    @Test
    void tileBoundaryDoesNotBlendThroughToTheBackground() throws Exception {
        runOnFxThreadAndWait(() -> {
            double edge = TiledCanvas.maxLogicalTextureSize();
            TiledCanvas canvas = new TiledCanvas();
            canvas.resize(100, edge + 100);
            canvas.setPainter((graphics, bounds) -> {
                graphics.setFill(Color.WHITE);
                graphics.fillRect(0, 0, 50, (float) canvas.getHeight());
                graphics.setFill(Color.argb(0x80000000));
                graphics.fillRect(50, 0, 50, (float) canvas.getHeight());
            });
            Pane parent = new Pane(canvas);
            parent.setStyle("-fx-background-color: magenta");
            parent.setClip(new Rectangle(100, 100));
            Stage window = new Stage();
            window.setScene(new Scene(parent, 100, 100));
            window.show();
            try {
                assertSeamlessTiles(canvas, parent, window, edge, 1.0, 0.35);
                assertSeamlessTiles(canvas, parent, window, edge, 0.79, 0.65);
                assertSeamlessTiles(canvas, parent, window, edge, 0.5, 0.1);
                assertSeamlessTiles(canvas, parent, window, edge, 0.9, 0.9);
            } finally {
                window.close();
            }
        });
    }

    private static void assertSeamlessTiles(TiledCanvas canvas, Pane parent, Stage window, double edge,
                                            double scale, double pixelOffset) {
        double renderScaleX = window.getRenderScaleX();
        double renderScaleY = window.getRenderScaleY();
        canvas.getTransforms().setAll(new Scale(scale, scale));
        canvas.setLayoutY(50 - edge * scale + pixelOffset / renderScaleY);
        canvas.paint(new Rectangle2D(0, edge - 30, 100, 60));

        assertEquals(2, canvas.getChildrenUnmodifiable().size());
        var lowerTile = canvas.getChildrenUnmodifiable().stream().filter(tile -> tile.getLayoutY() > 0)
                .findFirst().orElseThrow();
        double clipY = lowerTile.getClip() instanceof Rectangle clip ? clip.getY() : 0;
        double deviceY = lowerTile.localToScene(0, clipY).getY() * renderScaleY;
        int boundary = (int) Math.round(deviceY);
        assertEquals(boundary, deviceY, 1.5e-3);

        SnapshotParameters params = new SnapshotParameters();
        params.setTransform(new Scale(renderScaleX, renderScaleY));
        var pixels = parent.snapshot(params, null).getPixelReader();
        int xWhite = (int) (25 * scale * renderScaleX);
        int xTranslucent = (int) (75 * scale * renderScaleX);
        int translucent = pixels.getArgb(xTranslucent, boundary - 3);
        assertTrue(translucent != 0xFFFF00FF && translucent != 0xFF000000);
        for (int y = boundary - 2; y <= boundary + 2; y++) {
            assertEquals(0xFFFFFFFF, pixels.getArgb(xWhite, y));
            assertEquals(translucent, pixels.getArgb(xTranslucent, y));
        }
    }

    @Test
    void tilesFollowTheViewportAndAccountForNodeScale() throws Exception {
        runOnFxThreadAndWait(() -> {
            TiledCanvas canvas = new TiledCanvas();
            canvas.resize(8000, 8000);
            canvas.setPainter((graphics, bounds) -> {
                graphics.setTransformation(AffineTransformation2f.identity());
                graphics.setFill(Color.BLACK);
                graphics.fillRect(6000, 6000, 100, 100);
            });
            StackPane parent = new StackPane(canvas);
            parent.setScaleX(2);
            parent.setScaleY(2);

            canvas.paint(new Rectangle2D(0, 0, 300, 300));
            assertEquals(1, canvas.getChildrenUnmodifiable().size());
            Canvas first = (Canvas) canvas.getChildrenUnmodifiable().getFirst();
            double outputScale = Math.ceil(Screen.getScreens().stream()
                    .mapToDouble(screen -> Math.max(screen.getOutputScaleX(), screen.getOutputScaleY()))
                    .max().orElse(1.0));
            assertTrue(first.getWidth() * outputScale * 2 <= TiledCanvas.MAX_TEXTURE_SIZE);
            assertTrue(first.getHeight() * outputScale * 2 <= TiledCanvas.MAX_TEXTURE_SIZE);

            canvas.paint(new Rectangle2D(6005, 6005, 20, 20));
            assertFalse(canvas.getChildrenUnmodifiable().contains(first));
            Canvas last = (Canvas) canvas.getChildrenUnmodifiable().getFirst();
            WritableImage image = last.snapshot(null, null);
            int x = (int) (6010 - last.getLayoutX());
            int y = (int) (6010 - last.getLayoutY());
            assertTrue(image.getPixelReader().getColor(x, y).getOpacity() > 0.9);
            assertTrue(image.getPixelReader().getColor(x, y).getBrightness() < 0.1);
        });
    }
}
