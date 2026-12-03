package android.content.res;

import android.util.AttributeSet;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import pou.pc.res.XmlNode;

/**
 * Android {@link XmlResourceParser} backed by an {@link XmlNode} parsed via {@code BinaryXmlParser}.
 * Walks events depth-first across {@code START_DOCUMENT}, {@code START_TAG}, {@code END_TAG}, and {@code END_DOCUMENT}.
 */
public class XmlResourceParser implements XmlPullParser, AttributeSet, AutoCloseable {
    private record Event(int type, int depth, XmlNode node) {}

    private final List<Event> events = new ArrayList<>();
    private int cursor = 0;

    public XmlResourceParser() {
        events.add(new Event(START_DOCUMENT, 0, null));
        events.add(new Event(END_DOCUMENT, 0, null));
    }

    public XmlResourceParser(XmlNode root) {
        events.add(new Event(START_DOCUMENT, 0, null));
        if (root != null) {
            appendEvents(root, 1);
        }
        events.add(new Event(END_DOCUMENT, 0, null));
    }

    private void appendEvents(XmlNode node, int depth) {
        events.add(new Event(START_TAG, depth, node));
        for (XmlNode child : node.getChildren()) {
            appendEvents(child, depth + 1);
        }
        events.add(new Event(END_TAG, depth, node));
    }

    private Event current() {
        return events.get(Math.min(cursor, events.size() - 1));
    }

    @Override
    public int next() throws XmlPullParserException, IOException {
        if (cursor + 1 < events.size()) {
            cursor++;
        }
        return current().type();
    }

    @Override
    public void require(int type, String namespace, String name) throws XmlPullParserException, IOException {
        Event ev = current();
        if (ev.type() != type
                || (name != null && (ev.node() == null || !name.equals(ev.node().getTagName())))) {
            throw new XmlPullParserException("Expected event " + type + " / " + name);
        }
    }

    @Override
    public String getName() {
        Event ev = current();
        return ev.node() != null ? ev.node().getTagName() : null;
    }

    @Override
    public int getEventType() throws XmlPullParserException {
        return current().type();
    }

    @Override
    public String getPositionDescription() {
        Event ev = current();
        return ev.node() != null ? ("line " + ev.node().getLineNumber()) : "unknown";
    }

    @Override
    public int getDepth() {
        return current().depth();
    }

    @Override
    public int getAttributeCount() {
        Event ev = current();
        return ev.node() != null ? ev.node().getAttributes().size() : 0;
    }

    @Override
    public int getAttributeNameResource(int index) {
        Event ev = current();
        if (ev.node() == null || index < 0 || index >= ev.node().getAttributes().size()) {
            return 0;
        }
        return ev.node().getAttributes().get(index).getNameResourceId();
    }

    @Override
    public boolean getAttributeBooleanValue(int index, boolean defaultValue) {
        Event ev = current();
        if (ev.node() == null || index < 0 || index >= ev.node().getAttributes().size()) {
            return defaultValue;
        }
        return ev.node().getAttributes().get(index).asBoolean(defaultValue);
    }

    @Override
    public String getAttributeValue(String namespace, String name) {
        Event ev = current();
        if (ev.node() == null || name == null) {
            return null;
        }
        XmlNode.XmlAttribute attr = namespace == null
                ? ev.node().getAttribute(name)
                : ev.node().getAttribute(namespace, name);
        return attr != null ? attr.getResolvedValue() : null;
    }

    @Override
    public void close() {}
}
