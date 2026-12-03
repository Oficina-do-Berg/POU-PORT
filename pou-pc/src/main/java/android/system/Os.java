package android.system;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Android Os POSIX shim backed by {@link Files}. */
public final class Os {
    public static StructStat stat(String path) throws ErrnoException {
        try {
            Path p = Paths.get(path);
            if (!Files.exists(p)) {
                throw new ErrnoException("stat", 2, null);
            }
            int mode = Files.isDirectory(p) ? OsConstants.S_IFDIR
                    : (Files.isSymbolicLink(p) ? OsConstants.S_IFLNK : OsConstants.S_IFREG);
            return new StructStat(mode);
        } catch (ErrnoException e) {
            throw e;
        } catch (Exception e) {
            throw new ErrnoException("stat", 5, e);
        }
    }

    public static String readlink(String path) throws ErrnoException {
        try {
            Path target = Files.readSymbolicLink(Paths.get(path));
            return target.toString();
        } catch (IOException e) {
            throw new ErrnoException("readlink", 22, e);
        }
    }
}
