package Launcher;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * SystemLauncher
 * Launches the entire Hyperdrive Distributed System.
 * * Components launched:
 * 1. MineService
 * 2. EmergencyService (Group 1)
 * 3. EmergencyService (Group 2)
 * 4. RemoteControl (Group 1)
 * 5. RemoteControl (Group 2)
 * 6. Orchestrator (Interactive)
 */
public class SystemLauncher {
    public static boolean debug = false;

    public static void main(String[] args) {
        try {
            System.out.println("=== Booting Hyperdrive System ===");

            // 1. Start Background Services
            Process mine = startProcess("Mine.MineService");
            Process emg1 = startProcess("Emergency.EmergencyService", "--group=Group1");
            Process emg2 = startProcess("Emergency.EmergencyService", "--group=Group2");

            // 2. Start GUIs
            // Note: We launch these as separate processes because JavaFX allows only one Application instance per JVM.
            Process rc1  = startProcess("RemoteControl.Launcher", "--group=Group1");
            Process rc2  = startProcess("RemoteControl.Launcher", "--group=Group2");
            Process mineGui = startProcess("Mine.MineServiceGUI","");

            System.out.println(">>> All background services and GUIs launched.");
            System.out.println(">>> Starting Orchestrator in interactive mode...");
            System.out.println("------------------------------------------------");

            // 3. Start Orchestrator (Inherit IO so you can type commands in this console)
            startProcessInteractive("Orchestrator.Orchestrator");

            // Cleanup when Orchestrator exits
            System.out.println("\n>>> Orchestrator exited. Shutting down system...");
            killProcess(rc1);
            killProcess(rc2);
            killProcess(mineGui);
            killProcess(emg1);
            killProcess(emg2);
            killProcess(mine);
            System.out.println(">>> System Shutdown Complete.");

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Helper to start a Java class in a new process (Background).
     */
    private static Process startProcess(String className, String... params) throws IOException {
        String javaHome = System.getProperty("java.home");
        String javaBin = javaHome + File.separator + "bin" + File.separator + "java";
        String classpath = System.getProperty("java.class.path");

        List<String> command = new ArrayList<>();
        command.add(javaBin);
        command.add("-cp");
        command.add(classpath);
        command.add(className);
        for (String param : params) {
            command.add(param);
        }

        ProcessBuilder builder = new ProcessBuilder(command);
        if (debug) {
            builder.inheritIO();
        }
        else {
            builder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            builder.redirectError(ProcessBuilder.Redirect.INHERIT);
        }

        return builder.start();
    }

    /**
     * Helper to start a Java class in a new process (Interactive/Foreground).
     * This waits for the process to finish.
     */
    private static void startProcessInteractive(String className) throws IOException, InterruptedException {
        String javaHome = System.getProperty("java.home");
        String javaBin = javaHome + File.separator + "bin" + File.separator + "java";
        String classpath = System.getProperty("java.class.path");

        ProcessBuilder builder = new ProcessBuilder(
                javaBin, "-cp", classpath, className
        );
        builder.inheritIO(); // Connects stdin/stdout to the current terminal
        Process process = builder.start();
        process.waitFor();
    }

    private static void killProcess(Process p) {
        if (p != null && p.isAlive()) {
            p.destroyForcibly();
        }
    }
}