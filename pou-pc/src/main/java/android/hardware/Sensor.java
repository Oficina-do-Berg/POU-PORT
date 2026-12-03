package android.hardware;

/** Android Sensor descriptor. */
public class Sensor {
    public static final int TYPE_ACCELEROMETER = 1;

    private final int type;
    private final String name;

    public Sensor() {
        this(TYPE_ACCELEROMETER, "Accelerometer");
    }

    public Sensor(int type, String name) {
        this.type = type;
        this.name = name;
    }

    public int getType() {
        return type;
    }

    public String getName() {
        return name;
    }
}
