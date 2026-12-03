package android.view;

import android.content.Context;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Android ViewGroup container managing child {@link View} hierarchies and {@link #findViewById(int)}. */
public class ViewGroup extends View implements ViewParent {

    public static class LayoutParams {
        public static final int MATCH_PARENT = -1;
        public static final int WRAP_CONTENT = -2;

        public int width;
        public int height;

        public LayoutParams() {
            this(WRAP_CONTENT, WRAP_CONTENT);
        }

        public LayoutParams(int width, int height) {
            this.width = width;
            this.height = height;
        }
    }

    private final List<View> children = new ArrayList<>();

    public ViewGroup() {
        super();
    }

    public ViewGroup(Context context) {
        super(context);
    }

    public void addView(View child) {
        if (child != null) {
            addView(child, child.getLayoutParams());
        }
    }

    public void addView(View child, LayoutParams params) {
        if (child == null) {
            return;
        }
        if (params != null) {
            child.setLayoutParams(params);
        }
        child.setParent(this);
        children.add(child);
    }

    public void removeView(View view) {
        if (view != null && children.remove(view)) {
            if (view.getParent() == this) {
                view.setParent(null);
            }
        }
    }

    public int getChildCount() {
        return children.size();
    }

    public View getChildAt(int index) {
        return children.get(index);
    }

    public List<View> getChildren() {
        return Collections.unmodifiableList(children);
    }

    @Override
    public View findViewById(int id) {
        View self = super.findViewById(id);
        if (self != null) {
            return self;
        }
        for (View child : children) {
            View match = child.findViewById(id);
            if (match != null) {
                return match;
            }
        }
        return null;
    }
}
