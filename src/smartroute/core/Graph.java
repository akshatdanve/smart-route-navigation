package smartroute.core;

import java.util.*;

/**
 * Custom Graph representation containing all Advanced DSA algorithms:
 * - Dijkstra's algorithm using custom Min-Heap
 * - Yen's K-Shortest Paths
 * - Tarjan's Strongly Connected Components (SCC)
 * - BFS/DFS connectivity audits
 * - Navigation Tree Synthesis
 */
public class Graph {
    private final Map<String, Location> vertices;
    private final Map<String, Map<String, Road>> adjacencyList; // origin -> destination -> Road
    
    // Custom Trie for autocompletion
    private final Trie trie;
    // Custom KD-Tree for spatial indexing
    private final KDTree kdTree;

    // Temporary blocks for Yen's algorithm
    private final Set<String> blockedNodes;
    private final Set<String> blockedEdges; // Format: "origin->destination"

    public Graph() {
        this.vertices = new HashMap<>();
        this.adjacencyList = new HashMap<>();
        this.trie = new Trie();
        this.kdTree = new KDTree();
        this.blockedNodes = new HashSet<>();
        this.blockedEdges = new HashSet<>();
    }

    // ==========================================
    // Vertex / Node Operations
    // ==========================================

    public synchronized boolean addLocation(Location loc) {
        if (loc == null || vertices.containsKey(loc.getName().toLowerCase())) {
            return false; // Collision / Duplicate detected
        }
        vertices.put(loc.getName().toLowerCase(), loc);
        adjacencyList.putIfAbsent(loc.getName().toLowerCase(), new HashMap<>());
        trie.insert(loc.getName());
        rebuildKDTree();
        return true;
    }

    public synchronized boolean removeLocation(String name) {
        String lowerName = name.toLowerCase();
        if (!vertices.containsKey(lowerName)) {
            return false;
        }

        // 1. Remove the location entry
        Location removed = vertices.remove(lowerName);
        trie.remove(removed.getName());

        // 2. Remove outgoing edges
        adjacencyList.remove(lowerName);

        // 3. Remove incoming edges from all other nodes
        for (Map<String, Road> edges : adjacencyList.values()) {
            edges.remove(lowerName);
        }

        rebuildKDTree();
        return true;
    }

    public synchronized boolean updateLocationMetadata(String name, String type, double x, double y) {
        String lowerName = name.toLowerCase();
        if (!vertices.containsKey(lowerName)) {
            return false;
        }
        Location loc = vertices.get(lowerName);
        loc.setType(type);
        loc.setX(x);
        loc.setY(y);
        rebuildKDTree();
        return true;
    }

    public Collection<Location> getLocations() {
        return vertices.values();
    }

    public Location getLocation(String name) {
        if (name == null) return null;
        return vertices.get(name.toLowerCase());
    }

    public boolean hasLocation(String name) {
        if (name == null) return false;
        return vertices.containsKey(name.toLowerCase());
    }

    // ==========================================
    // Edge / Road Operations
    // ==========================================

    public synchronized boolean addRoad(String from, String to, double distance, boolean bidirectional) {
        String lowerFrom = from.toLowerCase();
        String lowerTo = to.toLowerCase();
        
        if (!vertices.containsKey(lowerFrom) || !vertices.containsKey(lowerTo)) {
            return false; // One of the locations doesn't exist
        }

        // Get proper casing for names from vertices map
        String properFrom = vertices.get(lowerFrom).getName();
        String properTo = vertices.get(lowerTo).getName();

        Road road = new Road(properFrom, properTo, distance, true);
        adjacencyList.get(lowerFrom).put(lowerTo, road);

        if (bidirectional) {
            Road reverseRoad = new Road(properTo, properFrom, distance, true);
            adjacencyList.get(lowerTo).put(lowerFrom, reverseRoad);
        }
        return true;
    }

    public synchronized boolean removeRoad(String from, String to) {
        String lowerFrom = from.toLowerCase();
        String lowerTo = to.toLowerCase();
        
        if (!adjacencyList.containsKey(lowerFrom)) {
            return false;
        }
        return adjacencyList.get(lowerFrom).remove(lowerTo) != null;
    }

