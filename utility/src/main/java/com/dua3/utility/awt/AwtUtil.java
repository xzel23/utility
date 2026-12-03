// Copyright (c) 2019 Axel Howind
//
// This software is released under the MIT License.
// https://opensource.org/licenses/MIT

package com.dua3.utility.awt;

import com.dua3.utility.data.Color;
import com.dua3.utility.data.RGBColor;
import com.dua3.utility.math.geometry.Arc2f;
import com.dua3.utility.math.geometry.ClosePath2f;
import com.dua3.utility.math.geometry.Curve2f;
import com.dua3.utility.math.geometry.Line2f;
import com.dua3.utility.math.geometry.MoveTo2f;
import com.dua3.utility.math.geometry.Path2f;
import com.dua3.utility.math.geometry.Scale2f;
import com.dua3.utility.math.geometry.Vector2f;
import com.dua3.utility.text.HtmlConverter;
import com.dua3.utility.text.RichText;
import com.dua3.utility.text.RtfConverter;
import com.dua3.utility.text.ToRichText;
import com.dua3.utility.ui.Graphics;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.Nullable;

import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsEnvironment;
import java.awt.HeadlessException;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.ClipboardOwner;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Utility methods for AWT.
 */
@SuppressWarnings("NumericCastThatLosesPrecision")
public final class AwtUtil {
    /**
     * Logger instance.
     */
    private static final Logger LOG = LogManager.getLogger(AwtUtil.class);

    private static final ClipboardOwner NO_OP_CLIPBOARD_OWNER = (clipboard, contents) -> {};
    private static final DataFlavor RTF_STRING_FLAVOR = new DataFlavor("text/rtf", "RTF");
    private static final DataFlavor HTML_STRING_FLAVOR = new DataFlavor("text/html", "HTML");
    private static final String COULD_NOT_SET_CLIPBOARD_CONTENTS = "could not set clipboard contents";
    private static final String COULD_NOT_GET_CLIPBOARD_CONTENTS = "could not get clipboard contents";

    static {
        boolean isHeadless = GraphicsEnvironment.isHeadless();
        @SuppressWarnings("AccessOfSystemProperties")
        boolean isJavaAwtHeadless = Boolean.getBoolean("java.awt.headless");
        if (isHeadless) {
            LOG.warn("No GraphicsEnvironment!");
        }
        if (isJavaAwtHeadless) {
            LOG.warn("Headless mode is enabled!");
        }
    }

    // Utility class, should not be instantiated
    private AwtUtil() { /* utility class */ }

    /**
     * Retrieves the display scale of a given {@code Component}.
     *
     * @param component the component for which to retrieve the display scale
     * @return the display scale of the component, or the default scale if no {@link GraphicsConfiguration} is set
     * for the component
     */
    public static Scale2f getDisplayScale(Component component) {
        GraphicsConfiguration conf = component.getGraphicsConfiguration();
        return conf == null ? Scale2f.identity() : getDisplayScale(conf);
    }

    /**
     * Returns the display scale factor of the given GraphicsConfiguration.
     *
     * @param conf the GraphicsConfiguration to retrieve the display scale factor from
     * @return the display scale
     */
    public static Scale2f getDisplayScale(GraphicsConfiguration conf) {
        AffineTransform defaultTransform = conf.getDefaultTransform();
        return new Scale2f((float) defaultTransform.getScaleX(), (float) defaultTransform.getScaleY());
    }

    /**
     * Copy rich text to the clipboard.
     *
     * @param csq the text
     */
    public static void copyToClipboard(CharSequence csq) {
        try {
            Clipboard clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
            clipboard.setContents(createTextClipboardTransferable(csq), NO_OP_CLIPBOARD_OWNER);
        } catch (HeadlessException e) {
            LOG.warn(COULD_NOT_SET_CLIPBOARD_CONTENTS, e);
        }
    }

