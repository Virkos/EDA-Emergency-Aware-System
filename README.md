# Hyperdrive Distributed System

A distributed, event-driven system for controlling Anki Overdrive vehicles. This project demonstrates a decoupled architecture using MQTT for communication, Java 21 Virtual Threads for concurrency, and a centralized Orchestrator for system topology management.

## 🚀 Key Features

* **Distributed Architecture**: Components communicate entirely asynchronously via MQTT.
* **Java 21 Virtual Threads**: High-throughput message handling without blocking OS threads.
* **Safety Layer (Emergency Service)**: A mediation service that intercepts commands and enforces emergency stops ("Panic Button").
* **Gameplay Mechanics (Mine Service)**: A service that tracks vehicle positions and triggers hazards (virtual mines).
* **Dual-Mode Remote Control**:
    * **GUI**: JavaFX dashboard with speed gauges, lane changing, and "Sport Mode".
    * **CLI**: Command-line interface for headless operation.
    * **Gamepad Support**: Native support for Xbox/PlayStation controllers via JInput.
* **Orchestrator**: Interactive console for discovering vehicles and "wiring" services together dynamically.

---

## 🛠️ Tech Stack

* **Language**: Java 21
* **Build Tool**: Maven
* **Messaging**: Eclipse Paho MQTT v5
* **UI**: JavaFX (Controls, FXML)
* **Serialization**: Jackson (JSON)
* **Input**: JInput (Gamepads)
* **Containerization**: Docker & Docker Compose

---

## 📦 Project Structure

### 1. Orchestrator (`Orchestrator.java`)
The central management console. It does not control cars directly but "wires" the system by sending configuration payloads to other services.
* **Discover**: Finds available Anki vehicles on the network.
* **Connect**: Establishes connections to specific vehicles.
* **Deploy**: Configures the topology (e.g., wiring `RemoteControl` -> `EmergencyService` -> `Vehicle`).

### 2. Remote Control (`RemoteControlMain.java`)
The driver's interface. It can be launched in two modes:
* **GUI Mode**: `java ... RemoteControl.Launcher --group=Group1`
* **CLI Mode**: `java ... RemoteControl.Launcher no-gui --group=Group1`

### 3. Emergency Service (`EmergencyService.java`)
A middleware that sits between the Remote Control and the physical vehicle.
* **Mediation**: Rewrites topics to pass commands through only when safe.
* **Panic Button**: Blocks all commands and halts vehicles when triggered via the `EmergencyGUI`.

### 4. Mine Service (`MineService.java`)
Tracks vehicle location updates to detect collisions with virtual "mines". If a mine is hit, it triggers an emergency stop for that group.

---

## 🚀 How to Run

### Prerequisites
* JDK 21
* Maven 3.9+
* An MQTT Broker (e.g., Mosquitto) running on port `1883`.

### Option A: Monolithic Launch (Dev Mode)
The `SystemLauncher` starts **all** components (Background Services + GUIs) in separate processes on your local machine.

1.  Build the project:
    ```bash
    mvn clean package
    ```
2.  Run the System Launcher:
    ```bash
    java -cp target/ch.groupd.project-1.0-SNAPSHOT.jar Launcher.SystemLauncher
    ```
    *This will launch:*
    * 1x MineService
    * 2x Emergency Services (Group1, Group2)
    * 2x Remote Controls (Group1, Group2)
    * 1x MineService GUI
    * 1x Orchestrator (Interactive in your terminal)

### Option B: Docker Hybrid Mode
Run the backend services in Docker containers and the UIs locally.

1.  **Start Backend Services**:
    ```bash
    docker-compose up --build
    ```
    *This starts `mine-service`, `emergency-g1`, and `emergency-g2` in containers*.

2.  **Start Clients (UIs)**:
    ```bash
    java -cp target/ch.groupd.project-1.0-SNAPSHOT.jar Launcher.ClientLauncher
    ```
    *This starts the JavaFX GUIs and the Orchestrator*.

---

## 🎮 Gamepad Controls

If a compatible controller is detected (Xbox/PlayStation), the following mappings apply:

| Input | Action |
| :--- | :--- |
| **Left Stick Y** | Speed Control |
| **Right Trigger** | Acceleration (Forward) |
| **X / Square** | Lane Change Left |
| **B / Circle** | Lane Change Right |
| **A / Cross** | **Emergency Stop** |
| **D-Pad** | Light Effects (Up: Steady, Down: Off, L/R: Police/Pulse) |

---

## ⚙️ Configuration

The system uses the following environment variables:

* `MQTT_BROKER_URL`: Defaults to `tcp://10.42.0.1:1883` if not set.