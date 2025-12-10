package Controller;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public class VehicleSetup {
    private final AtomicInteger speed = new AtomicInteger(0);
    private final AtomicBoolean emergency = new AtomicBoolean(false);
    private final AtomicBoolean mineDropped  = new AtomicBoolean(false);
    private volatile float steer = 0.0f;

    public int getSpeed() {
        return speed.get();
    }
    public void setSpeed(int speed) {
        this.speed.set(speed);
    }
    public int addSpeed(int delta) {
        return speed.addAndGet(delta);
    }
    public boolean isEmergency() {
        return emergency.get();
    }
    public void setEmergency(boolean emergency) {
        this.emergency.set(emergency);
    }
    public boolean isMineDropped() {
        return mineDropped.get();
    }
    public void setMineDropped(boolean mineDropped) {
        this.mineDropped.set(mineDropped);
    }

    public float getSteer() {
        return steer;
    }
    public void setSteer(float steer) {
        this.steer = steer;
    }
}
