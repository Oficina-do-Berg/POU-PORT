package android.net;

/** Android DhcpInfo storing IPv4 address and subnet mask in Android little-endian int order. */
public class DhcpInfo {
    public int ipAddress;
    public int netmask;

    public DhcpInfo() {}
}
