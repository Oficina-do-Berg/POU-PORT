package android.graphics;

import java.awt.Shape;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

/**
 * Vector path backed by Java2D {@link Path2D.Float} compatible with {@code android.graphics.Path}.
 */
public class Path {

    public enum FillType {
        WINDING(0),
        EVEN_ODD(1),
        INVERSE_WINDING(2),
        INVERSE_EVEN_ODD(3);

        final int nativeInt;
        FillType(int ni) { this.nativeInt = ni; }
    }

    public enum Direction {
        CW(0),
        CCW(1);

        final int nativeInt;
        Direction(int ni) { this.nativeInt = ni; }
    }

    private Path2D.Float path2d;
    private FillType fillType = FillType.WINDING;
    private boolean hasCurrentPoint = false;
    private float lastX = 0f;
    private float lastY = 0f;
    private float subpathStartX = 0f;
    private float subpathStartY = 0f;

    public Path() {
        path2d = new Path2D.Float(Path2D.WIND_NON_ZERO);
    }

    public Path(Path src) {
        this();
        if (src != null) {
            set(src);
        }
    }

    private static int toWindingRule(FillType ft) {
        return (ft == FillType.EVEN_ODD || ft == FillType.INVERSE_EVEN_ODD)
                ? Path2D.WIND_EVEN_ODD
                : Path2D.WIND_NON_ZERO;
    }

    public void reset() {
        fillType = FillType.WINDING;
        path2d = new Path2D.Float(Path2D.WIND_NON_ZERO);
        hasCurrentPoint = false;
        lastX = lastY = subpathStartX = subpathStartY = 0f;
    }

    public void rewind() {
        path2d.reset();
        hasCurrentPoint = false;
        lastX = lastY = subpathStartX = subpathStartY = 0f;
    }

    public void set(Path src) {
        if (this == src) return;
        this.fillType = src.fillType;
        this.path2d = (Path2D.Float) src.path2d.clone();
        this.hasCurrentPoint = src.hasCurrentPoint;
        this.lastX = src.lastX;
        this.lastY = src.lastY;
        this.subpathStartX = src.subpathStartX;
        this.subpathStartY = src.subpathStartY;
    }

    public FillType getFillType() {
        return fillType;
    }

    public void setFillType(FillType ft) {
        if (ft == null) ft = FillType.WINDING;
        this.fillType = ft;
        path2d.setWindingRule(toWindingRule(ft));
    }

    public boolean isInverseFillType() {
        return fillType == FillType.INVERSE_WINDING || fillType == FillType.INVERSE_EVEN_ODD;
    }

    public void toggleInverseFillType() {
        fillType = switch (fillType) {
            case WINDING -> FillType.INVERSE_WINDING;
            case EVEN_ODD -> FillType.INVERSE_EVEN_ODD;
            case INVERSE_WINDING -> FillType.WINDING;
            case INVERSE_EVEN_ODD -> FillType.EVEN_ODD;
        };
    }

    public boolean isEmpty() {
        return !hasCurrentPoint && path2d.getCurrentPoint() == null;
    }

    private void ensureCurrentPoint() {
        if (!hasCurrentPoint) {
            moveTo(0f, 0f);
        }
    }

    public void moveTo(float x, float y) {
        path2d.moveTo(x, y);
        hasCurrentPoint = true;
        lastX = subpathStartX = x;
        lastY = subpathStartY = y;
    }

    public void rMoveTo(float dx, float dy) {
        if (!hasCurrentPoint) {
            moveTo(dx, dy);
        } else {
            moveTo(lastX + dx, lastY + dy);
        }
    }

    public void lineTo(float x, float y) {
        ensureCurrentPoint();
        path2d.lineTo(x, y);
        lastX = x;
        lastY = y;
    }

    public void rLineTo(float dx, float dy) {
        ensureCurrentPoint();
        lineTo(lastX + dx, lastY + dy);
    }

    public void quadTo(float x1, float y1, float x2, float y2) {
        ensureCurrentPoint();
        path2d.quadTo(x1, y1, x2, y2);
        lastX = x2;
        lastY = y2;
    }

    public void rQuadTo(float dx1, float dy1, float dx2, float dy2) {
        ensureCurrentPoint();
        quadTo(lastX + dx1, lastY + dy1, lastX + dx2, lastY + dy2);
    }

    public void cubicTo(float x1, float y1, float x2, float y2, float x3, float y3) {
        ensureCurrentPoint();
        path2d.curveTo(x1, y1, x2, y2, x3, y3);
        lastX = x3;
        lastY = y3;
    }

    public void rCubicTo(float dx1, float dy1, float dx2, float dy2, float dx3, float dy3) {
        ensureCurrentPoint();
        cubicTo(lastX + dx1, lastY + dy1, lastX + dx2, lastY + dy2, lastX + dx3, lastY + dy3);
    }

    public void close() {
        if (hasCurrentPoint) {
            path2d.closePath();
            lastX = subpathStartX;
            lastY = subpathStartY;
        }
    }

    public void addRect(RectF rect, Direction dir) {
        addRect(rect.left, rect.top, rect.right, rect.bottom, dir);
    }

    public void addRect(float left, float top, float right, float bottom, Direction dir) {
        if (dir == Direction.CCW) {
            moveTo(left, top);
            lineTo(left, bottom);
            lineTo(right, bottom);
            lineTo(right, top);
            close();
        } else {
            moveTo(left, top);
            lineTo(right, top);
            lineTo(right, bottom);
            lineTo(left, bottom);
            close();
        }
    }

