package android.view;

import pou.pc.core.PouRuntimeConfig;

/** Android WindowManager interface and default desktop implementation. */
public interface WindowManager {
    Display getDefaultDisplay();

    final class StubImpl implements WindowManager {
        private final Display display;

        public StubImpl() {
            this(PouRuntimeConfig.getDefault());
        }

        public StubImpl(PouRuntimeConfig config) {
            this.display = new Display(config);
        }

        @Override
        public Display getDefaultDisplay() {
            return display;
        }
    }
}
