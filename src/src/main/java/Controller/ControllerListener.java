package Controller;

public interface ControllerListener {
    void onSpeedChanged(int newSpeed);
    void onEmergencyTriggered(boolean isActive);
    void onMineDropped();
    void onSteerChanged(float steer);
}
