package android.bluetooth;

import java.io.IOException;
import java.util.UUID;

/** Safe BluetoothDevice shim matching Section 2.1 descriptors. */
public class BluetoothDevice {
    public String getName() {
        return "";
    }

    public String getAddress() {
        return "00:00:00:00:00:00";
    }

    public BluetoothSocket createRfcommSocketToServiceRecord(UUID uuid) throws IOException {
        throw new IOException("Bluetooth unavailable on PC");
    }
}
