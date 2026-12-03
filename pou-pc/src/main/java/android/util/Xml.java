package android.util;

import org.xmlpull.v1.XmlPullParser;

/** Android Xml helper adapting {@link XmlPullParser} to {@link AttributeSet}. */
public class Xml {
    public static AttributeSet asAttributeSet(XmlPullParser parser) {
        if (parser instanceof AttributeSet set) {
            return set;
        }
        return new AttributeSet.StubImpl();
    }
}
