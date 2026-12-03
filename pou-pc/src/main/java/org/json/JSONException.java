package org.json;

/** Checked exception matching Android's {@code org.json.JSONException}. */
public class JSONException extends Exception {
    public JSONException() {
        super();
    }

    public JSONException(String message) {
        super(message);
    }

    public JSONException(Throwable cause) {
        super(cause);
    }

    public JSONException(String message, Throwable cause) {
        super(message, cause);
    }
}
