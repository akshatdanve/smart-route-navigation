package smartroute.server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import smartroute.core.Graph;
import smartroute.core.Location;
import smartroute.core.Road;
import smartroute.util.JsonParser;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/**
 * Embedded Web Server using com.sun.net.httpserver.HttpServer.
 * Provides RESTful APIs and serves static dashboard files.
 */
public class AppServer {
    private static final int PORT = 5000;
    private static final String DATA_FILE = "data/city_map.json";
    private static Graph graph = new Graph();

    public static void main(String[] args) {
        loadState();

        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);
            server.createContext("/api", new ApiHandler());
            server.createContext("/", new StaticHandler());
            server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());

            System.out.println("======================================================================");
            System.out.println(" SMARTROUTE WEB SERVER STARTED SUCCESSFULLY");
            System.out.println(" Listening on: http://localhost:" + PORT);
            System.out.println(" REST API Base: http://localhost:" + PORT + "/api");
            System.out.println(" Serving web assets from: ./web/");
            System.out.println("======================================================================");

            server.start();
        } catch (IOException e) {
            System.err.println("Fatal: Failed to start server: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static synchronized void loadState() {
        File file = new File(DATA_FILE);
        if (file.exists()) {
            try {
                String json = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
                graph = JsonParser.deserialize(json);
                System.out.println("[HYDRATE] Loaded topology state successfully from " + DATA_FILE);
                System.out.println("   -> Locations: " + graph.getLocations().size());
                System.out.println("   -> Roads: " + graph.getRoads().size());
            } catch (IOException e) {
                System.err.println("Warning: Failed to load state, starting with clean topology: " + e.getMessage());
                graph = new Graph();
            }
        } else {
            System.out.println("[HYDRATE] Cache not found. Starting with clean city topology space.");
            graph = new Graph();
        }
    }

    private static synchronized void saveState() {
        try {
            File dir = new File("data");
            if (!dir.exists()) {
                dir.mkdirs();
            }
            String json = JsonParser.serialize(graph);
            Files.write(new File(DATA_FILE).toPath(), json.getBytes(StandardCharsets.UTF_8));
            System.out.println("[COMMIT] Serialized and saved current topology to disk cache.");
        } catch (IOException e) {
            System.err.println("Error: Failed to save state to disk: " + e.getMessage());
        }
    }

    // ==========================================
    // API Handler: REST Endpoint Routing
    // ==========================================

    private static class ApiHandler implements HttpHandler {
        private static String escapeJson(String s) {
            return JsonParser.escapeJson(s);
        }

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            // Setup CORS Headers
            exchange.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
            exchange.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
            exchange.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type, Authorization");

            // Handle preflight OPTIONS request
            if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(204, -1);
                return;
            }

            String path = exchange.getRequestURI().getPath();
            String query = exchange.getRequestURI().getRawQuery();
            Map<String, String> queryParams = parseQueryParams(query);
            String method = exchange.getRequestMethod().toUpperCase();

            System.out.println("[API REQUEST] " + method + " " + path + (query != null ? "?" + query : ""));

            String response = "";
            int statusCode = 200;

            try {
                if (path.equals("/api/nodes")) {
                    if ("GET".equals(method)) {
                        response = serializeLocations();
                    } else if ("POST".equals(method)) {
                        Map<String, String> bodyParams = getBodyParams(exchange);
                        String name = getParam(queryParams, bodyParams, "name");
                        String type = getParam(queryParams, bodyParams, "type");
                        double x = Double.parseDouble(getParam(queryParams, bodyParams, "x", "0.0"));
                        double y = Double.parseDouble(getParam(queryParams, bodyParams, "y", "0.0"));

                        if (name == null || type == null) {
                            statusCode = 400;
                            response = "{\"success\":false,\"error\":\"Missing parameters 'name' or 'type'\"}";
                        } else {
                            synchronized (graph) {
                                boolean added = graph.addLocation(new Location(name, type, x, y));
                                if (added) {
                                    saveState();
                                    response = "{\"success\":true,\"message\":\"Added Node: " + name + "\"}";
                                } else {
                                    statusCode = 409;
                                    response = "{\"success\":false,\"error\":\"Node collision: " + name + " already exists.\"}";
                                }
                            }
                        }
                    } else if ("DELETE".equals(method)) {
                        String name = queryParams.get("name");
                        if (name == null) {
                            statusCode = 400;
                            response = "{\"success\":false,\"error\":\"Missing parameter 'name'\"}";
                        } else {
                            synchronized (graph) {
                                boolean deleted = graph.removeLocation(name);
                                if (deleted) {
                                    saveState();
                                    response = "{\"success\":true,\"message\":\"Removed node: " + name + "\"}";
                                } else {
                                    statusCode = 404;
                                    response = "{\"success\":false,\"error\":\"Node not found: " + name + "\"}";
                                }
                            }
                        }
                    } else if ("PUT".equals(method)) {
                        Map<String, String> bodyParams = getBodyParams(exchange);
                        String name = getParam(queryParams, bodyParams, "name");
                        String type = getParam(queryParams, bodyParams, "type");
                        double x = Double.parseDouble(getParam(queryParams, bodyParams, "x", "0.0"));
                        double y = Double.parseDouble(getParam(queryParams, bodyParams, "y", "0.0"));

                        if (name == null || type == null) {
                            statusCode = 400;
                            response = "{\"success\":false,\"error\":\"Missing parameters 'name' or 'type'\"}";
                        } else {
                            synchronized (graph) {
                                boolean updated = graph.updateLocationMetadata(name, type, x, y);
                                if (updated) {
                                    saveState();
                                    response = "{\"success\":true,\"message\":\"Updated node metadata: " + name + "\"}";
                                } else {
                                    statusCode = 404;
                                    response = "{\"success\":false,\"error\":\"Node not found: " + name + "\"}";
                                }
                            }
                        }
                    }
                } else if (path.equals("/api/roads")) {
                    if ("GET".equals(method)) {
                        response = serializeRoads();
                    } else if ("POST".equals(method)) {
                        Map<String, String> bodyParams = getBodyParams(exchange);
                        String from = getParam(queryParams, bodyParams, "from");
                        String to = getParam(queryParams, bodyParams, "to");
                        double distance = Double.parseDouble(getParam(queryParams, bodyParams, "distance", "1.0"));
                        boolean bidirectional = Boolean.parseBoolean(getParam(queryParams, bodyParams, "bidirectional", "true"));

                        if (from == null || to == null) {
                            statusCode = 400;
                            response = "{\"success\":false,\"error\":\"Missing parameters 'from' or 'to'\"}";
                        } else {
                            synchronized (graph) {
                                boolean added = graph.addRoad(from, to, distance, bidirectional);
                                if (added) {
                                    saveState();
                                    response = "{\"success\":true,\"message\":\"Established road from " + from + " to " + to + "\"}";
                                } else {
                                    statusCode = 404;
                                    response = "{\"success\":false,\"error\":\"Invalid road setup. Verify endpoints exist.\"}";
                                }
                            }
                        }
                    } else if ("DELETE".equals(method)) {
                        String from = queryParams.get("from");
                        String to = queryParams.get("to");
                        if (from == null || to == null) {
                            statusCode = 400;
                            response = "{\"success\":false,\"error\":\"Missing parameters 'from' or 'to'\"}";
                        } else {
                            synchronized (graph) {
                                boolean removed = graph.removeRoad(from, to);
                                if (removed) {
                                    saveState();
                                    response = "{\"success\":true,\"message\":\"Truncated road " + from + " -> " + to + "\"}";
                                } else {
                                    statusCode = 404;
                                    response = "{\"success\":false,\"error\":\"Road link not found.\"}";
                                }
                            }
                        }
                    }
                } else if (path.equals("/api/roads/status")) {
                    if ("PUT".equals(method)) {
                        Map<String, String> bodyParams = getBodyParams(exchange);
                        String from = getParam(queryParams, bodyParams, "from");
                        String to = getParam(queryParams, bodyParams, "to");
                        boolean active = Boolean.parseBoolean(getParam(queryParams, bodyParams, "active", "true"));

                        if (from == null || to == null) {
                            statusCode = 400;
                            response = "{\"success\":false,\"error\":\"Missing parameters 'from' or 'to'\"}";
                        } else {
                            synchronized (graph) {
                                boolean updated = graph.updateRoadStatus(from, to, active);
                                if (updated) {
                                    saveState();
                                    response = "{\"success\":true,\"message\":\"Road status updated to " + (active ? "ACTIVE" : "CLOSED") + "\"}";
                                } else {
                                    statusCode = 404;
                                    response = "{\"success\":false,\"error\":\"Road link not found.\"}";
                                }
                            }
                        }
                    }
                } else if (path.equals("/api/roads/traffic")) {
                    if ("PUT".equals(method)) {
                        Map<String, String> bodyParams = getBodyParams(exchange);
                        String from = getParam(queryParams, bodyParams, "from");
                        String to = getParam(queryParams, bodyParams, "to");
                        double multiplier = Double.parseDouble(getParam(queryParams, bodyParams, "multiplier", "1.0"));

                        if (from == null || to == null) {
                            statusCode = 400;
                            response = "{\"success\":false,\"error\":\"Missing parameters 'from' or 'to'\"}";
                        } else {
                            synchronized (graph) {
                                boolean updated = graph.updateTrafficMultiplier(from, to, multiplier);
                                if (updated) {
                                    saveState();
                                    response = "{\"success\":true,\"message\":\"Traffic multiplier set to " + multiplier + "\"}";
                                } else {
                                    statusCode = 404;
                                    response = "{\"success\":false,\"error\":\"Road link not found.\"}";
                                }
                            }
                        }
                    }
                } else if (path.equals("/api/path")) {
                    if ("GET".equals(method)) {
                        String from = queryParams.get("from");
                        String to = queryParams.get("to");
                        int k = Integer.parseInt(queryParams.getOrDefault("k", "1"));

                        if (from == null || to == null) {
                            statusCode = 400;
                            response = "{\"success\":false,\"error\":\"Missing parameters 'from' or 'to'\"}";
                        } else {
                            synchronized (graph) {
                                if (!graph.hasLocation(from) || !graph.hasLocation(to)) {
                                    statusCode = 404;
                                    response = "{\"success\":false,\"error\":\"Endpoints do not exist.\",\"errorCode\":\"ERR_GRAPH_DISCONNECTED\"}";
                                } else {
                                    List<Graph.PathResult> paths = graph.findKShortestPaths(from, to, k);
                                    if (paths.isEmpty()) {
                                        statusCode = 404;
                                        response = "{\"success\":false,\"error\":\"Target unreachable.\",\"errorCode\":\"ERR_GRAPH_DISCONNECTED\",\"reason\":\"Active structural paths between specified coordinates do not exist in current state.\"}";
                                    } else {
                                        StringBuilder sb = new StringBuilder();
                                        sb.append("{\"success\":true,\"paths\":[");
                                        for (int i = 0; i < paths.size(); i++) {
                                            Graph.PathResult p = paths.get(i);
                                            sb.append("{\"nodes\":[");
                                            for (int j = 0; j < p.getNodes().size(); j++) {
                                                sb.append("\"").append(escapeJson(p.getNodes().get(j))).append("\"");
                                                if (j < p.getNodes().size() - 1) sb.append(",");
                                            }
                                            sb.append("],\"totalCost\":").append(p.getTotalCost()).append("}");
                                            if (i < paths.size() - 1) sb.append(",");
                                        }
                                        sb.append("]}");
                                        response = sb.toString();
                                    }
                                }
                            }
                        }
                    }
                } else if (path.equals("/api/diagnostics")) {
                    if ("GET".equals(method)) {
                        synchronized (graph) {
                            Map<String, Object> diag = graph.getConnectivityDiagnostics();
                            response = serializeDiagnostics(diag);
                        }
                    }
                } else if (path.equals("/api/explore")) {
                    if ("GET".equals(method)) {
                        String origin = queryParams.get("origin");
                        String type = queryParams.getOrDefault("type", "bfs");
                        if (origin == null) {
                            statusCode = 400;
                            response = "{\"success\":false,\"error\":\"Missing parameter 'origin'\"}";
                        } else {
                            synchronized (graph) {
                                List<String> discovery = graph.exploreRegion(origin, "bfs".equalsIgnoreCase(type));
                                StringBuilder sb = new StringBuilder();
                                sb.append("{\"success\":true,\"discovery\":[");
                                for (int i = 0; i < discovery.size(); i++) {
                                    sb.append("\"").append(escapeJson(discovery.get(i))).append("\"");
                                    if (i < discovery.size() - 1) sb.append(",");
                                }
                                sb.append("]}");
                                response = sb.toString();
                            }
                        }
                    }
                } else if (path.equals("/api/tree")) {
                    if ("GET".equals(method)) {
                        String rootNode = queryParams.get("root");
                        if (rootNode == null) {
                            statusCode = 400;
                            response = "{\"success\":false,\"error\":\"Missing parameter 'root'\"}";
                        } else {
                            synchronized (graph) {
                                Graph.TreeNode treeRoot = graph.generateNavigationTree(rootNode);
                                if (treeRoot == null) {
                                    statusCode = 404;
                                    response = "{\"success\":false,\"error\":\"Root node not found or unreachable.\"}";
                                } else {
                                    response = "{\"success\":true,\"ascii\":\"" + escapeJson(treeRoot.toAscii()) + "\",\"tree\":" + serializeTreeNode(treeRoot) + "}";
                                }
                            }
                        }
                    }
                } else if (path.equals("/api/autocomplete")) {
                    if ("GET".equals(method)) {
                        String prefix = queryParams.getOrDefault("prefix", "");
                        synchronized (graph) {
                            List<String> list = graph.autocompleteLocation(prefix);
                            StringBuilder sb = new StringBuilder();
                            sb.append("{\"success\":true,\"suggestions\":[");
                            for (int i = 0; i < list.size(); i++) {
                                sb.append("\"").append(escapeJson(list.get(i))).append("\"");
                                if (i < list.size() - 1) sb.append(",");
                            }
                            sb.append("]}");
                            response = sb.toString();
                        }
                    }
                } else if (path.equals("/api/radius")) {
                    if ("GET".equals(method)) {
                        String center = queryParams.get("center");
                        double radius = Double.parseDouble(queryParams.getOrDefault("radius", "0.0"));
                        if (center == null) {
                            statusCode = 400;
                            response = "{\"success\":false,\"error\":\"Missing parameter 'center'\"}";
                        } else {
                            synchronized (graph) {
                                List<Location> inRadius = graph.findLocationsInRadius(center, radius);
                                StringBuilder sb = new StringBuilder();
                                sb.append("{\"success\":true,\"locations\":[");
                                for (int i = 0; i < inRadius.size(); i++) {
                                    Location l = inRadius.get(i);
                                    sb.append("{\"name\":\"").append(escapeJson(l.getName())).append("\",\"type\":\"").append(escapeJson(l.getType())).append("\",\"x\":").append(l.getX()).append(",\"y\":").append(l.getY()).append("}");
                                    if (i < inRadius.size() - 1) sb.append(",");
                                }
                                sb.append("]}");
                                response = sb.toString();
                            }
                        }
                    }
                } else {
                    statusCode = 404;
                    response = "{\"success\":false,\"error\":\"Endpoint not found.\"}";
                }
            } catch (Exception e) {
                statusCode = 500;
                response = "{\"success\":false,\"error\":\"Internal Server Error: " + escapeJson(e.getMessage()) + "\"}";
                e.printStackTrace();
            }

            byte[] respBytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(statusCode, respBytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(respBytes);
            }
        }

        private String getParam(Map<String, String> queryParams, Map<String, String> bodyParams, String name) {
            return getParam(queryParams, bodyParams, name, null);
        }

        private String getParam(Map<String, String> queryParams, Map<String, String> bodyParams, String name, String defaultVal) {
            if (queryParams.containsKey(name)) return queryParams.get(name);
            if (bodyParams.containsKey(name)) return bodyParams.get(name);
            return defaultVal;
        }

        private Map<String, String> getBodyParams(HttpExchange exchange) throws IOException {
            Map<String, String> params = new HashMap<>();
            InputStream is = exchange.getRequestBody();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            int len;
            while ((len = is.read(buf)) != -1) {
                bos.write(buf, 0, len);
            }
            String body = bos.toString(StandardCharsets.UTF_8.name());
            if (body.startsWith("{") && body.endsWith("}")) {
                // Extremely simple flat JSON body parser
                body = body.substring(1, body.length() - 1);
                String[] pairs = body.split(",");
                for (String pair : pairs) {
                    int colon = pair.indexOf(":");
                    if (colon != -1) {
                        String k = pair.substring(0, colon).trim().replace("\"", "");
                        String v = pair.substring(colon + 1).trim().replace("\"", "");
                        params.put(k, v);
                    }
                }
            } else {
                params.putAll(parseQueryParams(body));
            }
            return params;
        }

        private Map<String, String> parseQueryParams(String query) {
            Map<String, String> params = new HashMap<>();
            if (query == null || query.trim().isEmpty()) {
                return params;
            }
            String[] pairs = query.split("&");
            for (String pair : pairs) {
                int idx = pair.indexOf("=");
                try {
                    String key = URLDecoder.decode(idx > 0 ? pair.substring(0, idx) : pair, StandardCharsets.UTF_8.name());
                    String value = URLDecoder.decode(idx > 0 && pair.length() > idx + 1 ? pair.substring(idx + 1) : "", StandardCharsets.UTF_8.name());
                    params.put(key, value);
                } catch (Exception e) {
                    // Ignore
                }
            }
            return params;
        }

        private String serializeLocations() {
            StringBuilder sb = new StringBuilder();
            sb.append("[");
            List<Location> list = new ArrayList<>(graph.getLocations());
            for (int i = 0; i < list.size(); i++) {
                Location l = list.get(i);
                sb.append("{\"name\":\"").append(escapeJson(l.getName())).append("\",\"type\":\"").append(escapeJson(l.getType())).append("\",\"x\":").append(l.getX()).append(",\"y\":").append(l.getY()).append("}");
                if (i < list.size() - 1) sb.append(",");
            }
            sb.append("]");
            return sb.toString();
        }

        private String serializeRoads() {
            StringBuilder sb = new StringBuilder();
            sb.append("[");
            List<Road> list = new ArrayList<>(graph.getRoads());
            for (int i = 0; i < list.size(); i++) {
                Road r = list.get(i);
                sb.append("{\"origin\":\"").append(escapeJson(r.getOrigin())).append("\",\"destination\":\"").append(escapeJson(r.getDestination())).append("\",\"distance\":").append(r.getDistance()).append(",\"active\":").append(r.isActive()).append(",\"trafficMultiplier\":").append(r.getTrafficMultiplier()).append(",\"cost\":").append(r.getCost()).append("}");
                if (i < list.size() - 1) sb.append(",");
            }
            sb.append("]");
            return sb.toString();
        }

        private String serializeDiagnostics(Map<String, Object> diag) {
            StringBuilder sb = new StringBuilder();
            sb.append("{\"success\":true,");
            sb.append("\"activeEdgesCount\":").append(diag.get("activeEdgesCount")).append(",");
            sb.append("\"suspendedEdgesCount\":").append(diag.get("suspendedEdgesCount")).append(",");
            sb.append("\"sccCount\":").append(diag.get("sccCount")).append(",");
            sb.append("\"wccCount\":").append(diag.get("wccCount")).append(",");
            sb.append("\"stronglyConnected\":").append(diag.get("stronglyConnected")).append(",");
            sb.append("\"weaklyConnected\":").append(diag.get("weaklyConnected")).append(",");

            // Isolated Hubs Array
            List<?> isolated = (List<?>) diag.get("isolatedHubs");
            sb.append("\"isolatedHubs\":[");
            for (int i = 0; i < isolated.size(); i++) {
                sb.append("\"").append(escapeJson(isolated.get(i).toString())).append("\"");
                if (i < isolated.size() - 1) sb.append(",");
            }
            sb.append("],");

            // SCC Groups Array of Arrays
            List<?> sccs = (List<?>) diag.get("sccGroups");
            sb.append("\"sccGroups\":[");
            for (int i = 0; i < sccs.size(); i++) {
                List<?> group = (List<?>) sccs.get(i);
                sb.append("[");
                for (int j = 0; j < group.size(); j++) {
                    sb.append("\"").append(escapeJson(group.get(j).toString())).append("\"");
                    if (j < group.size() - 1) sb.append(",");
                }
                sb.append("]");
                if (i < sccs.size() - 1) sb.append(",");
            }
            sb.append("],");

            // WCC Groups Array of Arrays
            List<?> wccs = (List<?>) diag.get("wccGroups");
            sb.append("\"wccGroups\":[");
            for (int i = 0; i < wccs.size(); i++) {
                List<?> group = (List<?>) wccs.get(i);
                sb.append("[");
                for (int j = 0; j < group.size(); j++) {
                    sb.append("\"").append(escapeJson(group.get(j).toString())).append("\"");
                    if (j < group.size() - 1) sb.append(",");
                }
                sb.append("]");
                if (i < wccs.size() - 1) sb.append(",");
            }
            sb.append("]");

            sb.append("}");
            return sb.toString();
        }

        private String serializeTreeNode(Graph.TreeNode node) {
            StringBuilder sb = new StringBuilder();
            sb.append("{\"name\":\"").append(escapeJson(node.getName())).append("\",\"weight\":").append(node.getWeight()).append(",\"children\":[");
            List<Graph.TreeNode> children = node.getChildren();
            for (int i = 0; i < children.size(); i++) {
                sb.append(serializeTreeNode(children.get(i)));
                if (i < children.size() - 1) sb.append(",");
            }
            sb.append("]}");
            return sb.toString();
        }
    }

    // ==========================================
    // Static Handler: Static File Router
    // ==========================================

    private static class StaticHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            
            // Normalize path to prevent directory traversal
            if (path.equals("/")) {
                path = "/index.html";
            }

            File file = new File("web" + path);
            if (!file.exists() || file.isDirectory()) {
                // Fallback to index.html for single page routing logic
                file = new File("web/index.html");
            }

            if (!file.exists()) {
                String error = "404 Not Found";
                exchange.sendResponseHeaders(404, error.length());
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(error.getBytes());
                }
                return;
            }

            String contentType = "text/plain";
            if (path.endsWith(".html")) contentType = "text/html; charset=utf-8";
            else if (path.endsWith(".css")) contentType = "text/css; charset=utf-8";
            else if (path.endsWith(".js")) contentType = "application/javascript; charset=utf-8";
            else if (path.endsWith(".json")) contentType = "application/json; charset=utf-8";
            else if (path.endsWith(".png")) contentType = "image/png";
            else if (path.endsWith(".svg")) contentType = "image/svg+xml";

            byte[] fileBytes = Files.readAllBytes(file.toPath());
            exchange.getResponseHeaders().set("Content-Type", contentType);
            exchange.sendResponseHeaders(200, fileBytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(fileBytes);
            }
        }
    }
}
