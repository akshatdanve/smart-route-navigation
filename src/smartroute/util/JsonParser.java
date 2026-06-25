package smartroute.util;

import smartroute.core.Graph;
import smartroute.core.Location;
import smartroute.core.Road;
import java.util.*;

/**
 * A custom, zero-dependency JSON serializer and deserializer.
 * Hand-rolled to satisfy pure Java hackathon guidelines.
 */
public class JsonParser {

    /**
     * Serializes a Graph's state (locations and roads) into a pretty JSON string.
     */
    public static String serialize(Graph graph) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        
        // Locations
        sb.append("  \"locations\": [\n");
        List<Location> locs = new ArrayList<>(graph.getLocations());
        for (int i = 0; i < locs.size(); i++) {
            Location l = locs.get(i);
            sb.append("    {\n");
            sb.append("      \"name\": \"").append(escapeJson(l.getName())).append("\",\n");
            sb.append("      \"type\": \"").append(escapeJson(l.getType())).append("\",\n");
            sb.append("      \"x\": ").append(l.getX()).append(",\n");
            sb.append("      \"y\": ").append(l.getY()).append("\n");
            sb.append("    }");
            if (i < locs.size() - 1) sb.append(",");
            sb.append("\n");
        }
        sb.append("  ],\n");

        // Roads
        sb.append("  \"roads\": [\n");
        List<Road> roads = new ArrayList<>(graph.getRoads());
        for (int i = 0; i < roads.size(); i++) {
            Road r = roads.get(i);
            sb.append("    {\n");
            sb.append("      \"origin\": \"").append(escapeJson(r.getOrigin())).append("\",\n");
            sb.append("      \"destination\": \"").append(escapeJson(r.getDestination())).append("\",\n");
            sb.append("      \"distance\": ").append(r.getDistance()).append(",\n");
            sb.append("      \"active\": ").append(r.isActive()).append(",\n");
            sb.append("      \"trafficMultiplier\": ").append(r.getTrafficMultiplier()).append("\n");
            sb.append("    }");
            if (i < roads.size() - 1) sb.append(",");
            sb.append("\n");
        }
        sb.append("  ]\n");
        sb.append("}");
        return sb.toString();
    }

    public static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /**
     * Deserializes a JSON string into a new Graph instance.
     */
    public static Graph deserialize(String json) {
        Graph graph = new Graph();
        if (json == null || json.trim().isEmpty()) {
            return graph;
        }

        try {
            List<Map<String, Object>> locationsList = parseArray(json, "locations");
            List<Map<String, Object>> roadsList = parseArray(json, "roads");

            for (Map<String, Object> map : locationsList) {
                String name = (String) map.get("name");
                String type = (String) map.get("type");
                double x = parseDouble(map.get("x"));
                double y = parseDouble(map.get("y"));
                if (name != null && type != null) {
                    graph.addLocation(new Location(name, type, x, y));
                }
            }

            for (Map<String, Object> map : roadsList) {
                String origin = (String) map.get("origin");
                String destination = (String) map.get("destination");
                double distance = parseDouble(map.get("distance"));
                boolean active = parseBoolean(map.get("active"));
                double trafficMultiplier = map.containsKey("trafficMultiplier") ? parseDouble(map.get("trafficMultiplier")) : 1.0;
                
                if (origin != null && destination != null) {
                    graph.addRoad(origin, destination, distance, false); // Single-direction loading (since file lists every link)
                    Road road = graph.getRoad(origin, destination);
                    if (road != null) {
                        road.setActive(active);
                        road.setTrafficMultiplier(trafficMultiplier);
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("JSON Parsing failed: " + e.getMessage());
        }
        return graph;
    }

    private static double parseDouble(Object o) {
        if (o == null) return 0.0;
        if (o instanceof Number) return ((Number) o).doubleValue();
        try {
            return Double.parseDouble(o.toString());
        } catch (Exception e) {
            return 0.0;
        }
    }

    private static boolean parseBoolean(Object o) {
        if (o == null) return false;
        if (o instanceof Boolean) return (Boolean) o;
        return Boolean.parseBoolean(o.toString().trim());
    }

    private static List<Map<String, Object>> parseArray(String json, String key) {
        List<Map<String, Object>> result = new ArrayList<>();
        int keyIndex = json.indexOf("\"" + key + "\"");
        if (keyIndex == -1) return result;

        int startIndex = json.indexOf("[", keyIndex);
        if (startIndex == -1) return result;

        int bracketCount = 1;
        int endIndex = startIndex + 1;
        while (bracketCount > 0 && endIndex < json.length()) {
            char ch = json.charAt(endIndex);
            if (ch == '[') bracketCount++;
            else if (ch == ']') bracketCount--;
            endIndex++;
        }
        if (bracketCount != 0) return result;

        String arrayContent = json.substring(startIndex + 1, endIndex - 1);
        
        int p = 0;
        while (p < arrayContent.length()) {
            int openBrace = arrayContent.indexOf("{", p);
            if (openBrace == -1) break;

            int closeBrace = findClosingBrace(arrayContent, openBrace);
            if (closeBrace == -1) break;

            String objContent = arrayContent.substring(openBrace + 1, closeBrace);
            result.add(parseObject(objContent));
            p = closeBrace + 1;
        }

        return result;
    }

    private static int findClosingBrace(String s, int openIndex) {
        int count = 1;
        for (int i = openIndex + 1; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '{') count++;
            else if (ch == '}') count--;
            if (count == 0) return i;
        }
        return -1;
    }

    private static Map<String, Object> parseObject(String objContent) {
        Map<String, Object> map = new HashMap<>();
        String[] pairs = objContent.split(",");
        
        StringBuilder buffer = new StringBuilder();
        List<String> reconstitutedPairs = new ArrayList<>();
        
        int quoteCount = 0;
        for (String part : pairs) {
            for (char c : part.toCharArray()) {
                if (c == '"') quoteCount++;
            }
            if (buffer.length() > 0) buffer.append(",");
            buffer.append(part);
            if (quoteCount % 2 == 0) {
                reconstitutedPairs.add(buffer.toString());
                buffer.setLength(0);
                quoteCount = 0;
            }
        }

        for (String pair : reconstitutedPairs) {
            int colonIndex = pair.indexOf(":");
            if (colonIndex == -1) continue;

            String key = pair.substring(0, colonIndex).replace("\"", "").trim();
            String valStr = pair.substring(colonIndex + 1).trim();

            if (valStr.startsWith("\"") && valStr.endsWith("\"")) {
                map.put(key, valStr.substring(1, valStr.length() - 1));
            } else if (valStr.equalsIgnoreCase("true") || valStr.equalsIgnoreCase("false")) {
                map.put(key, Boolean.parseBoolean(valStr));
            } else {
                try {
                    map.put(key, Double.parseDouble(valStr));
                } catch (Exception e) {
                    map.put(key, valStr);
                }
            }
        }
        return map;
    }
}
