package smartroute.cli;

import smartroute.core.Graph;
import smartroute.core.Location;
import smartroute.core.Road;
import smartroute.util.JsonParser;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Scanner;

/**
 * Command-Line Interface implementing Interface Specification A.
 * Supports running commands interactively or as direct application arguments.
 */
public class CLIApp {
    private static final String DATA_FILE = "data/city_map.json";
    private static Graph graph = new Graph();

    public static void main(String[] args) {
        loadState();

        if (args.length > 0) {
            // Run single command from arguments
            String fullCmd = String.join(" ", args);
            executeCommand(fullCmd);
        } else {
            // Interactive CLI loop
            System.out.println("TERMINAL CONSOLE - SMARTROUTE CLI ENGINE V1.0.4");
            System.out.println("Type your command (or 'exit' to quit). Prefix with 'smartroute' optional.");
            Scanner scanner = new Scanner(System.in);
            while (true) {
                System.out.print("$ ");
                if (!scanner.hasNextLine()) break;
                String input = scanner.nextLine().trim();
                if (input.equalsIgnoreCase("exit") || input.equalsIgnoreCase("quit")) {
                    break;
                }
                if (input.isEmpty()) continue;
                executeCommand(input);
            }
            scanner.close();
        }
    }

    private static void executeCommand(String cmd) {
        // Strip leading 'smartroute' if present
        if (cmd.startsWith("smartroute ")) {
            cmd = cmd.substring(11).trim();
        }

        if (cmd.equals("--init-city")) {
            synchronized (graph) {
                graph = new Graph();
                saveState();
            }
            System.out.println("[SUCCESS] Initialized clean city topology space.");
        } else if (cmd.startsWith("--add-node")) {
            String type = extractParam(cmd, "type");
            String name = extractParam(cmd, "name");
            if (name == null || type == null) {
                System.out.println("[ERROR] Usage: --add-node type=\"Type\" name=\"Name\"");
                return;
            }
            // Give it random coords or default
            double x = Math.round(Math.random() * 1000.0) / 10.0;
            double y = Math.round(Math.random() * 1000.0) / 10.0;
            synchronized (graph) {
                boolean added = graph.addLocation(new Location(name, type, x, y));
                if (added) {
                    saveState();
                    System.out.println("[SUCCESS] Added Location Node: '" + name + "' [Type: " + type + "]");
                } else {
                    System.out.println("[FAILED] Collision: Node name '" + name + "' already exists.");
                }
            }
        } else if (cmd.startsWith("--add-road")) {
            String from = extractParam(cmd, "from");
            String to = extractParam(cmd, "to");
            String distStr = extractParam(cmd, "distance");
            String bidirStr = extractParam(cmd, "bidirectional");

            if (from == null || to == null || distStr == null) {
                System.out.println("[ERROR] Usage: --add-road from=\"Name\" to=\"Name\" distance=X [bidirectional=true/false]");
                return;
            }

            double distance = Double.parseDouble(distStr);
            boolean bidirectional = bidirStr == null || Boolean.parseBoolean(bidirStr);

            synchronized (graph) {
                boolean added = graph.addRoad(from, to, distance, bidirectional);
                if (added) {
                    saveState();
                    if (bidirectional) {
                        System.out.println("[SUCCESS] Established bidirectional link: " + from + " <--> " + to + " (Cost: " + distance + ")");
                    } else {
                        System.out.println("[SUCCESS] Established directional link: " + from + " --> " + to + " (Cost: " + distance + ")");
                    }
                } else {
                    System.out.println("[FAILED] Missing endpoints for road: verify locations exist.");
                }
            }
        } else if (cmd.startsWith("--find-path")) {
            String from = extractParam(cmd, "from");
            String to = extractParam(cmd, "to");
            if (from == null || to == null) {
                System.out.println("[ERROR] Usage: --find-path from=\"Name\" to=\"Name\"");
                return;
            }

            synchronized (graph) {
                if (!graph.hasLocation(from) || !graph.hasLocation(to)) {
                    System.out.println("[ROUTE FAILED] Target unreachable. Error Code: ERR_GRAPH_DISCONNECTED");
                    System.out.println("Reason: One or both of specified location coordinates do not exist in current state.");
                    return;
                }
                Graph.PathResult path = graph.findShortestPath(from, to);
                if (path == null) {
                    System.out.println("[ROUTE FAILED] Target unreachable. Error Code: ERR_GRAPH_DISCONNECTED");
                    System.out.println("Reason: Active structural paths between specified coordinates do not exist in current state.");
                } else {
                    System.out.println("[ROUTE FOUND] Optimal path to target verified.");
                    System.out.println("Path Sequence: " + String.join(" -> ", path.getNodes()));
                    System.out.println("Total Cost   : " + String.format("%.2f", path.getTotalCost()) + " km");
                    System.out.println("Status       : Optimal (Current Grid Active)");
                }
            }
        } else if (cmd.startsWith("--update-road-status")) {
            String from = extractParam(cmd, "from");
            String to = extractParam(cmd, "to");
            String status = extractParam(cmd, "status"); // CLOSED or ACTIVE

            if (from == null || to == null || status == null) {
                System.out.println("[ERROR] Usage: --update-road-status from=\"Name\" to=\"Name\" status=\"CLOSED/ACTIVE\"");
                return;
            }

            boolean active = !status.equalsIgnoreCase("CLOSED");
            synchronized (graph) {
                boolean updated = graph.updateRoadStatus(from, to, active);
                if (updated) {
                    saveState();
                    String displayStatus = active ? "ACTIVE" : "MAINTENANCE";
                    System.out.println("[MUTATION] Edge constraint updated. Link " + from + " -> " + to + " marked " + displayStatus + ".");
                } else {
                    System.out.println("[FAILED] Road link from " + from + " to " + to + " not found.");
                }
            }
        } else {
            System.out.println("[ERROR] Unknown command: " + cmd);
        }
    }

    private static String extractParam(String cmd, String key) {
        int keyIdx = cmd.indexOf(key + "=");
        if (keyIdx == -1) return null;
        int valStart = keyIdx + key.length() + 1;
        if (valStart >= cmd.length()) return "";

        if (cmd.charAt(valStart) == '"') {
            int valEnd = cmd.indexOf('"', valStart + 1);
            if (valEnd != -1) {
                return cmd.substring(valStart + 1, valEnd);
            }
        } else {
            int valEnd = cmd.indexOf(' ', valStart);
            if (valEnd != -1) {
                return cmd.substring(valStart, valEnd);
            } else {
                return cmd.substring(valStart);
            }
        }
        return null;
    }

    private static void loadState() {
        File file = new File(DATA_FILE);
        if (file.exists()) {
            try {
                String json = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
                graph = JsonParser.deserialize(json);
            } catch (IOException e) {
                graph = new Graph();
            }
        } else {
            graph = new Graph();
        }
    }

    private static void saveState() {
        try {
            File dir = new File("data");
            if (!dir.exists()) {
                dir.mkdirs();
            }
            String json = JsonParser.serialize(graph);
            Files.write(new File(DATA_FILE).toPath(), json.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            System.err.println("Failed to write persistence state: " + e.getMessage());
        }
    }
}
