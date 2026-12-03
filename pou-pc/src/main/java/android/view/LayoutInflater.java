package android.view;

import android.content.Context;
import android.content.res.Resources;
import android.util.DisplayMetrics;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.util.Locale;
import java.util.Objects;
import pou.pc.res.ArscTable;
import pou.pc.res.ResValue;
import pou.pc.res.XmlNode;

/**
 * Android {@link LayoutInflater} wired to {@code BinaryXmlParser} + {@link ArscTable} so all
 * compiled binary layout resources (including Pou's 5 {@code dialog_*.xml} layouts) inflate into
 * live {@link LinearLayout}/{@link FrameLayout}/{@link EditText}/{@link Button}/{@link TextView}/{@link ImageView}
 * hierarchies with functional {@link View#findViewById(int)} lookup.
 */
public class LayoutInflater {
    private final Context context;

    public LayoutInflater() {
        this.context = new Context();
    }

    private LayoutInflater(Context context) {
        this.context = Objects.requireNonNull(context, "context");
    }

    public static LayoutInflater from(Context context) {
        return new LayoutInflater(context != null ? context : new Context());
    }

    public View inflate(int resource, ViewGroup root) {
        Resources res = context.getResources();
        XmlNode xmlRoot = res.parseLayoutXml(resource);
        View inflated = inflateNode(xmlRoot, root);
        if (root != null) {
            root.addView(inflated, inflated.getLayoutParams());
            return root;
        }
        return inflated;
    }

    public View inflateXml(XmlNode node, ViewGroup root) {
        View inflated = inflateNode(node, root);
        if (root != null) {
            root.addView(inflated, inflated.getLayoutParams());
            return root;
        }
        return inflated;
    }

    private View inflateNode(XmlNode node, ViewGroup parent) {
        View view = instantiateView(node.getTagName());
        applyAttributes(view, node, parent);
        if (view instanceof ViewGroup group) {
            for (XmlNode childNode : node.getChildren()) {
                View child = inflateNode(childNode, group);
                group.addView(child, child.getLayoutParams());
            }
        }
        return view;
    }

    private View instantiateView(String tagName) {
        if (tagName == null) {
            return new View(context);
        }
        String simple = tagName.contains(".")
                ? tagName.substring(tagName.lastIndexOf('.') + 1)
                : tagName;
        return switch (simple) {
            case "LinearLayout" -> new LinearLayout(context);
            case "FrameLayout" -> new FrameLayout(context);
            case "EditText" -> new EditText(context);
            case "Button" -> new Button(context);
            case "TextView" -> new TextView(context);
            case "ImageView" -> new ImageView(context);
            case "ProgressBar" -> new ProgressBar(context);
            default -> new View(context);
        };
    }