    public synchronized boolean updateRoadWeight(String from, String to, double newDistance) {
        String lowerFrom = from.toLowerCase();
        String lowerTo = to.toLowerCase();

        if (adjacencyList.containsKey(lowerFrom) && adjacencyList.get(lowerFrom).containsKey(lowerTo)) {
            adjacencyList.get(lowerFrom).get(lowerTo).setDistance(newDistance);
            return true;
        }
        return false;
    }

    public synchronized boolean updateRoadStatus(String from, String to, boolean active) {
        String lowerFrom = from.toLowerCase();
        String lowerTo = to.toLowerCase();

        if (adjacencyList.containsKey(lowerFrom) && adjacencyList.get(lowerFrom).containsKey(lowerTo)) {
            adjacencyList.get(lowerFrom).get(lowerTo).setActive(active);
            return true;
        }
        return false;
    }

    public synchronized boolean updateTrafficMultiplier(String from, String to, double multiplier) {
        String lowerFrom = from.toLowerCase();
        String lowerTo = to.toLowerCase();

        if (adjacencyList.containsKey(lowerFrom) && adjacencyList.get(lowerFrom).containsKey(lowerTo)) {
            adjacencyList.get(lowerFrom).get(lowerTo).setTrafficMultiplier(multiplier);
            return true;
        }
        return false;
    }

    public List<Road> getRoads() {
        List<Road> list = new ArrayList<>();
        for (Map<String, Road> map : adjacencyList.values()) {
            list.addAll(map.values());
        }
        return list;
    }

    public Road getRoad(String from, String to) {
        String lowerFrom = from.toLowerCase();
        String lowerTo = to.toLowerCase();
        if (adjacencyList.containsKey(lowerFrom)) {
            return adjacencyList.get(lowerFrom).get(lowerTo);
        }
        return null;
    }

    // ==========================================
    // Custom Autocomplete and KD-Tree Bridges
    // ==========================================

    public List<String> autocompleteLocation(String prefix) {
        return trie.autocomplete(prefix);
    }

    public List<Location> findLocationsInRadius(String centerNode, double radius) {
        String lowerCenter = centerNode.toLowerCase();
        if (!vertices.containsKey(lowerCenter)) {
            return new ArrayList<>();
        }
        Location center = vertices.get(lowerCenter);
        return kdTree.radiusSearch(center.getX(), center.getY(), radius);
    }

    private void rebuildKDTree() {
        kdTree.rebuild(new ArrayList<>(vertices.values()));
    }

    // ==========================================
    // Pathfinding: Dijkstra's Algorithm
    // ==========================================

    public static class PathResult {
        private final List<String> nodes;
        private final double totalCost;

        public PathResult(List<String> nodes, double totalCost) {
            this.nodes = nodes;
            this.totalCost = totalCost;
        }

        public List<String> getNodes() {
            return nodes;
        }

        public double getTotalCost() {
            return totalCost;
        }

        @Override
        public String toString() {
            return String.join(" -> ", nodes) + " (Cost: " + String.format("%.2f", totalCost) + ")";
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            PathResult that = (PathResult) o;
            return Double.compare(that.totalCost, totalCost) == 0 && Objects.equals(nodes, that.nodes);
        }

        @Override
        public int hashCode() {
            return Objects.hash(nodes, totalCost);
        }
    }

