package android.hardware;

import pou.pc.core.PouRuntimeConfig;
import pou.pc.core.TiltController;

/** Android SensorManager wired to {@link TiltController} for desktop keyboard/gamepad tilt controls. */
public class SensorManager {
    public static final int SENSOR_DELAY_FASTEST = 0;
    public static final int SENSOR_DELAY_GAME = 1;
    public static final int SENSOR_DELAY_UI = 2;
    public static final int SENSOR_DELAY_NORMAL = 3;

    private final TiltController tiltController;

    public SensorManager() {
        this(PouRuntimeConfig.getDefault().getTiltController());
    }

    public SensorManager(TiltController tiltController) {
        this.tiltController = tiltController != null
                ? tiltController
                : PouRuntimeConfig.getDefault().getTiltController();
    }

    public Sensor getDefaultSensor(int type) {
        if (type == Sensor.TYPE_ACCELEROMETER) {
            return tiltController.getAccelerometer();
        }
        return null;
    }

    public boolean registerListener(SensorEventListener listener, Sensor sensor, int samplingPeriodUs) {
        if (listener == null || sensor == null || sensor.getType() != Sensor.TYPE_ACCELEROMETER) {
            return false;
        }
        return tiltController.registerListener(listener);
    }

    public void unregisterListener(SensorEventListener listener) {
        tiltController.unregisterListener(listener);
    }
}