    private void applyAttributes(View view, XmlNode node, ViewGroup parent) {
        Resources res = context.getResources();
        ArscTable arsc = res.getArscTable();
        DisplayMetrics dm = res.getDisplayMetrics();
        Locale locale = res.getConfiguration().locale;
        float density = dm.density > 0 ? dm.density : 1.0f;
        float scaledDensity = dm.scaledDensity > 0 ? dm.scaledDensity : density;

        int layoutWidth = ViewGroup.LayoutParams.WRAP_CONTENT;
        int layoutHeight = ViewGroup.LayoutParams.WRAP_CONTENT;
        float layoutWeight = 0.0f;
        int layoutGravity = -1;

        int padL = 0;
        int padT = 0;
        int padR = 0;
        int padB = 0;

        for (XmlNode.XmlAttribute attr : node.getAttributes()) {
            String name = attr.getName();
            switch (name) {
                case "id" -> {
                    int refId = attr.getReferenceId();
                    if (refId != 0) {
                        view.setId(refId);
                    } else {
                        int rawId = attr.asInt(View.NO_ID);
                        if (rawId != View.NO_ID) {
                            view.setId(rawId);
                        }
                    }
                }
                case "orientation" -> {
                    if (view instanceof LinearLayout ll) {
                        ll.setOrientation(attr.asInt(LinearLayout.HORIZONTAL));
                    }
                }
                case "gravity" -> {
                    int grav = attr.asInt(0);
                    if (view instanceof LinearLayout ll) {
                        ll.setGravity(grav);
                    } else if (view instanceof TextView tv) {
                        tv.setGravity(grav);
                    }
                }
                case "layout_gravity" -> layoutGravity = attr.asInt(-1);
                case "layout_width" -> layoutWidth = parseSize(attr, density, scaledDensity, layoutWidth);
                case "layout_height" -> layoutHeight = parseSize(attr, density, scaledDensity, layoutHeight);
                case "layout_weight" -> layoutWeight = attr.asFloat(0.0f);
                case "padding" -> {
                    int p = parseDimenPx(attr, density, scaledDensity, 0);
                    padL = p; padT = p; padR = p; padB = p;
                }
                case "paddingLeft" -> padL = parseDimenPx(attr, density, scaledDensity, padL);
                case "paddingTop" -> padT = parseDimenPx(attr, density, scaledDensity, padT);
                case "paddingRight" -> padR = parseDimenPx(attr, density, scaledDensity, padR);
                case "paddingBottom" -> padB = parseDimenPx(attr, density, scaledDensity, padB);
                case "clickable" -> view.setClickable(attr.asBoolean(view.isClickable()));
                case "focusable" -> view.setFocusable(attr.asBoolean(view.isFocusable()));
                case "text" -> {
                    if (view instanceof TextView tv) {
                        String text = resolveStringAttribute(attr, res, arsc, locale);
                        if (text != null) {
                            tv.setText(text);
                        }
                    }
                }
                case "hint" -> {
                    if (view instanceof TextView tv) {
                        String hint = resolveStringAttribute(attr, res, arsc, locale);
                        if (hint != null) {
                            tv.setHint(hint);
                        }
                    }
                }
                case "inputType" -> {
                    if (view instanceof EditText et) {
                        et.setInputType(attr.asInt(1));
                    }
                }
                case "linksClickable" -> {
                    if (view instanceof TextView tv) {
                        tv.setLinksClickable(attr.asBoolean(false));
                    }
                }
                case "minHeight" -> {
                    if (view instanceof TextView tv) {
                        tv.setMinHeight(parseDimenPx(attr, density, scaledDensity, 0));
                    }
                }
                case "visibility" -> {
                    int vis = attr.asInt(View.VISIBLE);
                    view.setVisibility(vis);
                }
                default -> {
                    // Optional visual style attributes preserved gracefully
                }
            }
        }

        if (padL != 0 || padT != 0 || padR != 0 || padB != 0) {
            view.setPadding(padL, padT, padR, padB);
        }

        ViewGroup.LayoutParams lp;
        if (parent instanceof LinearLayout) {
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(layoutWidth, layoutHeight, layoutWeight);
            lp = llp;
        } else if (parent instanceof FrameLayout) {
            lp = layoutGravity >= 0
                    ? new FrameLayout.LayoutParams(layoutWidth, layoutHeight, layoutGravity)
                    : new FrameLayout.LayoutParams(layoutWidth, layoutHeight);
        } else {
            lp = new ViewGroup.LayoutParams(layoutWidth, layoutHeight);
        }
        view.setLayoutParams(lp);
    }

    private static String resolveStringAttribute(
            XmlNode.XmlAttribute attr, Resources res, ArscTable arsc, Locale locale) {
        int refId = attr.getReferenceId();
        if (refId != 0 && arsc != null) {
            String s = arsc.getString(refId, locale);
            if (s != null) {
                return s;
            }
        }
        return attr.getResolvedValue(locale);
    }

    private static int parseSize(XmlNode.XmlAttribute attr, float density, float scaledDensity, int fallback) {
        ResValue tv = attr.getTypedValue();
        if (tv.isInteger()) {
            return tv.data();
        }
        if (tv.dataType() == ResValue.TYPE_DIMENSION) {
            return Math.round(tv.toDimensionPixels(density, scaledDensity));
        }
        return parseDimenPx(attr, density, scaledDensity, fallback);
    }

    private static int parseDimenPx(XmlNode.XmlAttribute attr, float density, float scaledDensity, int fallback) {
        ResValue tv = attr.getTypedValue();
        if (tv.dataType() == ResValue.TYPE_DIMENSION) {
            return Math.round(tv.toDimensionPixels(density, scaledDensity));
        }
        if (tv.isInteger()) {
            return tv.data();
        }
        String raw = attr.getResolvedValue();
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        raw = raw.trim().toLowerCase(Locale.ROOT);
        try {
            if (raw.endsWith("dp") || raw.endsWith("dip")) {
                String num = raw.endsWith("dip") ? raw.substring(0, raw.length() - 3) : raw.substring(0, raw.length() - 2);
                return Math.round(Float.parseFloat(num) * density);
            }
            if (raw.endsWith("sp")) {
                return Math.round(Float.parseFloat(raw.substring(0, raw.length() - 2)) * scaledDensity);
            }
            if (raw.endsWith("px")) {
                return Math.round(Float.parseFloat(raw.substring(0, raw.length() - 2)));
            }
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