    /**
     * Standard Dijkstra implementation using our custom MinHeap.
     * Respects active roads, blocked nodes, and blocked edges.
     */
    public synchronized PathResult findShortestPath(String src, String dest) {
        String lowerSrc = src.toLowerCase();
        String lowerDest = dest.toLowerCase();

        if (!vertices.containsKey(lowerSrc) || !vertices.containsKey(lowerDest)) {
            throw new IllegalArgumentException("Source or Destination location does not exist.");
        }

        Map<String, Double> dist = new HashMap<>();
        Map<String, String> parent = new HashMap<>();
        MinHeap<String> heap = new MinHeap<>();

        for (String node : vertices.keySet()) {
            dist.put(node, Double.POSITIVE_INFINITY);
        }

        dist.put(lowerSrc, 0.0);
        heap.insert(lowerSrc, 0.0);

        while (!heap.isEmpty()) {
            String u = heap.extractMin();

            if (u.equals(lowerDest)) {
                break;
            }

            double uDist = dist.get(u);
            if (uDist == Double.POSITIVE_INFINITY) break;

            Map<String, Road> neighbors = adjacencyList.get(u);
            if (neighbors == null) continue;

            for (Map.Entry<String, Road> entry : neighbors.entrySet()) {
                String v = entry.getKey();
                Road road = entry.getValue();

                // Validation rules:
                // 1. Road must be active.
                // 2. Node 'v' must not be blocked (used in Yen's algorithm).
                // 3. Edge u -> v must not be blocked (used in Yen's algorithm).
                if (!road.isActive() || blockedNodes.contains(v) || blockedEdges.contains(u + "->" + v)) {
                    continue;
                }

                double alt = uDist + road.getCost();
                if (alt < dist.get(v)) {
                    dist.put(v, alt);
                    parent.put(v, u);
                    heap.insert(v, alt);
                }
            }
        }

        double totalCost = dist.get(lowerDest);
        if (totalCost == Double.POSITIVE_INFINITY) {
            return null; // Unreachable
        }

        // Reconstruct path (with correct casing)
        List<String> pathNodes = new ArrayList<>();
        String curr = lowerDest;
        while (curr != null) {
            pathNodes.add(0, vertices.get(curr).getName());
            curr = parent.get(curr);
        }

        return new PathResult(pathNodes, totalCost);
    }

    // ==========================================
    // Pathfinding: Yen's K-Shortest Paths
    // ==========================================

    /**
     * Custom implementation of Yen's algorithm to find K loopless shortest paths.
     */
    public synchronized List<PathResult> findKShortestPaths(String src, String dest, int k) {
        List<PathResult> kPaths = new ArrayList<>();
        
        // Find the absolute shortest path first
        PathResult firstPath = findShortestPath(src, dest);
        if (firstPath == null) {
            return kPaths; // Target is completely unreachable
        }

        kPaths.add(firstPath);

        // Potential candidate paths
        PriorityQueue<PathResult> candidates = new PriorityQueue<>(Comparator.comparingDouble(PathResult::getTotalCost));

        for (int i = 1; i < k; i++) {
            PathResult previousPath = kPaths.get(i - 1);
            List<String> prevNodes = previousPath.getNodes();

            // Iterate over all nodes in the previous path except the destination
            for (int j = 0; j < prevNodes.size() - 1; j++) {
                String spurNode = prevNodes.get(j).toLowerCase();
                List<String> rootNodes = prevNodes.subList(0, j + 1);

                // 1. Temporarily block edges used by existing paths that share the same prefix
                for (PathResult p : kPaths) {
                    List<String> pNodes = p.getNodes();
                    if (pNodes.size() > j && isSublistEqual(pNodes.subList(0, j + 1), rootNodes)) {
                        String from = pNodes.get(j).toLowerCase();
                        String to = pNodes.get(j + 1).toLowerCase();
                        blockedEdges.add(from + "->" + to);
                    }
                }

                // 2. Temporarily block nodes in the root path (except spurNode) to avoid loops
                for (int m = 0; m < rootNodes.size() - 1; m++) {
                    blockedNodes.add(rootNodes.get(m).toLowerCase());
                }

                // 3. Find spur path from spurNode to dest
                PathResult spurPath = findShortestPath(spurNode, dest);
                if (spurPath != null) {
                    // Combine root path (nodes 0 to j) and spur path (spurNode to dest)
                    List<String> totalNodes = new ArrayList<>();
                    for (int m = 0; m < j; m++) {
                        totalNodes.add(prevNodes.get(m));
                    }
                    totalNodes.addAll(spurPath.getNodes());

                    double totalCost = 0.0;
                    boolean validCandidate = true;
                    // Compute cost manually to avoid issues with blocked edge metrics
                    for (int m = 0; m < totalNodes.size() - 1; m++) {
                        Road r = getRoad(totalNodes.get(m), totalNodes.get(m+1));
                        if (r == null) {
                            validCandidate = false;
                            break;
                        }
                        totalCost += r.getCost();
                    }

                    if (validCandidate) {
                        PathResult candidatePath = new PathResult(totalNodes, totalCost);
                        if (!kPaths.contains(candidatePath) && !containsPath(candidates, candidatePath)) {
                            candidates.add(candidatePath);
                        }
                    }
                }

                // 4. Restore blocked nodes and edges
                blockedNodes.clear();
                blockedEdges.clear();
            }

            if (candidates.isEmpty()) {
                break; // No more paths possible
            }

            kPaths.add(candidates.poll());
        }

        return kPaths;
    }

