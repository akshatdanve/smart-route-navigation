package smartroute.cli;

import smartroute.core.Graph;
import smartroute.core.Location;
import smartroute.core.Road;
import smartroute.util.JsonParser;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/**
 * Text-Based Interactive Menu System implementing Interface Specification B.
 */
public class MenuApp {
    private static final String DATA_FILE = "data/city_map.json";
    private static Graph graph = new Graph();
    private static final Scanner scanner = new Scanner(System.in);

    public static void main(String[] args) {
        hydrateState();

        while (true) {
            printMainMenu();
            System.out.print("Select administrative option [1-9]: ");
            String input = scanner.nextLine().trim();
            if (input.equals("9")) {
                System.out.println("Terminating Application Instance. Goodbye.");
                break;
            }
            handleOption(input);
        }
        scanner.close();
    }

    private static void printMainMenu() {
        System.out.println("\n====================================================================== ");
        System.out.println(" SMARTROUTE MUNICIPAL CORE NAVIGATION SYSTEM");
        System.out.println("====================================================================== ");
        System.out.println("[1] Location Management (Add / Delete / View Hubs)");
        System.out.println("[2] Infrastructure Link Control (Create / Mutate / Suspend Roads)");
        System.out.println("[3] Execute Pathfinding Query (Shortest Route Matrix)");
        System.out.println("[4] Network Health Diagnostics (Connectivity & Isolation Audits)");
        System.out.println("[5] Regional Discovery Stream (Exploration Path Tracking)");
        System.out.println("[6] Export Spatial Navigation Tree (Civil Planning Export)");
        System.out.println("[7] Commit Cache to Disk (Serialize Topology State)");
        System.out.println("[8] Hydrate Engine from Disk (Deserialize Topology State)");
        System.out.println("[9] Terminate Application Instance");
        System.out.println("====================================================================== ");
    }

    private static void handleOption(String option) {
        System.out.println();
        switch (option) {
            case "1":
                handleLocationManagement();
                break;
            case "2":
                handleRoadManagement();
                break;
            case "3":
                handlePathfinding();
                break;
            case "4":
                handleDiagnostics();
                break;
            case "5":
                handleRegionalDiscovery();
                break;
            case "6":
                handleNavigationTreeExport();
                break;
            case "7":
                commitState();
                break;
            case "8":
                hydrateState();
                break;
            default:
                System.out.println("[WARNING] Invalid option selected. Please enter 1-9.");
        }
        System.out.println("\nPress [Enter] to return to the principal administration menu...");
        scanner.nextLine();
    }

    // ==========================================
    // Option Sub-handlers
    // ==========================================

    private static void handleLocationManagement() {
        System.out.println("--- LOCATION MANAGEMENT ---");
        System.out.print("[A]dd Node, [D]elete Node, [V]iew Hubs: ");
        String sub = scanner.nextLine().trim().toUpperCase();

        if (sub.equals("A")) {
            System.out.print("Enter Location Name: ");
            String name = scanner.nextLine().trim();
            System.out.print("Enter Location Type (Airport/Hospital/College/etc.): ");
            String type = scanner.nextLine().trim();
            System.out.print("Enter Coordinate X: ");
            double x = Double.parseDouble(scanner.nextLine().trim());
            System.out.print("Enter Coordinate Y: ");
            double y = Double.parseDouble(scanner.nextLine().trim());

            synchronized (graph) {
                boolean success = graph.addLocation(new Location(name, type, x, y));
                if (success) {
                    System.out.println("[SUCCESS] Node added: " + name);
                    commitState();
                } else {
                    System.out.println("[ERROR] Structural Collision: node name already exists.");
                }
            }
        } else if (sub.equals("D")) {
            System.out.print("Enter Location Name to Remove: ");
            String name = scanner.nextLine().trim();
            synchronized (graph) {
                boolean success = graph.removeLocation(name);
                if (success) {
                    System.out.println("[SUCCESS] Node and all associated links pruned successfully.");
                    commitState();
                } else {
                    System.out.println("[ERROR] Node not found.");
                }
            }
        } else if (sub.equals("V")) {
            System.out.println("\nCURRENT HUB LISTING:");
            List<Location> list = new ArrayList<>(graph.getLocations());
            list.sort(Comparator.comparing(Location::getName));
            for (Location l : list) {
                System.out.println(" - " + l);
            }
        } else {
            System.out.println("Invalid selection.");
        }
    }

