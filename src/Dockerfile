# Stage 1: Build the JAR
FROM maven:3.9.6-eclipse-temurin-21 AS build
WORKDIR /app

# Copy configuration and download dependencies first (caching layer)
COPY pom.xml .
RUN mvn dependency:go-offline

# Copy source code and build
COPY src ./src
RUN mvn clean package -DskipTests

# Stage 2: Create the Runtime Image (Lighter)
FROM eclipse-temurin:21-jre
WORKDIR /app

# Copy the compiled JAR from the build stage
# Note: This name matches your pom.xml artifactId and version
COPY --from=build /app/target/ch.groupd.project-1.0-SNAPSHOT.jar app.jar

# Set the default broker IP (can be overridden in docker-compose)
# Using the default IP found in your MqttCustomClient.java
ENV MQTT_BROKER_URL=tcp://10.42.0.1:1883

# We don't set a specific ENTRYPOINT here so docker-compose can choose which class to run