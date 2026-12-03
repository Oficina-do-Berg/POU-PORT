package org.xmlpull.v1;

import java.io.IOException;

/** Minimal Android-compatible XmlPullParser interface. */
public interface XmlPullParser {
    int START_DOCUMENT = 0;
    int END_DOCUMENT = 1;
    int START_TAG = 2;
    int END_TAG = 3;
    int TEXT = 4;

    int next() throws XmlPullParserException, IOException;
    void require(int type, String namespace, String name) throws XmlPullParserException, IOException;
    String getName();
    int getEventType() throws XmlPullParserException;
    String getPositionDescription();
    int getDepth();
}