    private static void handleRoadManagement() {
        System.out.println("--- ROAD/INFRASTRUCTURE CONTROL ---");
        System.out.print("[C]reate Road, [M]utate Traffic, [S]uspend/Resume Road, [D]elete Road: ");
        String sub = scanner.nextLine().trim().toUpperCase();

        if (sub.equals("C")) {
            System.out.print("Origin Node Name: ");
            String from = scanner.nextLine().trim();
            System.out.print("Destination Node Name: ");
            String to = scanner.nextLine().trim();
            System.out.print("Cost (Distance in km): ");
            double distance = Double.parseDouble(scanner.nextLine().trim());
            System.out.print("Bidirectional? (Y/N): ");
            boolean bidir = scanner.nextLine().trim().equalsIgnoreCase("Y");

            synchronized (graph) {
                boolean success = graph.addRoad(from, to, distance, bidir);
                if (success) {
                    System.out.println("[SUCCESS] Path constructed successfully.");
                    commitState();
                } else {
                    System.out.println("[ERROR] Failed to map road. Verify origin and destination exist.");
                }
            }
        } else if (sub.equals("M")) {
            System.out.print("Origin Node Name: ");
            String from = scanner.nextLine().trim();
            System.out.print("Destination Node Name: ");
            String to = scanner.nextLine().trim();
            System.out.print("New Traffic Density Multiplier (e.g. 1.5, 2.0): ");
            double mult = Double.parseDouble(scanner.nextLine().trim());

            synchronized (graph) {
                boolean success = graph.updateTrafficMultiplier(from, to, mult);
                if (success) {
                    System.out.println("[SUCCESS] Edge weight multiplier updated.");
                    commitState();
                } else {
                    System.out.println("[ERROR] Road vector not found.");
                }
            }
        } else if (sub.equals("S")) {
            System.out.print("Origin Node Name: ");
            String from = scanner.nextLine().trim();
            System.out.print("Destination Node Name: ");
            String to = scanner.nextLine().trim();
            System.out.print("Set status [C]LOSED or [O]PEN: ");
            String stat = scanner.nextLine().trim().toUpperCase();
            boolean active = stat.equals("O");

            synchronized (graph) {
                boolean success = graph.updateRoadStatus(from, to, active);
                if (success) {
                    System.out.println("[SUCCESS] Edge constraint changed. Road is now " + (active ? "ACTIVE" : "CLOSED") + ".");
                    commitState();
                } else {
                    System.out.println("[ERROR] Road vector not found.");
                }
            }
        } else if (sub.equals("D")) {
            System.out.print("Origin Node Name: ");
            String from = scanner.nextLine().trim();
            System.out.print("Destination Node Name: ");
            String to = scanner.nextLine().trim();
            synchronized (graph) {
                boolean success = graph.removeRoad(from, to);
                if (success) {
                    System.out.println("[SUCCESS] Road pruned from graph topology.");
                    commitState();
                } else {
                    System.out.println("[ERROR] Road vector not found.");
                }
            }
        } else {
            System.out.println("Invalid selection.");
        }
    }

    private static void handlePathfinding() {
        System.out.println("--- EXECUTE PATHFINDING QUERY ---");
        System.out.print("Origin Node Name: ");
        String from = scanner.nextLine().trim();
        System.out.print("Destination Node Name: ");
        String to = scanner.nextLine().trim();
        System.out.print("Number of alternate paths (K) to retrieve [1-5]: ");
        int k = Integer.parseInt(scanner.nextLine().trim());

        synchronized (graph) {
            if (!graph.hasLocation(from) || !graph.hasLocation(to)) {
                System.out.println("[ROUTE FAILED] Target unreachable. Error: Endpoints do not exist.");
                return;
            }

            List<Graph.PathResult> paths = graph.findKShortestPaths(from, to, k);
            if (paths.isEmpty()) {
                System.out.println("[ROUTE FAILED] Target unreachable. Error Code: ERR_GRAPH_DISCONNECTED");
                System.out.println("Reason: Active structural paths between specified coordinates do not exist in current state.");
            } else {
                System.out.println("\n[ROUTE FOUND] Shortest Paths Matrix:");
                for (int i = 0; i < paths.size(); i++) {
                    Graph.PathResult path = paths.get(i);
                    System.out.println(" [" + (i + 1) + "] Path Sequence : " + String.join(" -> ", path.getNodes()));
                    System.out.println("     Total Cost    : " + String.format("%.2f", path.getTotalCost()) + " units");
                    System.out.println("     Status        : " + (i == 0 ? "Optimal Route" : "Alternative Route"));
                }
            }
        }
    }