    /**
     * Copy image to clipboard.
     *
     * @param image the image
     */
    public static void copyToClipboard(BufferedImage image) {
        try {
            Clipboard clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
            clipboard.setContents(new ImageTransferable(image), NO_OP_CLIPBOARD_OWNER);
        } catch (HeadlessException e) {
            LOG.warn(COULD_NOT_SET_CLIPBOARD_CONTENTS, e);
        }
    }

    /**
     * Copy file/folder to clipboard.
     *
     * @param path the path to the file/folder to copy to the clipboard
     */
    public static void copyToClipboard(Path path) {
        copyToClipboard(List.of(path));
    }

    /**
     * Copy files/folders to clipboard.
     *
     * @param paths the list of paths to copy to the clipboard
     */
    public static void copyToClipboard(Collection<? extends Path> paths) {
        try {
            Clipboard clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
            List<File> files = new ArrayList<>(paths.size());
            for (Path path : paths) {
                files.add(path.toAbsolutePath().toFile());
            }
            clipboard.setContents(new FileListTransferable(files), NO_OP_CLIPBOARD_OWNER);
        } catch (HeadlessException e) {
            LOG.warn(COULD_NOT_SET_CLIPBOARD_CONTENTS, e);
        }
    }

    /**
     * Retrieves a string from the system clipboard, if available.
     * Attempts to access the clipboard contents and checks if the data can
     * be interpreted as a string.
     *
     * @return an {@code Optional} containing the string from the clipboard if present and accessible;
     *         otherwise, an empty {@code Optional}.
     */
    public static Optional<String> getStringFromClipboard() {
        try {
            Clipboard clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
            Transferable transferable = clipboard.getContents(null);
            return getTransferDataAsString(transferable, DataFlavor.stringFlavor);
        } catch (HeadlessException e) {
            LOG.warn(COULD_NOT_GET_CLIPBOARD_CONTENTS, e);
            return Optional.empty();
        }
    }

    /**
     * Retrieves text content from the system clipboard. The method first attempts to fetch RTF-formatted
     * text from the clipboard. If RTF content is available, it is converted to a RichText instance and returned.
     * If RTF content is not present, it falls back to retrieving plain text from the clipboard,
     * ensuring a RichText instance is returned with either the retrieved string or an empty string if no text is available.
     *
     * @return an Optional containing a RichText instance with the clipboard's content,
     *         or an Optional with an empty RichText if no text is available in the clipboard.
     */
    public static Optional<RichText> getTextFromClipboard() {
        try {
            Clipboard clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
            Transferable transferable = clipboard.getContents(null);

            if (transferable != null) {
                Optional<String> rtfString = getTransferDataAsString(transferable, RTF_STRING_FLAVOR);
                if (rtfString.isPresent()) {
                    Optional<RtfConverter> rtfConverter = RtfConverter.get();
                    if (rtfConverter.isPresent()) {
                        return Optional.of(rtfConverter.get().toRichText(rtfString.get()));
                    }
                }
            }

            return Optional.of(RichText.valueOf(getStringFromClipboard().orElse("")));
        } catch (HeadlessException e) {
            LOG.warn(COULD_NOT_GET_CLIPBOARD_CONTENTS, e);
            return Optional.empty();
        }
    }

    /**
     * Retrieves an image from the system clipboard if one is available.
     *
     * @return an {@code Optional} containing the image if the clipboard contains an image,
     *         or an empty {@code Optional} if no image is present in the clipboard.
     */
    public static Optional<BufferedImage> getImageFromClipboard() {
        try {
            Clipboard clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
            Transferable transferable = clipboard.getContents(null);
            if (transferable != null
                    && transferable.isDataFlavorSupported(DataFlavor.imageFlavor)
                    && transferable.getTransferData(DataFlavor.imageFlavor) instanceof Image image) {
                return Optional.of(toBufferedImage(image));
            }
        } catch (HeadlessException | IOException | UnsupportedFlavorException e) {
            LOG.warn(COULD_NOT_GET_CLIPBOARD_CONTENTS, e);
        }
        return Optional.empty();
    }

