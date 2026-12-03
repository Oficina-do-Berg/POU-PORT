package android.system;

/** Android ErrnoException shim. */
public class ErrnoException extends Exception {
    public final int errno;

    public ErrnoException() {
        this.errno = 0;
    }

    public ErrnoException(String functionName, int errno, Throwable cause) {
        super(functionName + " failed with errno " + errno, cause);
        this.errno = errno;
    }
}
