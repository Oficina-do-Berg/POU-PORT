package android.os;

import java.io.Closeable;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.RandomAccessFile;

/** Android ParcelFileDescriptor shim backed by {@link RandomAccessFile}. */
public class ParcelFileDescriptor implements Parcelable, Closeable {
    public static final int MODE_READ_ONLY = 0x10000000;
    public static final int MODE_WRITE_ONLY = 0x20000000;
    public static final int MODE_READ_WRITE = 0x30000000;

    private RandomAccessFile raf;
    private FileDescriptor fd;

    public ParcelFileDescriptor() {
        this.fd = new FileDescriptor();
    }

    private ParcelFileDescriptor(RandomAccessFile raf) throws IOException {
        this.raf = raf;
        this.fd = raf != null ? raf.getFD() : new FileDescriptor();
    }

    public static ParcelFileDescriptor open(File file, int mode) throws FileNotFoundException {
        if (file == null) {
            throw new FileNotFoundException("file is null");
        }
        String access = (mode & MODE_WRITE_ONLY) != 0 ? "rw" : "r";
        try {
            return new ParcelFileDescriptor(new RandomAccessFile(file, access));
        } catch (IOException e) {
            FileNotFoundException fnfe = new FileNotFoundException(e.getMessage());
            fnfe.initCause(e);
            throw fnfe;
        }
    }

    public FileDescriptor getFileDescriptor() {
        return fd != null ? fd : new FileDescriptor();
    }

    public int getFd() {
        return 0;
    }

    @Override
    public void close() throws IOException {
        if (raf != null) {
            raf.close();
        }
    }
}
