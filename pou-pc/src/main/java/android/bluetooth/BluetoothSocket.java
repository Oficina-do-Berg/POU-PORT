package android.bluetooth;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Safe BluetoothSocket shim matching Section 2.1 descriptors. */
public class BluetoothSocket implements Closeable {
    public void connect() throws IOException {
        throw new IOException("Bluetooth unavailable on PC");
    }

    public InputStream getInputStream() throws IOException {
        return new ByteArrayInputStream(new byte[0]);
    }

    public OutputStream getOutputStream() throws IOException {
        return new ByteArrayOutputStream();
    }

    @Override
    public void close() throws IOException {}
}