    public void addOval(RectF oval, Direction dir) {
        addOval(oval.left, oval.top, oval.right, oval.bottom, dir);
    }

    public void addOval(float left, float top, float right, float bottom, Direction dir) {
        Shape ellipse = new Ellipse2D.Float(left, top, right - left, bottom - top);
        path2d.append(ellipse, false);
        hasCurrentPoint = true;
        var cp = path2d.getCurrentPoint();
        if (cp != null) {
            lastX = subpathStartX = (float) cp.getX();
            lastY = subpathStartY = (float) cp.getY();
        }
    }

    public void addCircle(float x, float y, float radius, Direction dir) {
        addOval(x - radius, y - radius, x + radius, y + radius, dir);
    }

    public void addRoundRect(RectF rect, float rx, float ry, Direction dir) {
        addRoundRect(rect.left, rect.top, rect.right, rect.bottom, rx, ry, dir);
    }

    public void addRoundRect(float left, float top, float right, float bottom, float rx, float ry, Direction dir) {
        Shape rr = new RoundRectangle2D.Float(left, top, right - left, bottom - top, rx * 2f, ry * 2f);
        path2d.append(rr, false);
        hasCurrentPoint = true;
        var cp = path2d.getCurrentPoint();
        if (cp != null) {
            lastX = subpathStartX = (float) cp.getX();
            lastY = subpathStartY = (float) cp.getY();
        }
    }

    public void addArc(RectF oval, float startAngle, float sweepAngle) {
        addArc(oval.left, oval.top, oval.right, oval.bottom, startAngle, sweepAngle);
    }

    public void addArc(float left, float top, float right, float bottom, float startAngle, float sweepAngle) {
        arcTo(left, top, right, bottom, startAngle, sweepAngle, true);
    }

    public void arcTo(RectF oval, float startAngle, float sweepAngle) {
        arcTo(oval.left, oval.top, oval.right, oval.bottom, startAngle, sweepAngle, false);
    }

    public void arcTo(RectF oval, float startAngle, float sweepAngle, boolean forceMoveTo) {
        arcTo(oval.left, oval.top, oval.right, oval.bottom, startAngle, sweepAngle, forceMoveTo);
    }

    public void arcTo(float left, float top, float right, float bottom,
                      float startAngle, float sweepAngle, boolean forceMoveTo) {
        Arc2D.Float arc = new Arc2D.Float(
                left, top, right - left, bottom - top,
                -startAngle, -sweepAngle, Arc2D.OPEN
        );
        boolean connect = !forceMoveTo && hasCurrentPoint;
        path2d.append(arc, connect);
        hasCurrentPoint = true;
        var endPt = arc.getEndPoint();
        lastX = (float) endPt.getX();
        lastY = (float) endPt.getY();
        if (!connect) {
            var startPt = arc.getStartPoint();
            subpathStartX = (float) startPt.getX();
            subpathStartY = (float) startPt.getY();
        }
    }

    public void addPath(Path src) {
        if (src != null) {
            path2d.append(src.path2d, false);
            if (src.hasCurrentPoint) {
                hasCurrentPoint = true;
                lastX = src.lastX;
                lastY = src.lastY;
                subpathStartX = src.subpathStartX;
                subpathStartY = src.subpathStartY;
            }
        }
    }

    public void addPath(Path src, float dx, float dy) {
        if (src != null) {
            Matrix m = new Matrix();
            m.setTranslate(dx, dy);
            addPath(src, m);
        }
    }

    public void addPath(Path src, Matrix matrix) {
        if (src != null) {
            Shape s = (matrix != null && !matrix.isIdentity())
                    ? matrix.toAffineTransform().createTransformedShape(src.path2d)
                    : src.path2d;
            path2d.append(s, false);
            if (src.hasCurrentPoint) {
                hasCurrentPoint = true;
                var cp = path2d.getCurrentPoint();
                if (cp != null) {
                    lastX = (float) cp.getX();
                    lastY = (float) cp.getY();
                }
            }
        }
    }

    public void offset(float dx, float dy) {
        offset(dx, dy, this);
    }

    public void offset(float dx, float dy, Path dst) {
        Matrix m = new Matrix();
        m.setTranslate(dx, dy);
        transform(m, dst);
    }

    public void transform(Matrix matrix) {
        transform(matrix, this);
    }

    public void transform(Matrix matrix, Path dst) {
        Path target = (dst != null) ? dst : this;
        Path2D.Float transformed = new Path2D.Float(toWindingRule(fillType));
        if (matrix != null && !matrix.isIdentity()) {
            transformed.append(matrix.toAffineTransform().createTransformedShape(path2d), false);
        } else {
            transformed.append(path2d, false);
        }
        target.fillType = this.fillType;
        target.path2d = transformed;
        target.hasCurrentPoint = this.hasCurrentPoint;
        var cp = transformed.getCurrentPoint();
        if (cp != null) {
            target.lastX = (float) cp.getX();
            target.lastY = (float) cp.getY();
        }
    }

    public void computeBounds(RectF bounds, boolean exact) {
        if (bounds == null) return;
        Rectangle2D r = path2d.getBounds2D();
        if (r.isEmpty() && !hasCurrentPoint) {
            bounds.setEmpty();
        } else {
            bounds.set((float) r.getMinX(), (float) r.getMinY(),
                    (float) r.getMaxX(), (float) r.getMaxY());
        }
    }

    /** Expose the underlying Java2D {@link Shape} for {@link Canvas} rendering and clipping. */
    public Shape toShape() {
        return path2d;
    }
}
