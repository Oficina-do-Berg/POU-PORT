package android.net.wifi;

import android.net.DhcpInfo;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.util.Enumeration;

/**
 * Android WifiManager resolving the real active local IPv4 address and netmask
 * packed in Android's little-endian {@link DhcpInfo} int format for LAN multiplayer ({@code Lqa4}).
 */
public class WifiManager {

    public DhcpInfo getDhcpInfo() {
        DhcpInfo info = new DhcpInfo();
        try {
            Inet4Address bestAddr = null;
            short bestPrefix = 24;

            Enumeration<NetworkInterface> nics = NetworkInterface.getNetworkInterfaces();
            while (nics != null && nics.hasMoreElements()) {
                NetworkInterface nic = nics.nextElement();
                if (!nic.isUp() || nic.isLoopback() || nic.isVirtual()) {
                    continue;
                }
                for (InterfaceAddress ifAddr : nic.getInterfaceAddresses()) {
                    InetAddress addr = ifAddr.getAddress();
                    if (addr instanceof Inet4Address ipv4 && !ipv4.isLoopbackAddress() && !ipv4.isLinkLocalAddress()) {
                        bestAddr = ipv4;
                        bestPrefix = ifAddr.getNetworkPrefixLength();
                        if (ipv4.isSiteLocalAddress()) {
                            break;
                        }
                    }
                }
                if (bestAddr != null && bestAddr.isSiteLocalAddress()) {
                    break;
                }
            }

            if (bestAddr != null) {
                info.ipAddress = packLittleEndian(bestAddr.getAddress());
                info.netmask = prefixLengthToLittleEndianMask(bestPrefix);
                return info;
            }
        } catch (Exception ignored) {
        }

        // Safe loopback fallback if no external network adapter is active
        info.ipAddress = packLittleEndian(new byte[] { 127, 0, 0, 1 });
        info.netmask = prefixLengthToLittleEndianMask(24);
        return info;
    }

    /** Reflected by Pou's {@code Lqa4.q()} to check hotspot mode. */
    public boolean isWifiApEnabled() {
        return false;
    }

    public static int packLittleEndian(byte[] ipv4Bytes) {
        return (ipv4Bytes[0] & 0xFF)
                | ((ipv4Bytes[1] & 0xFF) << 8)
                | ((ipv4Bytes[2] & 0xFF) << 16)
                | ((ipv4Bytes[3] & 0xFF) << 24);
    }

    public static int prefixLengthToLittleEndianMask(int prefixLength) {
        int clamped = Math.max(0, Math.min(32, prefixLength));
        int bigEndianMask = clamped == 0 ? 0 : (int) (0xFFFFFFFFL << (32 - clamped));
        byte[] bytes = new byte[] {
                (byte) ((bigEndianMask >>> 24) & 0xFF),
                (byte) ((bigEndianMask >>> 16) & 0xFF),
                (byte) ((bigEndianMask >>> 8) & 0xFF),
                (byte) (bigEndianMask & 0xFF)
        };
        return packLittleEndian(bytes);
    }
}
