package android.text;

import android.graphics.Canvas;
import android.graphics.Paint;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Multi-line word-wrapping text layout implementing Android's {@link StaticLayout}.
 * Uses {@link TextPaint#measureText(String)} for wrapping and draws wrapped lines with
 * {@link Canvas#drawText(String, float, float, Paint)} respecting {@link Layout.Alignment}
 * and line spacing parameters.
 */
public class StaticLayout extends Layout {
    private record Line(String text, float width) {}

    private final CharSequence source;
    private final TextPaint paint;
    private final int outerWidth;
    private final Alignment alignment;
    private final float spacingMult;
    private final float spacingAdd;
    private final boolean includePad;
    private final List<Line> lines;
    private final float firstLineBaseline;
    private final int lineHeight;
    private final int totalHeight;

    public StaticLayout() {
        this("", new TextPaint(), 0, Alignment.ALIGN_NORMAL, 1.0f, 0.0f, false);
    }

    public StaticLayout(
            CharSequence source,
            TextPaint paint,
            int width,
            Alignment align,
            float spacingmult,
            float spacingadd,
            boolean includepad) {
        this.source = source != null ? source : "";
        this.paint = paint != null ? paint : new TextPaint();
        this.outerWidth = Math.max(0, width);
        this.alignment = align != null ? align : Alignment.ALIGN_NORMAL;
        this.spacingMult = spacingmult > 0.0f ? spacingmult : 1.0f;
        this.spacingAdd = spacingadd;
        this.includePad = includepad;

        float textSize = Math.max(1.0f, this.paint.getTextSize());
        Paint.FontMetrics fm = this.paint.getFontMetrics();
        float rawAscent = fm != null ? Math.abs(fm.ascent) : 0.0f;
        float ascent = rawAscent > 0.0f ? rawAscent : textSize * 0.85f;
        float rawDescent = fm != null ? Math.abs(fm.descent) : 0.0f;
        float descent = rawDescent > 0.0f ? rawDescent : textSize * 0.22f;

        int padExtra = this.includePad ? Math.max(1, Math.round(textSize * 0.1f)) : 0;
        this.firstLineBaseline = ascent + padExtra;
        this.lineHeight = Math.max(1, Math.round((ascent + descent) * this.spacingMult + this.spacingAdd));

        this.lines = layoutLines(this.source.toString(), this.paint, this.outerWidth);
        int baseTotal = Math.max(1, this.lines.size()) * this.lineHeight;
        this.totalHeight = baseTotal + padExtra * 2;
    }

    private static List<Line> layoutLines(String text, TextPaint paint, int maxWidth) {
        List<Line> out = new ArrayList<>();
        String[] paragraphs = text.split("\n", -1);
        for (String para : paragraphs) {
            if (para.isEmpty()) {
                out.add(new Line("", 0.0f));
                continue;
            }
            if (maxWidth <= 0) {
                out.add(new Line(para, paint.measureText(para)));
                continue;
            }
            wrapParagraph(para, paint, maxWidth, out);
        }
        if (out.isEmpty()) {
            out.add(new Line("", 0.0f));
        }
        return out;
    }

    private static void wrapParagraph(String para, TextPaint paint, int maxWidth, List<Line> out) {
        StringBuilder current = new StringBuilder();
        int idx = 0;
        int len = para.length();
        while (idx < len) {
            // Consume next whitespace run + word token cleanly
            int spaceStart = idx;
            while (idx < len && Character.isWhitespace(para.charAt(idx))) {
                idx++;
            }
            String spaces = para.substring(spaceStart, idx);
            int wordStart = idx;
            while (idx < len && !Character.isWhitespace(para.charAt(idx))) {
                idx++;
            }
            String word = para.substring(wordStart, idx);
            if (word.isEmpty()) {
                continue;
            }

            if (current.isEmpty()) {
                appendWordWithCharBreak(word, paint, maxWidth, current, out);
            } else {
                String candidate = current + (spaces.isEmpty() ? " " : spaces) + word;
                if (paint.measureText(candidate) <= maxWidth) {
                    current.setLength(0);
                    current.append(candidate);
                } else {
                    String finished = current.toString();
                    out.add(new Line(finished, paint.measureText(finished)));
                    current.setLength(0);
                    appendWordWithCharBreak(word, paint, maxWidth, current, out);
                }
            }
        }
        if (!current.isEmpty()) {
            String finished = current.toString();
            out.add(new Line(finished, paint.measureText(finished)));
        }
    }

    private static void appendWordWithCharBreak(
            String word, TextPaint paint, int maxWidth, StringBuilder current, List<Line> out) {
        if (paint.measureText(word) <= maxWidth) {
            current.append(word);
            return;
        }
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            String next = current.toString() + c;
            if (!current.isEmpty() && paint.measureText(next) > maxWidth) {
                String finished = current.toString();
                out.add(new Line(finished, paint.measureText(finished)));
                current.setLength(0);
            }
            current.append(c);
        }
    }

    @Override
    public int getHeight() {
        return totalHeight;
    }

    @Override
    public int getLineCount() {
        return lines.size();
    }

    public List<String> getLineStrings() {
        List<String> result = new ArrayList<>(lines.size());
        for (Line l : lines) {
            result.add(l.text());
        }
        return Collections.unmodifiableList(result);
    }

    public int getWidth() {
        return outerWidth;
    }

    @Override
    public void draw(Canvas canvas) {
        if (canvas == null) {
            return;
        }
        Paint.Align paintAlign = paint.getTextAlign();
        float y = firstLineBaseline;
        for (Line line : lines) {
            float x = computeLineX(line.width(), paintAlign);
            canvas.drawText(line.text(), x, y, paint);
            y += lineHeight;
        }
    }

    private float computeLineX(float lineWidth, Paint.Align paintAlign) {
        if (paintAlign == Paint.Align.CENTER) {
            return outerWidth * 0.5f;
        }
        if (paintAlign == Paint.Align.RIGHT) {
            return outerWidth;
        }
        return switch (alignment) {
            case ALIGN_CENTER -> Math.max(0.0f, (outerWidth - lineWidth) * 0.5f);
            case ALIGN_OPPOSITE -> Math.max(0.0f, outerWidth - lineWidth);
            case ALIGN_NORMAL -> 0.0f;
        };
    }
}
