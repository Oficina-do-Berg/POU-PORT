package android.database;

/** Minimal Android Cursor shim. */
public interface Cursor {
    int getCount();
    int getColumnIndex(String columnName);
    boolean moveToNext();
    int getInt(int columnIndex);
    long getLong(int columnIndex);
    void close();

    final class StubImpl implements Cursor {
        @Override
        public int getCount() {
            return 0;
        }

        @Override
        public int getColumnIndex(String columnName) {
            return -1;
        }

        @Override
        public boolean moveToNext() {
            return false;
        }

        @Override
        public int getInt(int columnIndex) {
            return 0;
        }

        @Override
        public long getLong(int columnIndex) {
            return 0L;
        }

        @Override
        public void close() {}
    }
}
