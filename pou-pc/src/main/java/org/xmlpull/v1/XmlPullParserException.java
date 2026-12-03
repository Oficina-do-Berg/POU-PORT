package org.xmlpull.v1;

/** Standard XmlPullParser checked exception matching Android SDK. */
public class XmlPullParserException extends Exception {
    public XmlPullParserException() {
        super();
    }

    public XmlPullParserException(String s) {
        super(s);
    }

    public XmlPullParserException(String msg, XmlPullParser parser, Throwable chain) {
        super(msg, chain);
    }
}
