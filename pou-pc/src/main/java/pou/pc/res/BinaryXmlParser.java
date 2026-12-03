package pou.pc.res;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Parser for Android Binary XML ({@code AXML}, chunk type {@code 0x0003}).
 * Builds an {@link XmlNode} DOM tree from {@code AndroidManifest.xml} or any {@code res/*.xml}.
 */
public final class BinaryXmlParser {
    public static final int CHUNK_XML_TREE = 0x0003;
    public static final int CHUNK_XML_START_NAMESPACE = 0x0100;
    public static final int CHUNK_XML_END_NAMESPACE = 0x0101;
    public static final int CHUNK_XML_START_ELEMENT = 0x0102;
    public static final int CHUNK_XML_END_ELEMENT = 0x0103;
    public static final int CHUNK_XML_CDATA = 0x0104;
    public static final int CHUNK_XML_RESOURCE_MAP = 0x0180;

    private BinaryXmlParser() {}

    public static XmlNode parse(InputStream in) throws IOException {
        return parse(in.readAllBytes(), null);
    }

    public static XmlNode parse(InputStream in, ArscTable arscTable) throws IOException {
        return parse(in.readAllBytes(), arscTable);
    }

    public static XmlNode parse(byte[] data) {
        return parse(data, null);
    }

    /**
     * Parses binary AXML bytes into a root {@link XmlNode}. If {@code arscTable} is non-null,
     * attributes can resolve {@code @0x7f...} resource references to names and values.
     */
    public static XmlNode parse(byte[] data, ArscTable arscTable) {
        if (data == null || data.length < 8) {
            throw new IllegalArgumentException("Invalid AXML buffer");
        }
        ByteBuffer buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int fileType = buf.getShort(0) & 0xFFFF;
        int fileHeaderSize = buf.getShort(2) & 0xFFFF;
        int fileSize = buf.getInt(4);
        if (fileType != CHUNK_XML_TREE) {
            throw new IllegalArgumentException(String.format("Expected AXML chunk 0x0003, got 0x%04x", fileType));
        }
        int limit = Math.min(fileSize, data.length);

        StringPool stringPool = null;
        int[] resourceMap = new int[0];
        Map<String, Deque<String>> uriToPrefixes = new HashMap<>();
        Map<String, String> pendingNsDecls = new LinkedHashMap<>();
        Deque<XmlNode> elementStack = new ArrayDeque<>();
        XmlNode root = null;

        int pos = fileHeaderSize;
        while (pos + 8 <= limit) {
            int chunkType = buf.getShort(pos) & 0xFFFF;
            int chunkHeaderSize = buf.getShort(pos + 2) & 0xFFFF;
            int chunkSize = buf.getInt(pos + 4);
            if (chunkSize < 8 || pos + chunkSize > limit) {
                throw new IllegalArgumentException(
                        String.format("Invalid chunk size %d at offset %d (limit %d)", chunkSize, pos, limit));
            }

            switch (chunkType) {
                case StringPool.CHUNK_TYPE -> stringPool = StringPool.parse(buf, pos);
                case CHUNK_XML_RESOURCE_MAP -> resourceMap = parseResourceMap(buf, pos + chunkHeaderSize, chunkSize - chunkHeaderSize);
                case CHUNK_XML_START_NAMESPACE -> {
                    requireStringPool(stringPool, chunkType);
                    int prefixIdx = buf.getInt(pos + chunkHeaderSize);
                    int uriIdx = buf.getInt(pos + chunkHeaderSize + 4);
                    String prefix = nonNull(stringPool.get(prefixIdx));
                    String uri = nonNull(stringPool.get(uriIdx));
                    uriToPrefixes.computeIfAbsent(uri, k -> new ArrayDeque<>()).push(prefix);
                    pendingNsDecls.put(prefix, uri);
                }
                case CHUNK_XML_END_NAMESPACE -> {
                    requireStringPool(stringPool, chunkType);
                    int uriIdx = buf.getInt(pos + chunkHeaderSize + 4);
                    String uri = nonNull(stringPool.get(uriIdx));
                    Deque<String> prefixes = uriToPrefixes.get(uri);
                    if (prefixes != null && !prefixes.isEmpty()) {
                        prefixes.pop();
                    }
                }
                case CHUNK_XML_START_ELEMENT -> {
                    requireStringPool(stringPool, chunkType);
                    XmlNode node = parseStartElement(
                            buf, pos, chunkHeaderSize, stringPool, resourceMap,
                            uriToPrefixes, pendingNsDecls, arscTable);
                    pendingNsDecls.clear();
                    if (!elementStack.isEmpty()) {
                        elementStack.peek().addChild(node);
                    } else if (root == null) {
                        root = node;
                    }
                    elementStack.push(node);
                }
                case CHUNK_XML_END_ELEMENT -> {
                    if (!elementStack.isEmpty()) {
                        elementStack.pop();
                    }
                }
                case CHUNK_XML_CDATA -> {
                    requireStringPool(stringPool, chunkType);
                    if (!elementStack.isEmpty()) {
                        int dataIdx = buf.getInt(pos + chunkHeaderSize);
                        String text = stringPool.get(dataIdx);
                        if (text != null) {
                            elementStack.peek().appendText(text);
                        }
                    }
                }
                default -> {
                    // Ignore unknown optional XML chunks safely
                }
            }
            pos += chunkSize;
        }
        if (root == null) {
            throw new IllegalStateException("AXML document contained no root element");
        }
        return root;
    }

    private static XmlNode parseStartElement(
            ByteBuffer buf,
            int pos,
            int chunkHeaderSize,
            StringPool stringPool,
            int[] resourceMap,
            Map<String, Deque<String>> uriToPrefixes,
            Map<String, String> pendingNsDecls,
            ArscTable arscTable) {
        int lineNumber = buf.getInt(pos + 8);
        int ext = pos + chunkHeaderSize;
        int nsIdx = buf.getInt(ext);
        int nameIdx = buf.getInt(ext + 4);
        int attrStart = buf.getShort(ext + 8) & 0xFFFF;
        int attrSize = buf.getShort(ext + 10) & 0xFFFF;
        int attrCount = buf.getShort(ext + 12) & 0xFFFF;

        String nsUri = stringPool.get(nsIdx);
        String nsPrefix = resolvePrefix(nsUri, uriToPrefixes);
        String tagName = stringPool.get(nameIdx);

        List<XmlNode.XmlAttribute> attrs = new ArrayList<>(attrCount);
        int attrsBase = ext + attrStart;
        for (int i = 0; i < attrCount; i++) {
            int aOff = attrsBase + i * attrSize;
            int aNsIdx = buf.getInt(aOff);
            int aNameIdx = buf.getInt(aOff + 4);
            int aRawIdx = buf.getInt(aOff + 8);
            ResValue typedValue = ResValue.read(buf, aOff + 12);

            String aNsUri = stringPool.get(aNsIdx);
            String aNsPrefix = resolvePrefix(aNsUri, uriToPrefixes);
            String aName = stringPool.get(aNameIdx);
            String aRaw = stringPool.get(aRawIdx);
            int nameResId = (aNameIdx >= 0 && aNameIdx < resourceMap.length) ? resourceMap[aNameIdx] : 0;

            attrs.add(new XmlNode.XmlAttribute(
                    aNsUri, aNsPrefix, aName, nameResId, aRaw, typedValue, stringPool, arscTable));
        }

        return new XmlNode(nsUri, nsPrefix, tagName, lineNumber, pendingNsDecls, attrs);
    }

    private static int[] parseResourceMap(ByteBuffer buf, int offset, int byteLen) {
        int count = Math.max(0, byteLen / 4);
        int[] map = new int[count];
        for (int i = 0; i < count; i++) {
            map[i] = buf.getInt(offset + i * 4);
        }
        return map;
    }

    private static String resolvePrefix(String uri, Map<String, Deque<String>> uriToPrefixes) {
        if (uri == null || uri.isEmpty()) {
            return null;
        }
        Deque<String> stack = uriToPrefixes.get(uri);
        if (stack != null && !stack.isEmpty()) {
            return stack.peek();
        }
        if ("http://schemas.android.com/apk/res/android".equals(uri)) {
            return "android";
        }
        return null;
    }

    private static void requireStringPool(StringPool pool, int chunkType) {
        if (pool == null) {
            throw new IllegalStateException(
                    String.format("Encountered chunk 0x%04x before XML StringPool", chunkType));
        }
    }

    private static String nonNull(String s) {
        return s != null ? s : "";
    }
}
