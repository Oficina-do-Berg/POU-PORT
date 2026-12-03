package android.content.res;

import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import pou.pc.core.PouRuntimeConfig;
import pou.pc.res.ArscTable;
import pou.pc.res.BinaryXmlParser;
import pou.pc.res.ResValue;
import pou.pc.res.XmlNode;

/**
 * Android {@link Resources} wired directly to {@link ArscTable} and APK {@code res/} assets,
 * supporting locale-aware {@link #getString(int)}, {@link #getIdentifier}, {@link #openRawResource},
 * {@link #getXml}, and {@link #getDisplayMetrics}.
 */
public class Resources {

    public static class NotFoundException extends RuntimeException {
        public NotFoundException() {
            super();
        }

        public NotFoundException(String name) {
            super(name);
        }

        public NotFoundException(String name, Throwable cause) {
            super(name, cause);
        }
    }

    public final class Theme {
        public TypedArray obtainStyledAttributes(AttributeSet set, int[] attrs, int defStyleAttr, int defStyleRes) {
            return new TypedArray();
        }

        public void applyStyle(int resId, boolean force) {}
    }

    private final PouRuntimeConfig runtimeConfig;
    private final AssetManager assets;
    private final DisplayMetrics displayMetrics = new DisplayMetrics();
    private Configuration configuration = new Configuration();
    private final Theme theme = new Theme();
    private ArscTable explicitArsc;

    public Resources() {
        this(PouRuntimeConfig.getDefault());
    }

    public Resources(PouRuntimeConfig runtimeConfig) {
        this(runtimeConfig, new AssetManager(runtimeConfig));
    }

    public Resources(PouRuntimeConfig runtimeConfig, AssetManager assets) {
        this.runtimeConfig = Objects.requireNonNull(runtimeConfig, "runtimeConfig");
        this.assets = assets != null ? assets : new AssetManager(runtimeConfig);
        this.configuration.setLocale(runtimeConfig.getLocale());
        runtimeConfig.populateDisplayMetrics(displayMetrics);
    }

    public Resources(AssetManager assets, DisplayMetrics metrics, Configuration config) {
        this.runtimeConfig = PouRuntimeConfig.getDefault();
        this.assets = assets != null ? assets : new AssetManager(runtimeConfig);
        if (metrics != null) {
            this.displayMetrics.setTo(metrics);
        } else {
            this.runtimeConfig.populateDisplayMetrics(this.displayMetrics);
        }
        if (config != null) {
            this.configuration = new Configuration(config);
        }
    }

    public void setArscTable(ArscTable table) {
        this.explicitArsc = table;
    }

    public ArscTable getArscTable() {
        return explicitArsc != null ? explicitArsc : runtimeConfig.getArscTable();
    }

    public PouRuntimeConfig getRuntimeConfig() {
        return runtimeConfig;
    }

    public AssetManager getAssets() {
        return assets;
    }

    public Theme getTheme() {
        return theme;
    }

    public Theme newTheme() {
        return new Theme();
    }

    public DisplayMetrics getDisplayMetrics() {
        runtimeConfig.populateDisplayMetrics(displayMetrics);
        return displayMetrics;
    }

    public Configuration getConfiguration() {
        return configuration;
    }

    public void updateConfiguration(Configuration config, DisplayMetrics metrics) {
        if (config != null) {
            this.configuration = new Configuration(config);
            if (config.locale != null) {
                runtimeConfig.setLocale(config.locale);
            }
        }
        if (metrics != null) {
            this.displayMetrics.setTo(metrics);
        }
    }

    private Locale activeLocale() {
        return configuration != null && configuration.locale != null
                ? configuration.locale
                : runtimeConfig.getLocale();
    }

    private ArscTable requireArsc(int id) {
        ArscTable table = getArscTable();
        if (table == null) {
            throw new NotFoundException(String.format("Resource table not loaded for 0x%08x", id));
        }
        return table;
    }

    public String getString(int id) {
        if (id == 0) {
            throw new NotFoundException("Resource ID #0x0");
        }
        ArscTable table = requireArsc(id);
        String value = table.getString(id, activeLocale());
        if (value == null) {
            throw new NotFoundException(String.format("String resource ID #0x%08x", id));
        }
        return value;
    }

