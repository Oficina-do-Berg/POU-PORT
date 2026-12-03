package android.graphics;

/**
 * Base shader class compatible with {@code android.graphics.Shader}.
 */
public class Shader {

    public enum TileMode {
        CLAMP(0),
        REPEAT(1),
        MIRROR(2);

        final int nativeInt;
        TileMode(int ni) { this.nativeInt = ni; }
    }

    private Matrix localMatrix;

    public Shader() {}

    public boolean getLocalMatrix(Matrix localM) {
        if (localMatrix != null) {
            localM.set(localMatrix);
            return !localMatrix.isIdentity();
        }
        localM.reset();
        return false;
    }

    public void setLocalMatrix(Matrix localM) {
        if (localM == null || localM.isIdentity()) {
            localMatrix = null;
        } else {
            if (localMatrix == null) {
                localMatrix = new Matrix(localM);
            } else {
                localMatrix.set(localM);
            }
        }
    }

    Matrix internalGetLocalMatrix() {
        return localMatrix;
    }
}
