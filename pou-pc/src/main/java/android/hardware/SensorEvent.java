package android.hardware;

/** Android SensorEvent carrying 3-axis {@link #values} for tilt minigames. */
public class SensorEvent {
    public Sensor sensor;
    public float[] values;
    public long timestamp;

    public SensorEvent() {
        this.values = new float[3];
    }

    public SensorEvent(Sensor sensor, float[] values, long timestamp) {
        this.sensor = sensor;
        this.values = values != null ? values : new float[3];
        this.timestamp = timestamp;
    }
}
