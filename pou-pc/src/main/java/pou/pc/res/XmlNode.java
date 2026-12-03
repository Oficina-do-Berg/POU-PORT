package pou.pc.res;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * DOM node parsed from Android Binary XML ({@code AXML}, chunk {@code 0x0003}).
 * Preserves namespace declarations, tag names, typed attributes, optional resolved
 * {@code @0x7f...} resource references, CDATA text, and child elements.
 */
public final class XmlNode {

    /**
     * Typed attribute attached to an {@link XmlNode}.
     */
    public static final class XmlAttribute {
        private final String namespaceUri;
        private final String namespacePrefix;
        private final String name;
        private final int nameResourceId;
        private final String rawValue;
        private final ResValue typedValue;
        private final StringPool stringPool;
        private final ArscTable arscTable;

        public XmlAttribute(
                String namespaceUri,
                String namespacePrefix,
                String name,
                int nameResourceId,
                String rawValue,
                ResValue typedValue,
                StringPool stringPool,
                ArscTable arscTable) {
            this.namespaceUri = namespaceUri;
            this.namespacePrefix = namespacePrefix;
            this.name = Objects.requireNonNull(name, "name");
            this.nameResourceId = nameResourceId;
            this.rawValue = rawValue;
            this.typedValue = Objects.requireNonNull(typedValue, "typedValue");
            this.stringPool = stringPool;
            this.arscTable = arscTable;
        }

        public String getNamespaceUri() {
            return namespaceUri;
        }

        public String getNamespacePrefix() {
            return namespacePrefix;
        }

        public String getName() {
            return name;
        }

        public String getQualifiedName() {
            return (namespacePrefix != null && !namespacePrefix.isEmpty())
                    ? namespacePrefix + ":" + name
                    : name;
        }

        /** Android attribute resource ID from {@code RES_XML_RESOURCE_MAP_TYPE} (or {@code 0}). */
        public int getNameResourceId() {
            return nameResourceId;
        }

        public String getRawValue() {
            return rawValue;
        }

        public ResValue getTypedValue() {
            return typedValue;
        }

        /** Returns the referenced resource ID if {@link #typedValue} is a reference or attribute, else {@code 0}. */
        public int getReferenceId() {
            return (typedValue.isReference() || typedValue.isAttribute()) ? typedValue.data() : 0;
        }

        /**
         * Returns the raw formatted value without dereferencing {@code @0x...} against {@link ArscTable}
         * (unless {@link #arscTable} is attached, in which case resource name symbolic form like
         * {@code @string/app_name} is preferred over {@code @0x7f...} in {@link #getFormattedValue()}).
         */
        public String getValue() {
            if (typedValue.isString()) {
                String s = stringPool != null ? stringPool.getOrNull(typedValue.data()) : null;
                return s != null ? s : rawValue;
            }
            if (rawValue != null) {
                return rawValue;
            }
            return typedValue.format(stringPool);
        }

        /**
         * Returns the resolved string representation of this attribute:
         * if {@link #typedValue} is a {@code TYPE_REFERENCE} and an {@link ArscTable} was supplied,
         * resolves the target value (string, bool, int, file path, color) or falls back to
         * {@code @package:type/entry} / {@code @0x...}.
         */
        public String getResolvedValue() {
            return getResolvedValue(Locale.ROOT);
        }

        public String getResolvedValue(Locale locale) {
            if (typedValue.isReference() && arscTable != null && typedValue.data() != 0) {
                ResValue resolved = arscTable.resolveValue(typedValue.data(), locale).orElse(null);
                if (resolved != null) {
                    if (resolved.isString()) {
                        String s = arscTable.getString(typedValue.data(), locale);
                        if (s != null) {
                            return s;
                        }
                    }
                    if (!resolved.isReference()) {
                        return resolved.format(arscTable.getGlobalStringPool());
                    }
                }
                String sym = arscTable.getResourceName(typedValue.data());
                if (sym != null) {
                    return "@" + sym;
                }
            }
            return getValue();
        }

        /** Returns symbolic resource name (e.g. {@code "@string/app_name"}) if available, else {@link #getValue()}. */
        public String getFormattedValue() {
            if (typedValue.isReference() && typedValue.data() != 0 && arscTable != null) {
                String sym = arscTable.getResourceName(typedValue.data());
                if (sym != null) {
                    return "@" + sym;
                }
            }
            return getValue();
        }

        public int asInt(int defaultValue) {
            ResValue v = dereference();
            if (v.isInteger() || v.isBoolean()) {
                return v.data();
            }
            return defaultValue;
        }

        public boolean asBoolean(boolean defaultValue) {
            ResValue v = dereference();
            if (v.isBoolean() || v.isInteger()) {
                return v.data() != 0;
            }
            if (v.isString()) {
                String s = getResolvedValue();
                if ("true".equalsIgnoreCase(s)) return true;
                if ("false".equalsIgnoreCase(s)) return false;
            }
            return defaultValue;
        }

        public float asFloat(float defaultValue) {
            ResValue v = dereference();
            if (v.dataType() == ResValue.TYPE_FLOAT) {
                return v.asFloat();
            }
            if (v.isInteger()) {
                return v.data();
            }
            return defaultValue;
        }

        private ResValue dereference() {
            if (typedValue.isReference() && arscTable != null && typedValue.data() != 0) {
                return arscTable.resolveValue(typedValue.data(), Locale.ROOT).orElse(typedValue);
            }
            return typedValue;
        }