    public CharSequence getText(int id) {
        return getString(id);
    }

    public int getIdentifier(String name, String defType, String defPackage) {
        ArscTable table = getArscTable();
        if (table == null || name == null || name.isEmpty()) {
            return 0;
        }
        return table.getIdentifier(name, defType, defPackage);
    }

    public InputStream openRawResource(int id) {
        if (id == 0) {
            throw new NotFoundException("Resource ID #0x0");
        }
        ArscTable table = requireArsc(id);
        String filePath = table.getFilePath(id, activeLocale(), Math.max(160, displayMetrics.densityDpi));
        if (filePath == null || filePath.isBlank()) {
            throw new NotFoundException(String.format("Raw resource file path not found for #0x%08x", id));
        }
        try {
            return runtimeConfig.openApkEntry(filePath);
        } catch (IOException e) {
            throw new NotFoundException(
                    String.format("Failed opening raw resource #0x%08x (%s): %s", id, filePath, e.getMessage()), e);
        }
    }

    public XmlResourceParser getXml(int id) {
        ArscTable table = requireArsc(id);
        String filePath = table.getFilePath(id, activeLocale(), Math.max(160, displayMetrics.densityDpi));
        if (filePath == null || filePath.isBlank()) {
            throw new NotFoundException(String.format("XML resource #0x%08x not found", id));
        }
        try (InputStream is = runtimeConfig.openApkEntry(filePath)) {
            XmlNode root = BinaryXmlParser.parse(is, table);
            return new XmlResourceParser(root);
        } catch (IOException e) {
            throw new NotFoundException("Failed loading XML resource " + filePath, e);
        }
    }

    public XmlNode parseLayoutXml(int id) {
        ArscTable table = requireArsc(id);
        String filePath = table.getFilePath(id, activeLocale(), Math.max(160, displayMetrics.densityDpi));
        if (filePath == null || filePath.isBlank()) {
            throw new NotFoundException(String.format("Layout resource #0x%08x not found", id));
        }
        try (InputStream is = runtimeConfig.openApkEntry(filePath)) {
            return BinaryXmlParser.parse(is, table);
        } catch (IOException e) {
            throw new NotFoundException("Failed loading layout XML " + filePath, e);
        }
    }

    public String getResourceName(int resid) {
        String name = requireArsc(resid).getResourceName(resid);
        if (name == null) {
            throw new NotFoundException(String.format("Resource #0x%08x not found", resid));
        }
        return name;
    }

    public String getResourcePackageName(int resid) {
        String pkg = requireArsc(resid).getResourcePackageName(resid);
        if (pkg == null) {
            throw new NotFoundException(String.format("Resource package for #0x%08x not found", resid));
        }
        return pkg;
    }

    public String[] getStringArray(int id) {
        return requireArsc(id).getStringArray(id, activeLocale());
    }

    public int[] getIntArray(int id) {
        return requireArsc(id).getIntArray(id, activeLocale());
    }

    public int getColor(int id) {
        return requireArsc(id).getColor(id, activeLocale());
    }

    public ColorStateList getColorStateList(int id, Theme theme) {
        try {
            return ColorStateList.valueOf(getColor(id));
        } catch (RuntimeException e) {
            return new ColorStateList();
        }
    }

    public Drawable getDrawable(int id) {
        return new ColorDrawable(0);
    }

    public void getValue(int id, TypedValue outValue, boolean resolveRefs) {
        if (outValue == null) {
            return;
        }
        ArscTable table = getArscTable();
        if (table == null) {
            throw new NotFoundException(String.format("Resource #0x%08x not found", id));
        }
        Optional<ResValue> val = table.resolveValue(id, activeLocale(), Math.max(160, displayMetrics.densityDpi));
        if (val.isPresent()) {
            ResValue rv = val.get();
            outValue.type = rv.dataType();
            outValue.data = rv.data();
            outValue.resourceId = id;
            if (rv.isString()) {
                outValue.string = table.getGlobalStringPool().getOrNull(rv.data());
            }
        }
    }

    public TypedArray obtainTypedArray(int id) {
        return new TypedArray();
    }

    public TypedArray obtainAttributes(AttributeSet set, int[] attrs) {
        return new TypedArray();
    }
}