    private boolean isSublistEqual(List<String> list1, List<String> list2) {
        if (list1.size() != list2.size()) return false;
        for (int i = 0; i < list1.size(); i++) {
            if (!list1.get(i).equalsIgnoreCase(list2.get(i))) return false;
        }
        return true;
    }

    private boolean containsPath(Iterable<PathResult> collection, PathResult path) {
        for (PathResult p : collection) {
            if (p.equals(path)) return true;
        }
        return false;
    }

    // ==========================================
    // Connectivity & Diagnostics: Tarjan's SCC and BFS
    // ==========================================

    private static class TarjanState {
        int index = 0;
        final Map<String, Integer> dfn = new HashMap<>();
        final Map<String, Integer> low = new HashMap<>();
        final Set<String> inStack = new HashSet<>();
        final Stack<String> stack = new Stack<>();
        final List<List<String>> components = new ArrayList<>();
    }

    public synchronized Map<String, Object> getConnectivityDiagnostics() {
        Map<String, Object> diagnostics = new HashMap<>();

        // Collect all vertices
        List<String> nodes = new ArrayList<>(vertices.keySet());

        // 1. Total Active Edges & Suspended Links
        int activeEdges = 0;
        int suspendedEdges = 0;
        for (Map<String, Road> map : adjacencyList.values()) {
            for (Road r : map.values()) {
                if (r.isActive()) {
                    activeEdges++;
                } else {
                    suspendedEdges++;
                }
            }
        }
        diagnostics.put("activeEdgesCount", activeEdges);
        diagnostics.put("suspendedEdgesCount", suspendedEdges);

        // 2. Isolation Profiling (Operational Degree = 0)
        List<String> isolatedHubs = new ArrayList<>();
        for (String node : nodes) {
            int degree = 0;
            // Outgoing active edges
            if (adjacencyList.containsKey(node)) {
                for (Road r : adjacencyList.get(node).values()) {
                    if (r.isActive()) degree++;
                }
            }
            // Incoming active edges
            for (String otherNode : nodes) {
                if (!otherNode.equals(node)) {
                    Road incoming = getRoad(otherNode, node);
                    if (incoming != null && incoming.isActive()) {
                        degree++;
                    }
                }
            }
            if (degree == 0) {
                isolatedHubs.add(vertices.get(node).getName());
            }
        }
        diagnostics.put("isolatedHubs", isolatedHubs);

        // 3. Tarjan's Strongly Connected Components
        TarjanState state = new TarjanState();
        for (String node : nodes) {
            if (!state.dfn.containsKey(node)) {
                tarjanDFS(node, state);
            }
        }
        diagnostics.put("sccCount", state.components.size());
        diagnostics.put("sccGroups", state.components);

        // 4. Weakly Connected Components (treating graph as undirected)
        List<List<String>> wccGroups = getWeaklyConnectedComponents(nodes);
        diagnostics.put("wccCount", wccGroups.size());
        diagnostics.put("wccGroups", wccGroups);

        // 5. Global Reachability Evaluation
        // Strongly connected if there is exactly 1 SCC containing all vertices (and V > 0)
        boolean stronglyConnected = (nodes.isEmpty() || (state.components.size() == 1 && state.components.get(0).size() == nodes.size()));
        // Weakly connected if there is exactly 1 WCC containing all vertices (and V > 0)
        boolean weaklyConnected = (nodes.isEmpty() || (wccGroups.size() == 1 && wccGroups.get(0).size() == nodes.size()));

        diagnostics.put("stronglyConnected", stronglyConnected);
        diagnostics.put("weaklyConnected", weaklyConnected);

        return diagnostics;
    }

