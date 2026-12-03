package android.bluetooth;

import java.io.Closeable;
import java.io.IOException;

/** Safe BluetoothServerSocket shim matching Section 2.1 descriptors. */
public class BluetoothServerSocket implements Closeable {
    public BluetoothSocket accept() throws IOException {
        throw new IOException("Bluetooth unavailable on PC");
    }

    @Override
    public void close() throws IOException {}
}
