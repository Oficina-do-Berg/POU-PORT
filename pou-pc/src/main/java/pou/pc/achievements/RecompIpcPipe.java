package pou.pc.achievements;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;

import java.io.Closeable;
import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Cross-platform non-blocking IPC transport for the RecompAchievements SDK v1 ({@code RL_SESSION}):
 * <ul>
 *   <li>Windows: Named Pipe ({@code \\.\pipe\<session>}) via JNA {@code kernel32.dll}.</li>
 *   <li>Linux / macOS: Unix Domain Socket via Java 21 NIO {@link UnixDomainSocketAddress} +
 *       non-blocking {@link SocketChannel}.</li>
 * </ul>
 *
 * <p>Safe outside RecompLauncher: when {@code RL_SESSION} is unset or cannot be opened,
 * {@link #connect(String)} returns {@code null} with zero overhead.</p>
 */
public final class RecompIpcPipe implements Closeable {

    private static final int GENERIC_READ = 0x80000000;
    private static final int GENERIC_WRITE = 0x40000000;
    private static final int OPEN_EXISTING = 3;
    private static final int ERROR_PIPE_BUSY = 231;
    private static final int PIPE_READMODE_BYTE = 0x00000000;
    private static final Pointer INVALID_HANDLE_VALUE = Pointer.createConstant(-1L);

    private interface Kernel32Pipe extends Library {
        Kernel32Pipe INSTANCE = Native.load("kernel32", Kernel32Pipe.class);

        Pointer CreateFileA(
                String lpFileName,
                int dwDesiredAccess,
                int dwShareMode,
                Pointer lpSecurityAttributes,
                int dwCreationDisposition,
                int dwFlagsAndAttributes,
                Pointer hTemplateFile);

        boolean WaitNamedPipeA(String lpNamedPipeName, int nTimeOut);

        boolean SetNamedPipeHandleState(
                Pointer hNamedPipe,
                IntByReference lpMode,
                IntByReference lpMaxCollectionCount,
                IntByReference lpCollectDataTimeout);

        boolean PeekNamedPipe(
                Pointer hNamedPipe,
                byte[] lpBuffer,
                int nBufferSize,
                IntByReference lpBytesRead,
                IntByReference lpTotalBytesAvail,
                IntByReference lpBytesLeftThisMessage);

        boolean ReadFile(
                Pointer hFile,
                byte[] lpBuffer,
                int nNumberOfBytesToRead,
                IntByReference lpNumberOfBytesRead,
                Pointer lpOverlapped);

        boolean WriteFile(
                Pointer hFile,
                byte[] lpBuffer,
                int nNumberOfBytesToWrite,
                IntByReference lpNumberOfBytesWritten,
                Pointer lpOverlapped);

        boolean CloseHandle(Pointer hObject);

        int GetLastError();
    }

    private Pointer winHandle;
    private SocketChannel unixChannel;

    private RecompIpcPipe(Pointer winHandle) {
        this.winHandle = winHandle;
    }

    private RecompIpcPipe(SocketChannel unixChannel) {
        this.unixChannel = unixChannel;
    }

    public static RecompIpcPipe connect(String session) {
        if (session == null || session.isBlank()) {
            return null;
        }
        String trimmed = session.trim();
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win") && !trimmed.startsWith("/") && !trimmed.endsWith(".sock")) {
            return connectWindowsPipe(trimmed);
        }
        return connectUnixSocket(trimmed);
    }

    private static RecompIpcPipe connectWindowsPipe(String session) {
        try {
            String fullPath = session.startsWith("\\\\.\\pipe\\") ? session : ("\\\\.\\pipe\\" + session);
            Kernel32Pipe k32 = Kernel32Pipe.INSTANCE;
            Pointer h = INVALID_HANDLE_VALUE;
            for (int attempt = 0; attempt < 4; attempt++) {
                h = k32.CreateFileA(
                        fullPath,
                        GENERIC_READ | GENERIC_WRITE,
                        0,
                        null,
                        OPEN_EXISTING,
                        0,
                        null);
                if (h != null && !INVALID_HANDLE_VALUE.equals(h)) {
                    break;
                }
                if (k32.GetLastError() != ERROR_PIPE_BUSY) {
                    break;
                }
                if (!k32.WaitNamedPipeA(fullPath, 1000)) {
                    break;
                }
            }
            if (h == null || INVALID_HANDLE_VALUE.equals(h)) {
                return null;
            }
            IntByReference mode = new IntByReference(PIPE_READMODE_BYTE);
            k32.SetNamedPipeHandleState(h, mode, null, null);
            return new RecompIpcPipe(h);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static RecompIpcPipe connectUnixSocket(String socketPath) {
        SocketChannel ch = null;
        try {
            UnixDomainSocketAddress addr = UnixDomainSocketAddress.of(socketPath);
            ch = SocketChannel.open(StandardProtocolFamily.UNIX);
            ch.connect(addr);
            ch.configureBlocking(false);
            return new RecompIpcPipe(ch);
        } catch (Throwable ignored) {
            if (ch != null) {
                try {
                    ch.close();
                } catch (IOException ignored2) {
                }
            }
            return null;
        }
    }

    public synchronized boolean writeLine(String jsonLine) {
        byte[] bytes = (jsonLine + "\n").getBytes(StandardCharsets.UTF_8);
        if (unixChannel != null) {
            try {
                ByteBuffer bb = ByteBuffer.wrap(bytes);
                while (bb.hasRemaining()) {
                    int n = unixChannel.write(bb);
                    if (n == 0) {
                        Thread.yield();
                    }
                }
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }
        if (winHandle == null || INVALID_HANDLE_VALUE.equals(winHandle)) {
            return false;
        }
        try {
            IntByReference written = new IntByReference(0);
            boolean ok = Kernel32Pipe.INSTANCE.WriteFile(winHandle, bytes, bytes.length, written, null);
            return ok && written.getValue() == bytes.length;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Non-blocking read into {@code buf}.
     *
     * @return {@code > 0} bytes read, {@code 0} nothing available, or {@code -1} if pipe/socket disconnected.
     */
    public synchronized int tryRead(byte[] buf) {
        if (unixChannel != null) {
            try {
                ByteBuffer bb = ByteBuffer.wrap(buf);
                int n = unixChannel.read(bb);
                return n; // SocketChannel non-blocking: 0 = nothing yet, -1 = EOF/disconnected
            } catch (Throwable ignored) {
                return -1;
            }
        }
        if (winHandle == null || INVALID_HANDLE_VALUE.equals(winHandle)) {
            return -1;
        }
        try {
            IntByReference avail = new IntByReference(0);
            boolean peekOk = Kernel32Pipe.INSTANCE.PeekNamedPipe(winHandle, null, 0, null, avail, null);
            if (!peekOk) {
                return -1;
            }
            int available = avail.getValue();
            if (available <= 0) {
                return 0;
            }
            int toRead = Math.min(available, buf.length);
            IntByReference got = new IntByReference(0);
            boolean readOk = Kernel32Pipe.INSTANCE.ReadFile(winHandle, buf, toRead, got, null);
            if (!readOk) {
                return -1;
            }
            return got.getValue();
        } catch (Throwable ignored) {
            return -1;
        }
    }

    @Override
    public synchronized void close() {
        if (unixChannel != null) {
            try {
                unixChannel.close();
            } catch (IOException ignored) {
            }
            unixChannel = null;
        }
        if (winHandle != null && !INVALID_HANDLE_VALUE.equals(winHandle)) {
            try {
                Kernel32Pipe.INSTANCE.CloseHandle(winHandle);
            } catch (Throwable ignored) {
            }
            winHandle = INVALID_HANDLE_VALUE;
        }
    }
}