    private void tarjanDFS(String u, TarjanState state) {
        state.dfn.put(u, state.index);
        state.low.put(u, state.index);
        state.index++;
        state.stack.push(u);
        state.inStack.add(u);

        Map<String, Road> neighbors = adjacencyList.get(u);
        if (neighbors != null) {
            for (Map.Entry<String, Road> entry : neighbors.entrySet()) {
                String v = entry.getKey();
                Road road = entry.getValue();
                if (!road.isActive()) continue; // Skip inactive roads

                if (!state.dfn.containsKey(v)) {
                    tarjanDFS(v, state);
                    state.low.put(u, Math.min(state.low.get(u), state.low.get(v)));
                } else if (state.inStack.contains(v)) {
                    state.low.put(u, Math.min(state.low.get(u), state.dfn.get(v)));
                }
            }
        }

        if (state.low.get(u).equals(state.dfn.get(u))) {
            List<String> scc = new ArrayList<>();
            while (true) {
                String v = state.stack.pop();
                state.inStack.remove(v);
                scc.add(vertices.get(v).getName());
                if (v.equals(u)) {
                    break;
                }
            }
            state.components.add(scc);
        }
    }

    private List<List<String>> getWeaklyConnectedComponents(List<String> nodes) {
        List<List<String>> wccList = new ArrayList<>();
        Set<String> visited = new HashSet<>();

        // Create undirected adjacency list representation of active links
        Map<String, Set<String>> undirectedGraph = new HashMap<>();
        for (String node : nodes) {
            undirectedGraph.put(node, new HashSet<>());
        }

        for (String u : nodes) {
            Map<String, Road> neighbors = adjacencyList.get(u);
            if (neighbors == null) continue;
            for (Map.Entry<String, Road> entry : neighbors.entrySet()) {
                String v = entry.getKey();
                Road road = entry.getValue();
                if (road.isActive()) {
                    undirectedGraph.get(u).add(v);
                    undirectedGraph.get(v).add(u);
                }
            }
        }

        // BFS to extract components
        for (String node : nodes) {
            if (!visited.contains(node)) {
                List<String> component = new ArrayList<>();
                Queue<String> queue = new LinkedList<>();
                queue.add(node);
                visited.add(node);

                while (!queue.isEmpty()) {
                    String curr = queue.poll();
                    component.add(vertices.get(curr).getName());

                    for (String neighbor : undirectedGraph.get(curr)) {
                        if (!visited.contains(neighbor)) {
                            visited.add(neighbor);
                            queue.add(neighbor);
                        }
                    }
                }
                wccList.add(component);
            }
        }

        return wccList;
    }

    // ==========================================
    // Regional Exploration (BFS/DFS)
    // ==========================================

    public List<String> exploreRegion(String origin, boolean useBFS) {
        List<String> discoveryOrder = new ArrayList<>();
        String lowerOrigin = origin.toLowerCase();
        if (!vertices.containsKey(lowerOrigin)) {
            return discoveryOrder;
        }

        Set<String> visited = new HashSet<>();
        if (useBFS) {
            Queue<String> queue = new LinkedList<>();
            queue.add(lowerOrigin);
            visited.add(lowerOrigin);

            while (!queue.isEmpty()) {
                String u = queue.poll();
                discoveryOrder.add(vertices.get(u).getName());

                Map<String, Road> neighbors = adjacencyList.get(u);
                if (neighbors != null) {
                    // Sort neighbors alphabetically to make exploration deterministic
                    List<String> sortedNeighbors = new ArrayList<>(neighbors.keySet());
                    Collections.sort(sortedNeighbors);

                    for (String v : sortedNeighbors) {
                        Road r = neighbors.get(v);
                        if (r.isActive() && !visited.contains(v)) {
                            visited.add(v);
                            queue.add(v);
                        }
                    }
                }
            }
        } else {
            dfsExplore(lowerOrigin, visited, discoveryOrder);
        }

        return discoveryOrder;
    }

    private void dfsExplore(String u, Set<String> visited, List<String> discoveryOrder) {
        visited.add(u);
        discoveryOrder.add(vertices.get(u).getName());

        Map<String, Road> neighbors = adjacencyList.get(u);
        if (neighbors != null) {
            List<String> sortedNeighbors = new ArrayList<>(neighbors.keySet());
            Collections.sort(sortedNeighbors);

            for (String v : sortedNeighbors) {
                Road r = neighbors.get(v);
                if (r.isActive() && !visited.contains(v)) {
                    dfsExplore(v, visited, discoveryOrder);
                }
            }
        }
    }

