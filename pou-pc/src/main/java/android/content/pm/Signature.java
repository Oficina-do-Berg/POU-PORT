package android.content.pm;

/** Minimal Android APK Signature shim. */
public class Signature {
    private static final byte[] DEFAULT_CERT = new byte[] { 0x50, 0x4F, 0x55 };

    public Signature() {}

    public byte[] toByteArray() {
        return DEFAULT_CERT.clone();
    }
}
