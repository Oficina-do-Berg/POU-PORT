package android.util;

import org.xmlpull.v1.XmlPullParser;

/** Android AttributeSet shim supporting attribute inspection by index or name. */
public interface AttributeSet {
    int getAttributeCount();
    int getAttributeNameResource(int index);
    boolean getAttributeBooleanValue(int index, boolean defaultValue);
    String getAttributeValue(String namespace, String name);

    final class StubImpl implements AttributeSet {
        @Override
        public int getAttributeCount() {
            return 0;
        }

        @Override
        public int getAttributeNameResource(int index) {
            return 0;
        }

        @Override
        public boolean getAttributeBooleanValue(int index, boolean defaultValue) {
            return defaultValue;
        }

        @Override
        public String getAttributeValue(String namespace, String name) {
            return null;
        }
    }
}
