# SmartRoute Technologies: Core Navigation Engine for Smart Cities

Welcome to the **SmartRoute Core Navigation Engine**, a high-performance, localized full-stack urban navigation system engineered from scratch in **Java 17**. 

This system was built for the Advanced DSA Placement Hackathon. It focuses on the strategic implementation of foundational data structures and optimal graph algorithms to handle dynamic edge mutations, topological connectivity diagnostics, and pathfinding queries instantly.

---

## 🚀 Advanced DSA Implementations

Rather than relying on third-party libraries, all algorithms and data structures have been custom-implemented from scratch:

| Data Structure / Algorithm | File Location | Purpose & Complexity |
| :--- | :--- | :--- |
| **Dynamic Adjacency List Graph** | [`Graph.java`](src/smartroute/core/Graph.java) | Manages vertices (Locations) and edges (Roads) in memory. Supports instantaneous mutations. Insert/Delete: $O(1)$ amortized. |
| **Index-Mapped Binary Min-Heap** | [`MinHeap.java`](src/smartroute/core/MinHeap.java) | Serves as the priority queue for Dijkstra's algorithm. Provides fast lookup and key adjustments. Insert/ExtractMin/DecreaseKey: $O(\log N)$. |
| **Dijkstra's Pathfinding** | [`Graph.java`](src/smartroute/core/Graph.java) | Finds the shortest path between hubs while honoring active/closed edge states. Time Complexity: $O((E + V) \log V)$ with custom Min-Heap. |
| **Yen's K-Shortest Paths** | [`Graph.java`](src/smartroute/core/Graph.java) | Generates $K$ alternative loopless routing pathways by partitioning the graph via node/edge blocks. Time Complexity: $O(K \cdot V \cdot (E + V \log V))$. |
| **Tarjan's SCC Algorithm** | [`Graph.java`](src/smartroute/core/Graph.java) | Computes Strongly Connected Components (SCC) to verify directed reachability in linear time: $O(V + E)$. |
| **Weakly Connected Components** | [`Graph.java`](src/smartroute/core/Graph.java) | Uses Breadth-First Search (BFS) to audit undirected zones and group disjoint urban areas in $O(V + E)$ time. |
| **Prefix-Tree (Trie)** | [`Trie.java`](src/smartroute/core/Trie.java) | Indexes all location designations to provide real-time search autocompletion. Search/Insert: $O(L)$ where $L$ is word length. |
| **2D Spatial KD-Tree** | [`KDTree.java`](src/smartroute/core/KDTree.java) | Segments coordinates in 2D space. Executes range queries to retrieve all locations within Euclidean distance radius $R$ in $O(\sqrt{N} + K)$ time. |

---

## 📂 Project Structure

```
SmartRoute-STEP/
├── README.md               # System overview and instruction manual
├── run.bat                 # Windows interactive launcher script
├── data/
│   └── city_map.json       # Flat disk storage persistence file
├── web/                    # Front-end Assets served by Java AppServer
│   ├── index.html          # Semantic HTML layout
│   ├── index.css           # Premium dark-theme glassmorphism styles
│   └── app.js              # SVG map rendering and interactive controllers
└── src/
    └── smartroute/
        ├── core/           # Custom DSA Core Library
        │   ├── Location.java
        │   ├── Road.java
        │   ├── Graph.java
        │   ├── MinHeap.java
        │   ├── Trie.java
        │   └── KDTree.java
        ├── util/           # Serializer Utilities
        │   └── JsonParser.java  # Zero-dependency JSON parser
        ├── server/         # API & Web Hosting Server
        │   └── AppServer.java   # Embedded JDK HttpServer on Port 5000
        └── cli/            # Console Applications
            ├── CLIApp.java      # Specification A: Interactive CLI Engine
            ├── MenuApp.java     # Specification B: Console Menu UI
            └── VerifyRunner.java # Step-by-step 8-phase automated verification
```

---

## 🛠️ Execution & Operations Guide

We have bundled all build and launch commands into an interactive batch file [`run.bat`](run.bat). 

