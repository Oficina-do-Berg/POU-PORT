package android.graphics;

import android.content.res.AssetManager;
import java.awt.Font;
import java.awt.FontFormatException;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Typeface backed by Java AWT {@link Font}, supporting TrueType assets such as {@code assets/fonts/Pou.ttf}.
 */
public class Typeface {
    public static final int NORMAL = 0;
    public static final int BOLD = 1;
    public static final int ITALIC = 2;
    public static final int BOLD_ITALIC = 3;

    public static final Typeface DEFAULT = new Typeface(new Font(Font.SANS_SERIF, Font.PLAIN, 12), NORMAL);
    public static final Typeface DEFAULT_BOLD = new Typeface(new Font(Font.SANS_SERIF, Font.BOLD, 12), BOLD);
    public static final Typeface SANS_SERIF = DEFAULT;
    public static final Typeface SERIF = new Typeface(new Font(Font.SERIF, Font.PLAIN, 12), NORMAL);
    public static final Typeface MONOSPACE = new Typeface(new Font(Font.MONOSPACED, Font.PLAIN, 12), NORMAL);

    private static final Map<String, Typeface> ASSET_CACHE = new ConcurrentHashMap<>();

    private final Font baseFont;
    private final int style;

    private Typeface(Font baseFont, int style) {
        this.baseFont = baseFont;
        this.style = style & BOLD_ITALIC;
    }

    public static Typeface defaultFromStyle(int style) {
        return switch (style & BOLD_ITALIC) {
            case BOLD -> DEFAULT_BOLD;
            case ITALIC -> create(DEFAULT, ITALIC);
            case BOLD_ITALIC -> create(DEFAULT, BOLD_ITALIC);
            default -> DEFAULT;
        };
    }

    public static Typeface create(String familyName, int style) {
        if (familyName == null || familyName.isEmpty()) {
            return defaultFromStyle(style);
        }
        String awtFamily = switch (familyName.toLowerCase()) {
            case "sans-serif", "sans", "helvetica", "arial" -> Font.SANS_SERIF;
            case "serif", "times", "times new roman" -> Font.SERIF;
            case "monospace", "mono", "courier", "courier new" -> Font.MONOSPACED;
            default -> familyName;
        };
        int cleanStyle = style & BOLD_ITALIC;
        return new Typeface(new Font(awtFamily, toAwtStyle(cleanStyle), 12), cleanStyle);
    }

    public static Typeface create(Typeface family, int style) {
        int cleanStyle = style & BOLD_ITALIC;
        Typeface base = (family != null) ? family : DEFAULT;
        if (base.style == cleanStyle) {
            return base;
        }
        return new Typeface(base.baseFont.deriveFont(toAwtStyle(cleanStyle)), cleanStyle);
    }

    public static Typeface createFromAsset(AssetManager mgr, String path) {
        if (mgr == null || path == null) {
            throw new RuntimeException("Font asset not found " + path);
        }
        String key = System.identityHashCode(mgr) + ":" + path;
        Typeface cached = ASSET_CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        try (InputStream is = mgr.open(path)) {
            Font font = Font.createFont(Font.TRUETYPE_FONT, is);
            Typeface tf = new Typeface(font, NORMAL);
            ASSET_CACHE.putIfAbsent(key, tf);
            return tf;
        } catch (IOException | FontFormatException e) {
            throw new RuntimeException("Font asset not found " + path, e);
        }
    }

    public static Typeface createFromFile(File path) {
        if (path == null) {
            throw new RuntimeException("Font file path is null");
        }
        try (FileInputStream fis = new FileInputStream(path)) {
            Font font = Font.createFont(Font.TRUETYPE_FONT, fis);
            return new Typeface(font, NORMAL);
        } catch (IOException | FontFormatException e) {
            throw new RuntimeException("Font file not found " + path, e);
        }
    }

    public static Typeface createFromFile(String path) {
        if (path == null) {
            throw new RuntimeException("Font path is null");
        }
        return createFromFile(new File(path));
    }

    public int getStyle() {
        return style;
    }

    public final boolean isBold() {
        return (style & BOLD) != 0;
    }

    public final boolean isItalic() {
        return (style & ITALIC) != 0;
    }

    Font getAwtFont(float size) {
        return baseFont.deriveFont(size);
    }

    private static int toAwtStyle(int style) {
        int awt = Font.PLAIN;
        if ((style & BOLD) != 0) awt |= Font.BOLD;
        if ((style & ITALIC) != 0) awt |= Font.ITALIC;
        return awt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Typeface that)) return false;
        return style == that.style && Objects.equals(baseFont, that.baseFont);
    }

    @Override
    public int hashCode() {
        return 31 * Objects.hashCode(baseFont) + style;
    }
}