    // ==========================================
    // Navigation Tree Synthesis (BFS/Shortest Path Tree)
    // ==========================================

    public static class TreeNode {
        private final String name;
        private final double weight;
        private final List<TreeNode> children;

        public TreeNode(String name, double weight) {
            this.name = name;
            this.weight = weight;
            this.children = new ArrayList<>();
        }

        public String getName() {
            return name;
        }

        public double getWeight() {
            return weight;
        }

        public List<TreeNode> getChildren() {
            return children;
        }

        public void addChild(TreeNode child) {
            children.add(child);
        }

        public String toAscii() {
            StringBuilder sb = new StringBuilder();
            buildAsciiString(sb, "", true);
            return sb.toString();
        }

        private void buildAsciiString(StringBuilder sb, String prefix, boolean isLast) {
            sb.append(prefix);
            sb.append(isLast ? "└── " : "├── ");
            sb.append(name);
            if (weight > 0.0) {
                sb.append(" (Weight: ").append(String.format("%.1f", weight)).append(")");
            }
            sb.append("\n");

            String newPrefix = prefix + (isLast ? "    " : "│   ");
            for (int i = 0; i < children.size(); i++) {
                children.get(i).buildAsciiString(sb, newPrefix, i == children.size() - 1);
            }
        }
    }

    /**
     * Synthesizes a hierarchical Navigation Tree (Dijkstra Shortest Path Tree) rooted at the chosen node.
     * Cleanly showcases parent-child relationships and shortest distance parameters.
     */
    public synchronized TreeNode generateNavigationTree(String rootNodeName) {
        String lowerRoot = rootNodeName.toLowerCase();
        if (!vertices.containsKey(lowerRoot)) {
            return null;
        }

        // Standard Dijkstra to determine shortest paths from root to all reachable nodes
        Map<String, Double> dist = new HashMap<>();
        Map<String, String> parent = new HashMap<>();
        MinHeap<String> heap = new MinHeap<>();

        for (String node : vertices.keySet()) {
            dist.put(node, Double.POSITIVE_INFINITY);
        }

        dist.put(lowerRoot, 0.0);
        heap.insert(lowerRoot, 0.0);

        while (!heap.isEmpty()) {
            String u = heap.extractMin();
            double uDist = dist.get(u);
            if (uDist == Double.POSITIVE_INFINITY) break;

            Map<String, Road> neighbors = adjacencyList.get(u);
            if (neighbors == null) continue;

            for (Map.Entry<String, Road> entry : neighbors.entrySet()) {
                String v = entry.getKey();
                Road road = entry.getValue();

                if (!road.isActive()) continue;

                double alt = uDist + road.getCost();
                if (alt < dist.get(v)) {
                    dist.put(v, alt);
                    parent.put(v, u);
                    heap.insert(v, alt);
                }
            }
        }

        // Build tree hierarchy from parent pointers
        // 1. Group children by parent node
        Map<String, List<String>> treeEdges = new HashMap<>();
        for (Map.Entry<String, String> entry : parent.entrySet()) {
            String child = entry.getKey();
            String par = entry.getValue();
            // Verify path is actually reachable (dist is finite)
            if (dist.get(child) != Double.POSITIVE_INFINITY) {
                treeEdges.putIfAbsent(par, new ArrayList<>());
                treeEdges.get(par).add(child);
            }
        }

        // 2. Build TreeNode nodes recursively
        return buildTreeNode(lowerRoot, 0.0, treeEdges, dist);
    }

    private TreeNode buildTreeNode(String u, double weight, Map<String, List<String>> treeEdges, Map<String, Double> dist) {
        String properName = vertices.get(u).getName();
        TreeNode node = new TreeNode(properName, weight);

        List<String> children = treeEdges.get(u);
        if (children != null) {
            // Sort children alphabetically for deterministic hierarchy
            children.sort(String::compareTo);
            for (String v : children) {
                double linkCost = dist.get(v) - dist.get(u);
                node.addChild(buildTreeNode(v, dist.get(v), treeEdges, dist));
            }
        }

        return node;
    }
}