### Quick Start
To launch the system:
1. Double-click or run `run.bat` in your terminal.
2. Select your option [1-6]:
   - **`[1] Compile`**: Compiles all Java files into the `bin/` directory.
   - **`[2] Launch Web Server Backend`**: Starts the HTTP server on `http://localhost:5000`. You can visit this URL in your web browser to play with the dashboard!
   - **`[3] Launch Terminal Menu App`**: Starts the Spec B interactive menu system in the terminal.
   - **`[4] Launch Interactive CLI Engine`**: Starts the Spec A CLI command prompt in the terminal.
   - **`[5] Execute Automated Verification`**: Runs the 8-phase test checks sequentially.

---

## 🖥️ System Interface Configurations

### 1. Web Dashboard Panel (Specification C)
Located at `http://localhost:5000/`, it includes:
- **Interactive SVG Map**: Nodes are plotted with type-dependent icons (e.g. ✈️, 🚂, 🏥). Roads are drawn as directed links. Drag-and-drop nodes to update coordinates dynamically in the backend database.
- **Diagnostics Panel**: Polls the server real-time, showcasing reachability (Strongly/Weakly/Unconnected), isolated hubs, component groupings, and edge counts.
- **Pathfinder Terminal**: Highlights optimal route sequences in thick green and alternative paths (Yen's KSP) in purple.
- **Trie Autocomplete**: Type letters in search boxes to view autocomplete matching suggestions.
- **Radius Search**: Uses the KD-Tree to draw a dotted circular boundary and highlights all points bounded within distance $R$.

### 2. Structured Text Menu (Specification B)
Run `java -cp bin smartroute.cli.MenuApp` to start the administration menu:
```text
======================================================================
 SMARTROUTE MUNICIPAL CORE NAVIGATION SYSTEM
======================================================================
[1] Location Management (Add / Delete / View Hubs)
[2] Infrastructure Link Control (Create / Mutate / Suspend Roads)
[3] Execute Pathfinding Query (Shortest Route Matrix)
[4] Network Health Diagnostics (Connectivity & Isolation Audits)
[5] Regional Discovery Stream (Exploration Path Tracking)
...
```

### 3. Interactive CLI Engine (Specification A)
Run `java -cp bin smartroute.cli.CLIApp` to type commands directly:
- `--init-city` : Clears the current map state.
- `--add-node type="Airport" name="Alpha_Hub"` : Establishes a location.
- `--add-road from="Alpha_Hub" to="Metro_Care" distance=14.5 bidirectional=true` : Constructs edges.
- `--find-path from="Alpha_Hub" to="Metro_Care"` : Solves shortest routing.
- `--update-road-status from="Alpha_Hub" to="Metro_Care" status="CLOSED"` : Blocks pathways.

---

## 🧪 Validation & Verification Lifecycle

We have automated the 8 sequence testing phases from Section 4 of the problem statement in `VerifyRunner.java`.

To run the suite:
```bash
java -cp bin smartroute.cli.VerifyRunner
```

### Verification Steps Checked:
1. **Phase I (Construction)**: Adds base nodes (Airport, Railway Station, Hospital, College, Shopping Mall, Bus Stand) and rejects name collisions.
2. **Phase II (Topology)**: Maps roads and verifies active/directional matrix states.
3. **Phase III (Routing)**: Tests Dijkstra's path calculation (Airport -> Railway -> Hospital -> Shopping Mall).
4. **Phase IV (Dynamic updates)**: Suspends a primary link and verifies the engine instantly finds a detour (via Bus Stand and College).
5. **Phase V (Junction Deletion)**: Deletes a node (Hospital) and confirms that associated roads are pruned and target unreachability (`ERR_GRAPH_DISCONNECTED`) is correctly flagged.
6. **Phase VI (Tree Synthesis)**: Constructs the hierarchical shortest-path tree projection rooted at a node without infinite loops.
7. **Phase VII (Topological Audit)**: Counts active/suspended links, isolated hubs, and WCC component partitions.
8. **Phase VIII (State Cache)**: Writes the state to JSON on disk, instantiates a new graph, deserializes the JSON cache, and validates that metrics and routes match 100%.
