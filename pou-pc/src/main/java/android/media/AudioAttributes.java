package android.media;

public class AudioAttributes {
    public static final int CONTENT_TYPE_UNKNOWN = 0;
    public static final int CONTENT_TYPE_SPEECH = 1;
    public static final int CONTENT_TYPE_MUSIC = 2;
    public static final int CONTENT_TYPE_MOVIE = 3;
    public static final int CONTENT_TYPE_SONIFICATION = 4;

    public static final int USAGE_UNKNOWN = 0;
    public static final int USAGE_MEDIA = 1;
    public static final int USAGE_NOTIFICATION = 5;
    public static final int USAGE_GAME = 14;

    private final int contentType;
    private final int usage;

    private AudioAttributes(int contentType, int usage) {
        this.contentType = contentType;
        this.usage = usage;
    }

    public int getContentType() {
        return contentType;
    }

    public int getUsage() {
        return usage;
    }

    public static class Builder {
        private int contentType = CONTENT_TYPE_UNKNOWN;
        private int usage = USAGE_UNKNOWN;

        public Builder() {
        }

        public Builder setContentType(int contentType) {
            this.contentType = contentType;
            return this;
        }

        public Builder setUsage(int usage) {
            this.usage = usage;
            return this;
        }

        public AudioAttributes build() {
            return new AudioAttributes(contentType, usage);
        }
    }
}