    private static void handleDiagnostics() {
        synchronized (graph) {
            Map<String, Object> diag = graph.getConnectivityDiagnostics();
            boolean stronglyConnected = (boolean) diag.get("stronglyConnected");
            boolean weaklyConnected = (boolean) diag.get("weaklyConnected");

            String reachabilityStatus = "UNCONNECTED (Deficiencies Flagged)";
            if (stronglyConnected) {
                reachabilityStatus = "CONNECTED (Strongly Connected Grid)";
            } else if (weaklyConnected) {
                reachabilityStatus = "WEAKLY CONNECTED (Directional Deficiencies)";
            }

            System.out.println("[DIAGNOSTIC REPORT: NETWORK RUNTIME AUDIT]");
            System.out.println("> Global Reachability Status : " + reachabilityStatus);
            System.out.println("> Total Disjoint Components : " + diag.get("wccCount") + " isolated zone boundaries identified");
            System.out.println("> Fully Isolated Hub List   : " + diag.get("isolatedHubs"));
            System.out.println("> Total Active Linear Edges : " + diag.get("activeEdgesCount") + " working vector roads");
            System.out.println("> Total Suspended Links     : " + diag.get("suspendedEdgesCount") + " maintenance blocks in force");
        }
    }

    private static void handleRegionalDiscovery() {
        System.out.println("--- REGIONAL DISCOVERY STREAM ---");
        System.out.print("Origin Node Name: ");
        String origin = scanner.nextLine().trim();
        System.out.print("Discovery Traversal Type ([B]FS or [D]FS): ");
        boolean bfs = scanner.nextLine().trim().equalsIgnoreCase("B");

        synchronized (graph) {
            List<String> order = graph.exploreRegion(origin, bfs);
            if (order.isEmpty()) {
                System.out.println("[ERROR] Origin node not found.");
            } else {
                System.out.println("Sequence of Discovery: " + String.join(" -> ", order));
            }
        }
    }

    private static void handleNavigationTreeExport() {
        System.out.println("--- EXPORT SPATIAL NAVIGATION TREE ---");
        System.out.print("Root Node Name: ");
        String root = scanner.nextLine().trim();

        synchronized (graph) {
            Graph.TreeNode tree = graph.generateNavigationTree(root);
            if (tree == null) {
                System.out.println("[ERROR] Root node not found or completely isolated.");
            } else {
                System.out.println("\nSPATIAL STRUCTURE HIERARCHY (NAVIGATION TREE):");
                System.out.print(tree.toAscii());
            }
        }
    }

    private static void commitState() {
        try {
            File dir = new File("data");
            if (!dir.exists()) {
                dir.mkdirs();
            }
            String json = JsonParser.serialize(graph);
            Files.write(new File(DATA_FILE).toPath(), json.getBytes(StandardCharsets.UTF_8));
            System.out.println("[SUCCESS] Saved current city state to " + DATA_FILE);
        } catch (IOException e) {
            System.out.println("[ERROR] Failed to save state to disk: " + e.getMessage());
        }
    }

    private static void hydrateState() {
        File file = new File(DATA_FILE);
        if (file.exists()) {
            try {
                String json = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
                graph = JsonParser.deserialize(json);
                System.out.println("[SUCCESS] Hydrated engine state from disk cache.");
            } catch (IOException e) {
                System.out.println("[WARNING] Failed to load cache. Starting clean topology.");
                graph = new Graph();
            }
        } else {
            System.out.println("[INFO] No disk cache found. Graph starts empty.");
            graph = new Graph();
        }
    }
}
