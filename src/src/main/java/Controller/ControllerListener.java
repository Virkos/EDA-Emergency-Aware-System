package Controller;

public interface ControllerListener {
    void onSpeedChanged(int newSpeed);
    void onEmergencyTriggered();
    void onMineDropped();
    void onSteerChanged(float steer);
}
