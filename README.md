# EDA Emergency Aware System (Hyperdrive)

**Course:** Process Control
**Date:** 2025-11-25
**Authors:** Jérémie Gremaud, Edison Kurteshi, Xavier Rueda

## Project Overview

This project implements a distributed framework for controlling Anki Overdrive autonomous vehicles using an Event-Driven Architecture (EDA) over MQTT.
The system prioritizes safety and flexibility by decoupling components into microservices.

Key features include:
* **Decoupled Design:** Separate services for Control, Safety, and Orchestration communicating via MQTT.
* **Safety Mediator:** An Emergency Service acting as a software-based Circuit Breaker to enforce emergency stops.
* **Dynamic Orchestration:** A runtime configuration tool to bind services and vehicles dynamically.

## Prerequisites

* **Java 21**
* **Maven** (for dependency management)
* **MQTT Broker:** An active MQTT broker (e.g., Mosquitto).
    * *Note:* The default configuration expects a broker at `tcp://10.42.0.1:1883`. Please update `src/main/java/utils/MqttCustomClient.java` if your broker is located elsewhere.
* **Anki Overdrive Hardware:** Vehicles and track.

## Installation

Clone the repository and build the project using Maven:

```bash
mvn clean install