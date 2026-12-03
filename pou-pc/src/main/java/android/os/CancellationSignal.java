package android.os;

/** Android CancellationSignal shim. */
public final class CancellationSignal {
    private boolean canceled;

    public boolean isCanceled() {
        return canceled;
    }

    public void cancel() {
        canceled = true;
    }
}
