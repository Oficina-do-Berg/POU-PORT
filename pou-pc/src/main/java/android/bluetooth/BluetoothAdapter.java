package android.bluetooth;

import java.io.IOException;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;

/** Safe disabled BluetoothAdapter shim ({@link #getDefaultAdapter()} returns {@code null} on PC). */
public class BluetoothAdapter {
    public static BluetoothAdapter getDefaultAdapter() {
        return null;
    }

    public boolean isEnabled() {
        return false;
    }

    public String getName() {
        return "PouPC";
    }

    public int getScanMode() {
        return 20;
    }

    public boolean startDiscovery() {
        return false;
    }

    public boolean cancelDiscovery() {
        return false;
    }

    public boolean isDiscovering() {
        return false;
    }

    public Set<BluetoothDevice> getBondedDevices() {
        return Collections.emptySet();
    }

    public BluetoothServerSocket listenUsingRfcommWithServiceRecord(String name, UUID uuid) throws IOException {
        throw new IOException("Bluetooth unavailable on PC");
    }
}
