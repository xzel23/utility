package com.dua3.utility.fx.controls;

import com.dua3.utility.fx.FxGraphics;
import com.dua3.utility.ui.Graphics;
import javafx.beans.binding.Bindings;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Transform;
import javafx.stage.Screen;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * A JavaFX region that renders large canvas content as a set of retained
 * {@link Canvas} tiles. This is needed to avoid exceptions when the backing
 * texture exceeds the platform texture-size limit.
 * <p>
 * The canvas area is divided into tile-sized canvases so that no individual
 * backing texture exceeds the platform texture-size limit. Only tiles that
 * intersect the current viewport are retained as children; tiles outside the
 * viewport are discarded. This allows large logical drawing surfaces to be
 * displayed while limiting texture allocation to the visible area.
 * <p>
 * Painting is delegated to a caller-supplied painter. For each visible tile,
 * the painter receives a graphics context wrapper and the tile bounds in the
 * coordinate space of this tiled canvas. Tile bounds may include a small gutter
 * around the visible portion to reduce filtering artifacts and prevent seams
 * between adjacent tiles.
 * <p>
 * Tile placement is adjusted for the node transform and the current window
 * render scale when possible, aligning tile boundaries to device pixels. The
 * implementation also reacts to render-scale changes by repainting the current
 * viewport.
 * <p>
 * Instances are unmanaged and mouse transparent by default, making them suitable
 * as rendering layers whose size and position are controlled by their parent.
 */
public final class TiledCanvas extends Region {
    static final int MAX_TEXTURE_SIZE = 4096;

    private Map<TileKey, Canvas> tiles = Map.of();
    private Rectangle2D viewport = Rectangle2D.EMPTY;
    private @Nullable BiConsumer<Graphics, Rectangle2D> painter;
    private boolean dirty;
    private final ObservableValue<Point2D> renderScale = sceneProperty().flatMap(Scene::windowProperty)
            .flatMap(window -> Bindings.createObjectBinding(
                    () -> new Point2D(window.getRenderScaleX(), window.getRenderScaleY()),
                    window.renderScaleXProperty(), window.renderScaleYProperty()));

    /**
     * Creates an initially empty tiled canvas.
     */
    public TiledCanvas() {
        setManaged(false);
        setMouseTransparent(true);
        renderScale.addListener((obs, oldScale, newScale) -> {
            if (newScale != null) {
                paint(viewport);
            }
        });
    }

    /**
     * Sets the painter used for each visible tile.
     *
     * @param painter receives the graphics and the tile bounds in canvas coordinates
     */
    public void setPainter(BiConsumer<Graphics, Rectangle2D> painter) {
        this.painter = painter;
        dirty = true;
    }

    /**
     * Paints and retains tiles intersecting the viewport in canvas coordinates.
     *
     * @param viewport visible area in canvas coordinates
     */
    public void paint(Rectangle2D viewport) {
        this.viewport = viewport;
        var draw = painter;
        if (draw == null) {
            return;
        }

        var transform = getLocalToSceneTransform();
        double nodeScale = getNodeScale(transform);
        double edge = Math.max(1.0, Math.floor(maxLogicalTextureSize() / Math.max(1.0, nodeScale)));
        TileAxis horizontal = new TileAxis(0, edge, 0);
        TileAxis vertical = horizontal;
        Point2D scale = renderScale.getValue();
        double insetX = 0;
        double insetY = 0;
        if (scale != null && transform.isType2D() && transform.getMxy() == 0 && transform.getMyx() == 0
                && transform.getMxx() != 0 && transform.getMyy() != 0 && scale.getX() > 0 && scale.getY() > 0) {
            horizontal = TileAxis.align(edge, transform.getTx(), transform.getMxx(), scale.getX());
            vertical = TileAxis.align(edge, transform.getTy(), transform.getMyy(), scale.getY());
            // Avoid overlapping device-pixel clips when the software renderer rounds transformed bounds.
            insetX = horizontal.padding() > 0 ? 0.001 / Math.abs(transform.getMxx() * scale.getX()) : 0;
            insetY = vertical.padding() > 0 ? 0.001 / Math.abs(transform.getMyy() * scale.getY()) : 0;
        }
        double right = Math.min(getWidth(), viewport.getMaxX());
        double bottom = Math.min(getHeight(), viewport.getMaxY());
        double left = Math.max(0.0, viewport.getMinX());
        double top = Math.max(0.0, viewport.getMinY());
        Map<TileKey, Canvas> visible = new HashMap<>();
        for (double row = vertical.indexAt(top); top < bottom && vertical.start(row) < bottom; row++) {
            double y = vertical.start(row);
            double height = Math.min(getHeight(), vertical.start(row + 1)) - y;
            for (double column = horizontal.indexAt(left); left < right && horizontal.start(column) < right; column++) {
                double x = horizontal.start(column);
                double width = Math.min(getWidth(), horizontal.start(column + 1)) - x;
                double minX = Math.max(0, Math.floor(x - horizontal.padding()));
                double minY = Math.max(0, Math.floor(y - vertical.padding()));
                double maxX = Math.min(getWidth(), Math.ceil(x + width + horizontal.padding()));
                double maxY = Math.min(getHeight(), Math.ceil(y + height + vertical.padding()));
                Rectangle2D paintBounds = new Rectangle2D(minX, minY, maxX - minX, maxY - minY);
                TileKey key = new TileKey(column, row, paintBounds);
                Canvas tile = tiles.get(key);
                if (tile == null) {
                    tile = new Canvas(paintBounds.getWidth(), paintBounds.getHeight());
                    tile.relocate(minX, minY);
                    paintTile(tile, paintBounds, draw);
                } else if (dirty) {
                    paintTile(tile, paintBounds, draw);
                }
                double dx = Math.min(insetX, width / 4);
                double dy = Math.min(insetY, height / 4);
                double leftInset = x > 0 ? dx : 0;
                double topInset = y > 0 ? dy : 0;
                double rightInset = x + width < getWidth() ? dx : 0;
                double bottomInset = y + height < getHeight() ? dy : 0;
                clipTile(tile, x - minX + leftInset, y - minY + topInset,
                        width - leftInset - rightInset, height - topInset - bottomInset);
                visible.put(key, tile);
            }
        }
        if (!visible.equals(tiles)) {
            getChildren().setAll(visible.values());
            tiles = visible;
        }
        dirty = false;
    }