    /**
     * Retrieves a collection of file paths from the system clipboard.
     * If the clipboard contains files, their paths are returned as a collection.
     * Otherwise, an empty collection is returned.
     *
     * @return A collection of file paths retrieved from the clipboard or an empty collection
     *         if no files are present on the clipboard.
     */
    public static Collection<Path> getFilesFromClipboard() {
        try {
            Clipboard clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
            Transferable transferable = clipboard.getContents(null);
            if (transferable != null && transferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                Object data = transferable.getTransferData(DataFlavor.javaFileListFlavor);
                if (data instanceof Collection<?> files) {
                    List<Path> paths = new ArrayList<>();
                    for (Object file : files) {
                        if (file instanceof File f) {
                            paths.add(f.toPath());
                        }
                    }
                    return paths;
                }
            }
        } catch (HeadlessException | IOException | UnsupportedFlavorException e) {
            LOG.warn(COULD_NOT_GET_CLIPBOARD_CONTENTS, e);
        }
        return List.of();
    }

    private static Transferable createTextClipboardTransferable(CharSequence csq) {
        Map<DataFlavor, Object> data = new LinkedHashMap<>();
        data.put(DataFlavor.stringFlavor, csq.toString());

        if (csq instanceof ToRichText text) {
            RtfConverter.get().ifPresent(rtfConverter -> data.put(RTF_STRING_FLAVOR, rtfConverter.convert(text)));

            HtmlConverter htmlConverter = HtmlConverter.create(
                    HtmlConverter.useCss(false),
                    HtmlConverter.convertLineBreaksTo("<br>\n")
            );
            data.put(HTML_STRING_FLAVOR, htmlConverter.convert(text));
        }

        return new MultiFlavorTransferable(data);
    }

    private static Optional<String> getTransferDataAsString(@Nullable Transferable transferable, DataFlavor flavor) {
        if (transferable == null || !transferable.isDataFlavorSupported(flavor)) {
            return Optional.empty();
        }
        try {
            Object data = transferable.getTransferData(flavor);
            return switch (data) {
                case String s -> Optional.of(s);
                case ByteArrayInputStream bais -> Optional.of(new String(bais.readAllBytes(), StandardCharsets.UTF_8));
                default -> Optional.empty();
            };
        } catch (IOException | UnsupportedFlavorException e) {
            LOG.warn("could not read clipboard data for flavor {}", flavor, e);
            return Optional.empty();
        }
    }

    private static BufferedImage toBufferedImage(Image image) {
        if (image instanceof BufferedImage bufferedImage) {
            return bufferedImage;
        }

        int width = Math.max(1, image.getWidth(null));
        int height = Math.max(1, image.getHeight(null));
        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = result.createGraphics();
        try {
            g2.drawImage(image, 0, 0, null);
        } finally {
            g2.dispose();
        }
        return result;
    }

    /**
     * Convert java.awt.Color to Color.
     *
     * @param color java.awt.Color to be converted
     * @return Color
     */
    public static Color convert(java.awt.Color color) {
        return new RGBColor(color.getRed(), color.getGreen(), color.getBlue(), color.getAlpha());
    }

    /**
     * Convert Color to java.awt.Color.
     *
     * @param color Color to be converted
     * @return java.awt.Color
     */
    public static java.awt.Color convert(Color color) {
        return new java.awt.Color(color.argb(), color.a() != 0xff);
    }

