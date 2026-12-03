package android.hardware;

/** Android SensorEventListener callback interface implemented by {@code me.pou.app.App}. */
public interface SensorEventListener {
    void onSensorChanged(SensorEvent event);
    void onAccuracyChanged(Sensor sensor, int accuracy);
}