    /**
     * Computes the maximum scale factor applied by the linear portion of the specified transform.
     * The returned value accounts for scaling, rotation, and shear by using the largest singular
     * value of the transform matrix.
     *
     * @param transform the transform whose effective node scale is to be computed
     * @return the maximum scale factor applied by the transform in any direction
     */
    private static double getNodeScale(Transform transform) {
        double xScaleSquared = transform.getMxx() * transform.getMxx() + transform.getMyx() * transform.getMyx();
        double yScaleSquared = transform.getMxy() * transform.getMxy() + transform.getMyy() * transform.getMyy();
        double dot = transform.getMxx() * transform.getMxy() + transform.getMyx() * transform.getMyy();
        // The largest singular value bounds scaling in every direction, including shear.
        return Math.sqrt((xScaleSquared + yScaleSquared + Math.hypot(xScaleSquared - yScaleSquared, 2 * dot)) / 2);
    }

    /**
     * Computes the maximum logical texture size that can be used without exceeding
     * the platform texture-size limit at the highest rounded-up output scale of any
     * available screen.
     *
     * @return the maximum logical texture size, in canvas coordinate units
     */
    static double maxLogicalTextureSize() {
        // Prism backs nodes at the highest output scale of any screen, rounded up.
        double scale = Math.ceil(Screen.getScreens().stream()
                .mapToDouble(screen -> Math.max(screen.getOutputScaleX(), screen.getOutputScaleY()))
                .max().orElse(1.0));
        return Math.max(1.0, Math.floor(MAX_TEXTURE_SIZE / scale));
    }

    /**
     * Applies a rectangular clipping area to the specified tile, or clears the clip when the
     * requested area covers the entire tile.
     *
     * @param tile the canvas tile whose clip is to be updated
     * @param x the x-coordinate of the clipping rectangle
     * @param y the y-coordinate of the clipping rectangle
     * @param width the width of the clipping rectangle
     * @param height the height of the clipping rectangle
     */
    private static void clipTile(Canvas tile, double x, double y, double width, double height) {
        if (x == 0 && y == 0 && width == tile.getWidth() && height == tile.getHeight()) {
            tile.setClip(null);
        } else if (tile.getClip() instanceof Rectangle clip) {
            clip.setX(x);
            clip.setY(y);
            clip.setWidth(width);
            clip.setHeight(height);
        } else {
            tile.setClip(new Rectangle(x, y, width, height));
        }
    }

    /**
     * Identifies a retained canvas tile by its tile-grid position and the bounds used to
     * paint its contents.
     */
    private record TileKey(double column, double row, Rectangle2D paintBounds) {}

    /**
     * Describes one dimension of a tile grid aligned to device pixels.
     * <p>
     * Computes tile spacing and placement so adjacent tiles share pixel-aligned
     * boundaries, reducing filtering artifacts and preventing background bleed at
     * tile seams. Also tracks the additional gutter reserved around rendered tile
     * content for filtering and rounding safety.
     */
    private record TileAxis(double origin, double step, double padding) {
        private static TileAxis align(double maxEdge, double translation, double nodeScale, double renderScale) {
            double pixelScale = Math.abs(nodeScale) * renderScale;
            // Paint a gutter for texture filtering and reserve one more logical pixel on either side for rounding.
            double padding = Math.ceil(Math.max(1, 1 / pixelScale));
            double pixelsPerTile = Math.floor((maxEdge - 2 * (padding + 1)) * pixelScale);
            if (pixelsPerTile < 1.0) {
                return new TileAxis(0, maxEdge, 0);
            }
            // A shared boundary on a device pixel prevents JavaFX from blending the background through both tile edges.
            // Start the grid at or just before the outer edge so the first tile still fits in the texture budget.
            double originInPixels = translation * renderScale * Math.signum(nodeScale);
            double phase = originInPixels - Math.floor(originInPixels);
            return new TileAxis(-phase / pixelScale, pixelsPerTile / pixelScale, padding);
        }

        private double indexAt(double coordinate) {
            return Math.floor((coordinate - origin) / step);
        }

        private double start(double index) {
            return Math.max(0.0, origin + index * step);
        }
    }

    /**
     * Clears the specified canvas tile and repaints it using the supplied drawing callback.
     * The graphics context is translated so that drawing operations can use canvas
     * coordinates corresponding to the specified tile bounds.
     *
     * @param tile the canvas tile to clear and repaint
     * @param bounds the tile bounds in canvas coordinates
     * @param draw the drawing callback that receives a graphics wrapper and the tile bounds
     */
    private static void paintTile(Canvas tile, Rectangle2D bounds, BiConsumer<Graphics, Rectangle2D> draw) {
        GraphicsContext context = tile.getGraphicsContext2D();
        context.clearRect(0.0, 0.0, tile.getWidth(), tile.getHeight());
        context.save();
        context.translate(-bounds.getMinX(), -bounds.getMinY());
        try (Graphics graphics = new FxGraphics(tile)) {
            draw.accept(graphics, bounds);
        } finally {
            // FxGraphics saves its initial state, but does not restore it on close.
            context.restore();
            context.restore();
        }
    }
}