    /**
     * Converts a {@link Path2f} object to a {@link Path2D}.
     *
     * @param path the Path2f object containing segments to be converted to a JavaFX Path
     * @return a JavaFX Path object representing the equivalent structure of the input Path2f
     * @throws IllegalArgumentException if an unsupported segment type or unsupported number of control points is encountered
     */
    public static Path2D convertToAwtPath(Path2f path) {
        Path2D awtPath = new Path2D.Float();
        path.segments().forEach(segment -> {
            switch (segment) {
                case MoveTo2f s -> awtPath.moveTo(s.end().x(), s.end().y());
                case Line2f s -> awtPath.lineTo(s.end().x(), s.end().y());
                case Curve2f s -> {
                    int n = s.numberOfControls();
                    switch (n) {
                        case 3 -> awtPath.quadTo(
                                s.control(1).x(), s.control(1).y(),
                                s.control(2).x(), s.control(2).y()
                        );
                        case 4 -> awtPath.curveTo(
                                s.control(1).x(), s.control(1).y(),
                                s.control(2).x(), s.control(2).y(),
                                s.control(3).x(), s.control(3).y()
                        );
                        default -> throw new IllegalArgumentException("Unsupported number of control points: " + n);
                    }
                }
                case Arc2f s -> {
                    Consumer<Vector2f[]> generateBezierSegment = points -> {
                        assert points.length == 3;
                        awtPath.curveTo(
                                points[0].x(), points[0].y(),
                                points[1].x(), points[1].y(),
                                points[2].x(), points[2].y()
                        );
                    };
                    Graphics.approximateArc(s, p -> awtPath.moveTo(p.x(), p.y()), generateBezierSegment);
                }
                case ClosePath2f c -> awtPath.closePath();
                default ->
                        throw new IllegalArgumentException("Unsupported segment type: " + segment.getClass().getName());
            }
        });
        return awtPath;
    }

    /**
     * Configures the rendering quality settings for a Graphics2D object to enhance visual quality.
     *
     * @param g2d the Graphics2D object whose rendering settings are to be configured
     */
    public static void setRenderingQualityHigh(Graphics2D g2d) {
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2d.setRenderingHint(RenderingHints.KEY_COLOR_RENDERING, RenderingHints.VALUE_COLOR_RENDER_QUALITY);
        g2d.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_NORMALIZE);
        g2d.setRenderingHint(RenderingHints.KEY_ALPHA_INTERPOLATION, RenderingHints.VALUE_ALPHA_INTERPOLATION_QUALITY);
        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g2d.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    }

    private static final class MultiFlavorTransferable implements Transferable {
        private final Map<DataFlavor, Object> dataByFlavor;

        private MultiFlavorTransferable(Map<DataFlavor, Object> dataByFlavor) {
            this.dataByFlavor = Map.copyOf(dataByFlavor);
        }

        @Override
        public DataFlavor[] getTransferDataFlavors() {
            return dataByFlavor.keySet().toArray(DataFlavor[]::new);
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor flavor) {
            return dataByFlavor.containsKey(flavor);
        }

        @Override
        public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
            if (!isDataFlavorSupported(flavor)) {
                throw new UnsupportedFlavorException(flavor);
            }
            return dataByFlavor.get(flavor);
        }
    }

    private static final class ImageTransferable implements Transferable {
        private final BufferedImage image;

        private ImageTransferable(BufferedImage image) {
            this.image = image;
        }

        @Override
        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[]{DataFlavor.imageFlavor};
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor flavor) {
            return DataFlavor.imageFlavor.equals(flavor);
        }

        @Override
        public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
            if (!isDataFlavorSupported(flavor)) {
                throw new UnsupportedFlavorException(flavor);
            }
            return image;
        }
    }

    private static final class FileListTransferable implements Transferable {
        private final List<File> files;

        private FileListTransferable(List<File> files) {
            this.files = List.copyOf(files);
        }

        @Override
        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[]{DataFlavor.javaFileListFlavor};
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor flavor) {
            return DataFlavor.javaFileListFlavor.equals(flavor);
        }

        @Override
        public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
            if (!isDataFlavorSupported(flavor)) {
                throw new UnsupportedFlavorException(flavor);
            }
            return files;
        }
    }

}