        @Override
        public String toString() {
            return getQualifiedName() + "=\"" + getFormattedValue() + "\"";
        }
    }

    private final String namespaceUri;
    private final String namespacePrefix;
    private final String tagName;
    private final int lineNumber;
    private final Map<String, String> namespaceDeclarations;
    private final List<XmlAttribute> attributes;
    private final List<XmlNode> children = new ArrayList<>();
    private final StringBuilder textBuffer = new StringBuilder();

    public XmlNode(
            String namespaceUri,
            String namespacePrefix,
            String tagName,
            int lineNumber,
            Map<String, String> namespaceDeclarations,
            List<XmlAttribute> attributes) {
        this.namespaceUri = namespaceUri;
        this.namespacePrefix = namespacePrefix;
        this.tagName = Objects.requireNonNull(tagName, "tagName");
        this.lineNumber = lineNumber;
        this.namespaceDeclarations = namespaceDeclarations == null || namespaceDeclarations.isEmpty()
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(namespaceDeclarations));
        this.attributes = attributes == null || attributes.isEmpty()
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(attributes));
    }

    void addChild(XmlNode child) {
        children.add(child);
    }

    void appendText(String text) {
        if (text != null) {
            textBuffer.append(text);
        }
    }

    public String getNamespaceUri() {
        return namespaceUri;
    }

    public String getNamespacePrefix() {
        return namespacePrefix;
    }

    public String getTagName() {
        return tagName;
    }

    public String getQualifiedName() {
        return (namespacePrefix != null && !namespacePrefix.isEmpty())
                ? namespacePrefix + ":" + tagName
                : tagName;
    }

    public int getLineNumber() {
        return lineNumber;
    }

    public Map<String, String> getNamespaceDeclarations() {
        return namespaceDeclarations;
    }

    public List<XmlAttribute> getAttributes() {
        return attributes;
    }

    public List<XmlNode> getChildren() {
        return Collections.unmodifiableList(children);
    }

    public List<XmlNode> getChildren(String tag) {
        List<XmlNode> result = new ArrayList<>();
        for (XmlNode child : children) {
            if (child.tagName.equals(tag)) {
                result.add(child);
            }
        }
        return result;
    }

    public XmlNode getFirstChild(String tag) {
        for (XmlNode child : children) {
            if (child.tagName.equals(tag)) {
                return child;
            }
        }
        return null;
    }

    /** Finds an attribute by local name or qualified name (e.g. {@code "name"} or {@code "android:name"}). */
    public XmlAttribute getAttribute(String name) {
        for (XmlAttribute attr : attributes) {
            if (attr.getName().equals(name) || attr.getQualifiedName().equals(name)) {
                return attr;
            }
        }
        return null;
    }

    public XmlAttribute getAttribute(String namespaceUri, String localName) {
        for (XmlAttribute attr : attributes) {
            if (Objects.equals(attr.getNamespaceUri(), namespaceUri) && attr.getName().equals(localName)) {
                return attr;
            }
        }
        return null;
    }

    public String getAttributeValue(String name) {
        XmlAttribute attr = getAttribute(name);
        return attr != null ? attr.getValue() : null;
    }

    public String getAttributeValue(String namespaceUri, String localName) {
        XmlAttribute attr = getAttribute(namespaceUri, localName);
        return attr != null ? attr.getValue() : null;
    }

    public String getResolvedAttributeValue(String name) {
        XmlAttribute attr = getAttribute(name);
        return attr != null ? attr.getResolvedValue() : null;
    }

    public String getResolvedAttributeValue(String namespaceUri, String localName) {
        XmlAttribute attr = getAttribute(namespaceUri, localName);
        return attr != null ? attr.getResolvedValue() : null;
    }

    public String getText() {
        return textBuffer.toString();
    }

    public String toXmlString() {
        StringBuilder sb = new StringBuilder();
        writeXml(sb, 0);
        return sb.toString();
    }

    private void writeXml(StringBuilder sb, int indent) {
        String pad = "  ".repeat(indent);
        sb.append(pad).append('<').append(getQualifiedName());
        for (var ns : namespaceDeclarations.entrySet()) {
            sb.append(" xmlns");
            if (!ns.getKey().isEmpty()) {
                sb.append(':').append(ns.getKey());
            }
            sb.append("=\"").append(escapeXml(ns.getValue())).append('"');
        }
        for (XmlAttribute attr : attributes) {
            sb.append(' ').append(attr.getQualifiedName())
                    .append("=\"").append(escapeXml(attr.getFormattedValue())).append('"');
        }
        String text = textBuffer.toString();
        if (children.isEmpty() && text.isEmpty()) {
            sb.append(" />\n");
            return;
        }
        sb.append('>');
        if (!children.isEmpty()) {
            sb.append('\n');
            for (XmlNode child : children) {
                child.writeXml(sb, indent + 1);
            }
            if (!text.isEmpty()) {
                sb.append(pad).append("  ").append(escapeXml(text)).append('\n');
            }
            sb.append(pad);
        } else {
            sb.append(escapeXml(text));
        }
        sb.append("</").append(getQualifiedName()).append(">\n");
    }

    private static String escapeXml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    @Override
    public String toString() {
        return "<" + getQualifiedName() + " attrs=" + attributes.size() + " children=" + children.size() + ">";
    }
}
