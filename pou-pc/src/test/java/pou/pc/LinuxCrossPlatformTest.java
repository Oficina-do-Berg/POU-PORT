package pou.pc;

import org.junit.jupiter.api.Test;
import pou.pc.achievements.RecompIpcPipe;
import pou.pc.input.GamepadState;
import pou.pc.input.LinuxControllerPollerTestBridge;

import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies Linux-specific cross-platform subsystems:
 * <ol>
 *   <li>Linux kernel {@code /dev/input/js*} 8-byte {@code js_event} decoding for both
 *       Xbox ({@code xpad}) and PlayStation DualShock/DualSense ({@code hid-playstation}) layouts.</li>
 *   <li>Unix Domain Socket {@code RL_SESSION} non-blocking client for Recomp Launcher on Linux.</li>
 * </ol>
 */
class LinuxCrossPlatformTest {

    @Test
    void decodesLinuxXboxAndPlayStationJsEventsAccurately() {
        // 1. Xbox / xpad style: axes 2=LT, 3=RX, 4=RY, 5=RT (triggers idle at -32767)
        GamepadState xbox = LinuxControllerPollerTestBridge.simulateXboxSequence();
        assertTrue(xbox.connected());
        assertEquals(GamepadState.BACKEND_LINUX_JS, xbox.backend());
        assertTrue(xbox.leftX() > 0.7f, "Left stick X should tilt right");
        assertTrue(xbox.leftTrigger() > 0.9f, "Xbox axis 2 (+32767) must map to Left Trigger");
        assertTrue(xbox.rightTrigger() > 0.9f, "Xbox axis 5 (+32767) must map to Right Trigger");
        assertTrue(xbox.btnSouth(), "Button 0 = A/South");
        assertTrue(xbox.btnWest(), "Button 2 = X/West on Xbox");
        assertTrue(xbox.btnNorth(), "Button 3 = Y/North on Xbox");
        assertTrue(xbox.dpadUp(), "Axis 7 (-32767) = D-Pad Up");

        // 2. Sony DualShock 4 / DualSense HID style (054C): axes 2=RX, 3=L2, 4=R2, 5=RY; btn 2=Triangle, btn 3=Square
        GamepadState sony = LinuxControllerPollerTestBridge.simulateSonySequence();
        assertTrue(sony.connected());
        assertTrue(sony.rightX() > 0.7f, "Sony axis 2 (+32767) must map to Right Stick X");
        assertTrue(sony.leftTrigger() > 0.9f, "Sony axis 3 / btn 6 must map to L2");
        assertTrue(sony.rightTrigger() > 0.9f, "Sony axis 4 / btn 7 must map to R2");
        assertTrue(sony.btnNorth(), "Sony button 2 must map to Triangle/North");
        assertTrue(sony.btnWest(), "Sony button 3 must map to Square/West");
        assertTrue(sony.btnStart(), "Sony button 9 must map to Options/Start");
        assertTrue(sony.dpadRight(), "Axis 6 (+32767) = D-Pad Right");
        System.out.println("[LinuxInput] Verified Xbox & Sony /dev/input/js* layouts!");
    }

    @Test
    void connectsAndExchangesMessagesOverUnixDomainSocket() throws Exception {
        Path tmpDir = Files.createTempDirectory("pou-linux-ipc-");
        Path sockPath = tmpDir.resolve("rl_session.sock");
        Files.deleteIfExists(sockPath);

        try (ServerSocketChannel server = ServerSocketChannel.open(StandardProtocolFamily.UNIX)) {
            server.bind(UnixDomainSocketAddress.of(sockPath));

            try (RecompIpcPipe client = RecompIpcPipe.connect(sockPath.toString())) {
                assertNotNull(client, "Unix Domain Socket RL_SESSION client must connect cleanly");
                try (SocketChannel peer = server.accept()) {
                    assertTrue(client.writeLine("{\"t\":\"hello\",\"sdk\":1,\"console\":\"pc\"}"));

                    ByteBuffer rx = ByteBuffer.allocate(256);
                    int n = peer.read(rx);
                    assertTrue(n > 0);
                    String received = new String(rx.array(), 0, n, StandardCharsets.UTF_8);
                    assertTrue(received.contains("\"t\":\"hello\""), "Server must receive hello JSON line");

                    // Push "list" command from launcher to client and read non-blockingly
                    peer.write(ByteBuffer.wrap("{\"t\":\"list\"}\n".getBytes(StandardCharsets.UTF_8)));
                    byte[] chunk = new byte[128];
                    int got = 0;
                    for (int i = 0; i < 20 && got == 0; i++) {
                        got = client.tryRead(chunk);
                        if (got == 0) Thread.sleep(10L);
                    }
                    assertTrue(got > 0, "Client must read launcher command non-blockingly");
                    String cmd = new String(chunk, 0, got, StandardCharsets.UTF_8);
                    assertTrue(cmd.contains("\"t\":\"list\""));
                    System.out.println("[LinuxIPC] Unix Domain Socket RL_SESSION handshake verified!");
                }
            }
        } finally {
            Files.deleteIfExists(sockPath);
            Files.deleteIfExists(tmpDir);
        }
    }
}
