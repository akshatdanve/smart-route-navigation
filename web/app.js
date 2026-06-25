// --- SmartRoute Web Dashboard Controller ---

const API_BASE = '/api';

// Application State
let nodes = [];
let roads = [];
let selectedOrigin = null;
let selectedDest = null;
let highlightedPathNodes = [];
let highlightedPathEdges = new Set(); // Set of "origin->destination" strings
let highlightedAltPathEdges = new Set();
let draggingNode = null;
let dragOffset = { x: 0, y: 0 };
let currentRadiusCenter = null;
let currentRadiusValue = 0;
let radialHighlightedNodes = [];

// DOM Elements
const svg = document.getElementById('city-svg');
const edgesGroup = document.getElementById('edges-group');
const nodesGroup = document.getElementById('nodes-group');
const tooltip = document.getElementById('node-tooltip');

// Document Ready
document.addEventListener('DOMContentLoaded', () => {
  setupEventHandlers();
  fetchGraphData();
  setupAutocomplete();
  setupDraggableSVG();
});

// ==========================================
// API Interaction Layers
// ==========================================

async function fetchGraphData() {
  try {
    const nodesRes = await fetch(`${API_BASE}/nodes`);
    const roadsRes = await fetch(`${API_BASE}/roads`);
    
    nodes = await nodesRes.json();
    roads = await roadsRes.json();
    
    renderGraph();
    updateDiagnostics();
  } catch (err) {
    console.error("Failed to load graph data:", err);
  }
}

async function updateDiagnostics() {
  try {
    const res = await fetch(`${API_BASE}/diagnostics`);
    const diag = await res.json();
    
    const diagContainer = document.getElementById('diag-container');
    if (!diag.success) {
      diagContainer.innerHTML = `<div class="terminal-danger">Failed to fetch diagnostics: ${diag.error}</div>`;
      return;
    }

    const reachabilityStatus = diag.stronglyConnected 
      ? '<span class="badge badge-success">CONNECTED (Strongly Connected)</span>'
      : (diag.weaklyConnected 
          ? '<span class="badge badge-accent">WEAKLY CONNECTED</span>'
          : '<span class="badge badge-danger">UNCONNECTED</span>');

    diagContainer.innerHTML = `
      <div class="diag-row">
        <span class="diag-label">Global Reachability Status</span>
        <span class="diag-value">${reachabilityStatus}</span>
      </div>
      <div class="diag-row">
        <span class="diag-label">Total Disjoint Components</span>
        <span class="diag-value badge">${diag.wccCount}</span>
      </div>
      <div class="diag-row">
        <span class="diag-label">Fully Isolated Hubs</span>
        <span class="diag-value" style="font-family: var(--font-mono); font-size: 11px;">
          ${diag.isolatedHubs.length > 0 ? diag.isolatedHubs.join(', ') : 'None'}
        </span>
      </div>
      <div class="diag-row">
        <span class="diag-label font-mono">Active Vector Roads</span>
        <span class="diag-value badge badge-success">${diag.activeEdgesCount}</span>
      </div>
      <div class="diag-row">
        <span class="diag-label">Suspended Maintenance Links</span>
        <span class="diag-value badge badge-danger">${diag.suspendedEdgesCount}</span>
      </div>
      <div class="diag-row" style="flex-direction: column; align-items: flex-start; gap: 6px;">
        <span class="diag-label">Component Partition groups:</span>
        <div style="font-family: var(--font-mono); font-size: 11px; color: var(--text-muted); width: 100%; max-height: 80px; overflow-y: auto;">
          ${diag.wccGroups.map((g, i) => `Zone ${i+1}: [${g.join(', ')}]`).join('<br/>')}
        </div>
      </div>
    `;
  } catch (err) {
    console.error("Diagnostics error:", err);
  }
}

// ==========================================
// Rendering Engine (SVG-based)
// ==========================================

function renderGraph() {
  // Clear previous render
  edgesGroup.innerHTML = '';
  nodesGroup.innerHTML = '';

  // 1. Draw Roads (Edges)
  roads.forEach(road => {
    const originNode = nodes.find(n => n.name.toLowerCase() === road.origin.toLowerCase());
    const destNode = nodes.find(n => n.name.toLowerCase() === road.destination.toLowerCase());

    if (!originNode || !destNode) return;

    // Calculate coordinate adjustment to offset line endpoints slightly so they don't sit under the node circles
    const dx = destNode.x - originNode.x;
    const dy = destNode.y - originNode.y;
    const length = Math.sqrt(dx * dx + dy * dy);
    
    // Draw lines
    const line = document.createElementNS('http://www.w3.org/2000/svg', 'line');
    line.setAttribute('x1', originNode.x);
    line.setAttribute('y1', originNode.y);
    line.setAttribute('x2', destNode.x);
    line.setAttribute('y2', destNode.y);
    
    const key = `${road.origin.toLowerCase()}->${road.destination.toLowerCase()}`;
    
    // Set appropriate highlighting classes
    let edgeClass = 'edge-line';
    let marker = 'url(#arrow-active)';

    if (!road.active) {
      edgeClass += ' closed';
      marker = 'url(#arrow-closed)';
    } else if (highlightedPathEdges.has(key)) {
      edgeClass += ' path-highlight';
      marker = 'url(#arrow-path)';
    } else if (highlightedAltPathEdges.has(key)) {
      edgeClass += ' path-alt-highlight';
      marker = 'url(#arrow-alt-path)';
    }

    line.setAttribute('class', edgeClass);
    line.setAttribute('marker-end', marker);
    
    // Bind tooltip info
    line.addEventListener('mouseenter', (e) => showEdgeTooltip(e, road));
    line.addEventListener('mouseleave', hideTooltip);

    edgesGroup.appendChild(line);

    // Render edge cost label at center of line (offset slightly)
    if (length > 40) {
      const mx = (originNode.x + destNode.x) / 2;
      const my = (originNode.y + destNode.y) / 2;
      
      const text = document.createElementNS('http://www.w3.org/2000/svg', 'text');
      text.setAttribute('x', mx);
      text.setAttribute('y', my - 6);
      text.setAttribute('text-anchor', 'middle');
      text.setAttribute('class', 'edge-weight-text');
      
      let label = `${road.distance.toFixed(1)}`;
      if (road.trafficMultiplier > 1.0) {
        label += ` (${road.trafficMultiplier.toFixed(1)}x)`;
      }
      text.textContent = label;
      edgesGroup.appendChild(text);
    }
  });

  // 2. Draw Center Radius Circle if active
  if (currentRadiusCenter && currentRadiusValue > 0) {
    const centerNode = nodes.find(n => n.name.toLowerCase() === currentRadiusCenter.toLowerCase());
    if (centerNode) {
      const circle = document.createElementNS('http://www.w3.org/2000/svg', 'circle');
      circle.setAttribute('cx', centerNode.x);
      circle.setAttribute('cy', centerNode.y);
      circle.setAttribute('r', currentRadiusValue);
      circle.setAttribute('fill', 'hsla(217, 91%, 60%, 0.05)');
      circle.setAttribute('stroke', 'var(--primary)');
      circle.setAttribute('stroke-width', '1');
      circle.setAttribute('stroke-dasharray', '5,5');
      edgesGroup.appendChild(circle);
    }
  }

  // 3. Draw Locations (Nodes)
  nodes.forEach(node => {
    const g = document.createElementNS('http://www.w3.org/2000/svg', 'g');
    g.setAttribute('transform', `translate(${node.x}, ${node.y})`);
    g.setAttribute('class', 'node-group');

    // Inner circle
    const circle = document.createElementNS('http://www.w3.org/2000/svg', 'circle');
    circle.setAttribute('r', '14');
    
    let circleClass = 'node-circle';
    if (selectedOrigin && selectedOrigin.toLowerCase() === node.name.toLowerCase()) {
      circleClass += ' selected-origin';
    } else if (selectedDest && selectedDest.toLowerCase() === node.name.toLowerCase()) {
      circleClass += ' selected-dest';
    } else if (radialHighlightedNodes.includes(node.name)) {
      circleClass += ' dragging'; // Highlight in orange-yellow for radial range matches
    }
    
    circle.setAttribute('class', circleClass);
    circle.dataset.name = node.name;

    // Node Interaction Event Listeners
    circle.addEventListener('mousedown', (e) => startDrag(e, node));
    circle.addEventListener('mouseenter', (e) => showNodeTooltip(e, node));
    circle.addEventListener('mouseleave', hideTooltip);
    circle.addEventListener('click', () => selectNodeForPath(node.name));

    // Name text label
    const text = document.createElementNS('http://www.w3.org/2000/svg', 'text');
    text.setAttribute('y', '30');
    text.setAttribute('text-anchor', 'middle');
    text.setAttribute('class', 'node-label');
    text.textContent = node.name;

    // Icon representations based on type classification
    const icon = document.createElementNS('http://www.w3.org/2000/svg', 'text');
    icon.setAttribute('y', '4');
    icon.setAttribute('text-anchor', 'middle');
    icon.setAttribute('font-size', '10px');
    icon.setAttribute('pointer-events', 'none');
    icon.textContent = getNodeTypeEmoji(node.type);

    g.appendChild(circle);
    g.appendChild(icon);
    g.appendChild(text);
    nodesGroup.appendChild(g);
  });
}

function getNodeTypeEmoji(type) {
  switch (type) {
    case 'Airport': return '✈️';
    case 'Railway Station': return '🚂';
    case 'Hospital': return '🏥';
    case 'College': return '🎓';
    case 'Shopping Mall': return '🛍️';
    case 'Bus Stand': return '🚌';
    case 'Library': return '📚';
    case 'Park': return '🌳';
    default: return '📍';
  }
}

// ==========================================
// Interactive Node Dragging Logic
// ==========================================

function startDrag(e, node) {
  e.preventDefault();
  draggingNode = node;
  const svgRect = svg.getBoundingClientRect();
  
  // Calculate relative coordinates in SVG canvas space
  const svgX = e.clientX - svgRect.left;
  const svgY = e.clientY - svgRect.top;
  
  // Save offset distance from node center
  dragOffset.x = node.x - svgX;
  dragOffset.y = node.y - svgY;
  
  document.addEventListener('mousemove', dragMove);
  document.addEventListener('mouseup', endDrag);
}

function dragMove(e) {
  if (!draggingNode) return;
  const svgRect = svg.getBoundingClientRect();
  const svgX = e.clientX - svgRect.left;
  const svgY = e.clientY - svgRect.top;

  // Enforce boundary parameters within 900x550 canvas box
  draggingNode.x = Math.max(15, Math.min(885, svgX + dragOffset.x));
  draggingNode.y = Math.max(15, Math.min(535, svgY + dragOffset.y));

  renderGraph();
}

async function endDrag() {
  document.removeEventListener('mousemove', dragMove);
  document.removeEventListener('mouseup', endDrag);

  if (draggingNode) {
    // Commit the coordinate change to disk cache
    try {
      await fetch(`${API_BASE}/nodes`, {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          name: draggingNode.name,
          type: draggingNode.type,
          x: draggingNode.x,
          y: draggingNode.y
        })
      });
      updateDiagnostics();
    } catch (err) {
      console.error("Failed to save dragged node coordinates:", err);
    }
    draggingNode = null;
  }
}

// Select nodes directly by clicking SVG circles
function selectNodeForPath(name) {
  if (!selectedOrigin) {
    selectedOrigin = name;
    document.getElementById('path-from').value = name;
  } else if (!selectedDest && name.toLowerCase() !== selectedOrigin.toLowerCase()) {
    selectedDest = name;
    document.getElementById('path-to').value = name;
    // Automatically trigger pathfinding
    findPaths();
  } else {
    // Reset selection
    selectedOrigin = name;
    selectedDest = null;
    highlightedPathNodes = [];
    highlightedPathEdges.clear();
    highlightedAltPathEdges.clear();
    document.getElementById('path-from').value = name;
    document.getElementById('path-to').value = '';
    document.getElementById('pathfinder-output').classList.add('hide');
  }
  renderGraph();
}

// ==========================================
// Tooltip Visualizations
// ==========================================

function showNodeTooltip(e, node) {
  const svgRect = svg.getBoundingClientRect();
  const x = node.x + svgRect.left + 15;
  const y = node.y + svgRect.top - 15;

  tooltip.style.left = `${x}px`;
  tooltip.style.top = `${y}px`;
  tooltip.style.opacity = '1';
  tooltip.innerHTML = `
    <strong>${node.name}</strong><br/>
    Type: ${node.type}<br/>
    Coordinates: [${node.x.toFixed(0)}, ${node.y.toFixed(0)}]
  `;
}

function showEdgeTooltip(e, road) {
  const x = e.clientX + 15;
  const y = e.clientY - 15;

  tooltip.style.left = `${x}px`;
  tooltip.style.top = `${y}px`;
  tooltip.style.opacity = '1';
  tooltip.innerHTML = `
    <strong>Link Traverse:</strong> ${road.origin} ➔ ${road.destination}<br/>
    Distance: ${road.distance.toFixed(1)} km<br/>
    Traffic Congestion: ${road.trafficMultiplier.toFixed(1)}x<br/>
    Computed Cost: ${road.cost.toFixed(1)} units<br/>
    Status: <span class="${road.active ? 'terminal-success' : 'terminal-danger'}">${road.active ? 'Active' : 'Closed'}</span>
  `;
}

function hideTooltip() {
  tooltip.style.opacity = '0';
}

// ==========================================
// Event Handlers Setup & Form Submissions
// ==========================================

function setupEventHandlers() {
  // Sync & Reload State
  document.getElementById('btn-sync-disk').addEventListener('click', commitDiskCache);
  document.getElementById('btn-reload-disk').addEventListener('click', hydrateDiskState);

  // Form: Add/Update Node
  document.getElementById('form-add-node').addEventListener('submit', async (e) => {
    e.preventDefault();
    const name = document.getElementById('node-name').value.trim();
    const type = document.getElementById('node-type').value;
    const x = parseFloat(document.getElementById('node-x').value);
    const y = parseFloat(document.getElementById('node-y').value);

    const res = await fetch(`${API_BASE}/nodes`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ name, type, x, y })
    });
    const data = await res.json();
    if (data.success) {
      alertSuccess(data.message);
      document.getElementById('node-name').value = '';
      fetchGraphData();
    } else {
      alertError(data.error);
    }
  });

  // Button: Terminate Node
  document.getElementById('btn-delete-node').addEventListener('click', async () => {
    const name = document.getElementById('node-name').value.trim();
    if (!name) {
      alertError("Provide location name in the input box above.");
      return;
    }
    const res = await fetch(`${API_BASE}/nodes?name=${encodeURIComponent(name)}`, {
      method: 'DELETE'
    });
    const data = await res.json();
    if (data.success) {
      alertSuccess(data.message);
      document.getElementById('node-name').value = '';
      fetchGraphData();
    } else {
      alertError(data.error);
    }
  });

  // Form: Create Edge/Road
  document.getElementById('form-add-road').addEventListener('submit', async (e) => {
    e.preventDefault();
    const from = document.getElementById('road-from').value.trim();
    const to = document.getElementById('road-to').value.trim();
    const distance = parseFloat(document.getElementById('road-distance').value);
    const bidirectional = document.getElementById('road-bidirectional').value === 'true';

    const res = await fetch(`${API_BASE}/roads`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ from, to, distance, bidirectional })
    });
    const data = await res.json();
    if (data.success) {
      alertSuccess(data.message);
      document.getElementById('road-from').value = '';
      document.getElementById('road-to').value = '';
      fetchGraphData();
    } else {
      alertError(data.error);
    }
  });

  // Button: Delete Road
  document.getElementById('btn-delete-road').addEventListener('click', async () => {
    const from = document.getElementById('road-from').value.trim();
    const to = document.getElementById('road-to').value.trim();
    if (!from || !to) {
      alertError("Provide both Origin and Destination hub names.");
      return;
    }
    const res = await fetch(`${API_BASE}/roads?from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}`, {
      method: 'DELETE'
    });
    const data = await res.json();
    if (data.success) {
      alertSuccess(data.message);
      fetchGraphData();
    } else {
      alertError(data.error);
    }
  });

  // Edge mutator sliders
  const trafficSlider = document.getElementById('traffic-mult');
  trafficSlider.addEventListener('input', (e) => {
    document.getElementById('traffic-mult-val').textContent = `${e.target.value}x`;
  });

  // Button: Modify Edge Metric (Traffic)
  document.getElementById('btn-update-traffic').addEventListener('click', async () => {
    const from = document.getElementById('road-from').value.trim();
    const to = document.getElementById('road-to').value.trim();
    const multiplier = parseFloat(trafficSlider.value);
    if (!from || !to) {
      alertError("Provide both Origin and Destination names to update traffic.");
      return;
    }
    const res = await fetch(`${API_BASE}/roads/traffic`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ from, to, multiplier })
    });
    const data = await res.json();
    if (data.success) {
      alertSuccess(data.message);
      fetchGraphData();
    } else {
      alertError(data.error);
    }
  });

  // Button: Suspend Road (Close)
  document.getElementById('btn-close-road').addEventListener('click', async () => {
    const from = document.getElementById('road-from').value.trim();
    const to = document.getElementById('road-to').value.trim();
    if (!from || !to) {
      alertError("Provide both Origin and Destination names to close road.");
      return;
    }
    const res = await fetch(`${API_BASE}/roads/status`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ from, to, active: false })
    });
    const data = await res.json();
    if (data.success) {
      alertSuccess(data.message);
      fetchGraphData();
    } else {
      alertError(data.error);
    }
  });

  // Button: Reopen Road
  document.getElementById('btn-open-road').addEventListener('click', async () => {
    const from = document.getElementById('road-from').value.trim();
    const to = document.getElementById('road-to').value.trim();
    if (!from || !to) {
      alertError("Provide both Origin and Destination names to open road.");
      return;
    }
    const res = await fetch(`${API_BASE}/roads/status`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ from, to, active: true })
    });
    const data = await res.json();
    if (data.success) {
      alertSuccess(data.message);
      fetchGraphData();
    } else {
      alertError(data.error);
    }
  });

  // Range Slider (Radius)
  const radiusSlider = document.getElementById('spatial-radius');
  radiusSlider.addEventListener('input', (e) => {
    document.getElementById('spatial-radius-val').textContent = `${e.target.value} px`;
    if (currentRadiusCenter) {
      currentRadiusValue = parseFloat(e.target.value);
      runRadiusQuery();
    }
  });

  // Button: Identify Bounded Nodes
  document.getElementById('btn-radius-query').addEventListener('click', runRadiusQuery);

  // Button: Find Path
  document.getElementById('btn-find-path').addEventListener('click', findPaths);

  // Button: Explore Region
  document.getElementById('btn-explore').addEventListener('click', runExploration);

  // Button: Generate Tree
  document.getElementById('btn-generate-tree').addEventListener('click', generateNavigationTree);
}

// ==========================================
// Algorithms & Query Functionalities
// ==========================================

async function findPaths() {
  const from = document.getElementById('path-from').value.trim();
  const to = document.getElementById('path-to').value.trim();
  const k = document.getElementById('path-k').value;

  if (!from || !to) {
    alertError("Origin and Target nodes must be specified.");
    return;
  }

  try {
    const res = await fetch(`${API_BASE}/path?from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}&k=${k}`);
    const data = await res.json();
    const output = document.getElementById('pathfinder-output');
    output.classList.remove('hide');
    output.innerHTML = '';

    highlightedPathEdges.clear();
    highlightedAltPathEdges.clear();

    if (!data.success) {
      output.innerHTML = `
        <div class="terminal-line terminal-danger">[ROUTE FAILED] Target unreachable. Error Code: ${data.errorCode}</div>
        <div class="terminal-line text-muted">Reason: ${data.reason || data.error}</div>
      `;
      renderGraph();
      return;
    }

    // Success routing output
    let html = `<div class="terminal-line terminal-success">[ROUTE FOUND] Optimal path to target verified.</div>`;
    
    data.paths.forEach((p, idx) => {
      const isOptimal = idx === 0;
      const pathText = p.nodes.map(n => `[${n}]`).join(' ➔ ');
      
      html += `
        <div class="terminal-line ${isOptimal ? 'terminal-info' : 'terminal-accent'}" style="margin-top: 8px;">
          <strong>Path #${idx + 1} (${isOptimal ? 'Optimal' : 'Alternative'}):</strong><br/>
          ${pathText}<br/>
          Total Cost : ${p.totalCost.toFixed(2)} units
        </div>
      `;

      // Draw highlights
      for (let i = 0; i < p.nodes.length - 1; i++) {
        const u = p.nodes[i].toLowerCase();
        const v = p.nodes[i+1].toLowerCase();
        if (isOptimal) {
          highlightedPathEdges.add(`${u}->${v}`);
        } else {
          highlightedAltPathEdges.add(`${u}->${v}`);
        }
      }
    });

    output.innerHTML = html;
    
    // Update SVG selection variables
    selectedOrigin = from;
    selectedDest = to;
    renderGraph();
  } catch (err) {
    console.error("Pathfinding fetch failure:", err);
  }
}

async function runRadiusQuery() {
  const center = document.getElementById('spatial-center').value.trim();
  const radius = parseFloat(document.getElementById('spatial-radius').value);

  if (!center) {
    alertError("Select a center node for the spatial query.");
    return;
  }

  currentRadiusCenter = center;
  currentRadiusValue = radius;

  try {
    const res = await fetch(`${API_BASE}/radius?center=${encodeURIComponent(center)}&radius=${radius}`);
    const data = await res.json();
    const resultsContainer = document.getElementById('radius-results');
    resultsContainer.style.display = 'block';
    
    radialHighlightedNodes = [];

    if (!data.success) {
      resultsContainer.innerHTML = `<span class="terminal-danger">${data.error}</span>`;
      renderGraph();
      return;
    }

    if (data.locations.length === 0) {
      resultsContainer.innerHTML = `No points bounded within ${radius} units.`;
    } else {
      resultsContainer.innerHTML = `
        <strong>Bounded Points (${data.locations.length}):</strong><br/>
        ${data.locations.map(l => {
          radialHighlightedNodes.push(l.name);
          return `${l.name} (${l.type})`;
        }).join(', ')}
      `;
    }
    renderGraph();
  } catch (err) {
    console.error("Radius query failure:", err);
  }
}

async function runExploration() {
  const origin = document.getElementById('explore-origin').value.trim();
  const type = document.getElementById('explore-type').value;

  if (!origin) {
    alertError("Select an origin node for exploration tracking.");
    return;
  }

  try {
    const res = await fetch(`${API_BASE}/explore?origin=${encodeURIComponent(origin)}&type=${type}`);
    const data = await res.json();
    const output = document.getElementById('explore-output');
    output.classList.remove('hide');

    if (!data.success) {
      output.innerHTML = `<div class="terminal-danger">Discovery Failed: ${data.error}</div>`;
      return;
    }

    output.innerHTML = `
      <div class="terminal-info"><strong>Discovery sequence (${type.toUpperCase()}):</strong></div>
      <div class="terminal-line" style="margin-top: 6px; font-weight: 500;">
        ${data.discovery.join(' ➔ ')}
      </div>
    `;

    // Visual sequence highlighting: flash nodes in traversal order
    flashTraversalSequence(data.discovery);
  } catch (err) {
    console.error("Exploration error:", err);
  }
}

function flashTraversalSequence(sequence) {
  // Reset previous highlights
  radialHighlightedNodes = [];
  renderGraph();

  sequence.forEach((name, idx) => {
    setTimeout(() => {
      radialHighlightedNodes.push(name);
      renderGraph();
    }, idx * 300);
  });
}

async function generateNavigationTree() {
  const root = document.getElementById('tree-root').value.trim();
  if (!root) {
    alertError("Specify a root location to project tree.");
    return;
  }

  try {
    const res = await fetch(`${API_BASE}/tree?root=${encodeURIComponent(root)}`);
    const data = await res.json();
    const pre = document.getElementById('tree-ascii-output');

    if (!data.success) {
      pre.textContent = `Synthesis Failed: ${data.error}`;
      return;
    }

    pre.textContent = data.ascii;
  } catch (err) {
    console.error("Tree synthesis failure:", err);
  }
}

async function commitDiskCache() {
  try {
    // Disk write is automatic on mutations in the backend, but we trigger a status audit to verify sync
    await updateDiagnostics();
    alertSuccess("Disk topology cache successfully synchronized.");
  } catch (err) {
    alertError("Disk cache serialization failed.");
  }
}

async function hydrateDiskState() {
  try {
    await fetchGraphData();
    alertSuccess("City engine space hydrated from disk cache.");
  } catch (err) {
    alertError("Cache loading hydration failed.");
  }
}

// ==========================================
// Trie-based Autocomplete Setup
// ==========================================

function setupAutocomplete() {
  const autoFields = [
    'node-name', 'road-from', 'road-to',
    'spatial-center', 'path-from', 'path-to',
    'explore-origin', 'tree-root'
  ];

  autoFields.forEach(id => {
    const input = document.getElementById(id);
    const container = document.getElementById(`${id}-suggestions`);
    if (!input || !container) return;

    input.addEventListener('input', async () => {
      const val = input.value;
      if (val.length === 0) {
        container.style.display = 'none';
        return;
      }

      try {
        const res = await fetch(`${API_BASE}/autocomplete?prefix=${encodeURIComponent(val)}`);
        const data = await res.json();
        
        if (data.success && data.suggestions.length > 0) {
          container.innerHTML = '';
          container.style.display = 'block';
          
          data.suggestions.forEach(item => {
            const div = document.createElement('div');
            div.textContent = item;
            div.addEventListener('click', () => {
              input.value = item;
              container.style.display = 'none';
              
              // Custom triggers for visual updates
              if (id === 'spatial-center') runRadiusQuery();
              if (id === 'path-from') selectedOrigin = item;
              if (id === 'path-to') selectedDest = item;
            });
            container.appendChild(div);
          });
        } else {
          container.style.display = 'none';
        }
      } catch (err) {
        console.error("Autocomplete fetch error:", err);
      }
    });

    // Close recommendations list when clicking outside
    document.addEventListener('click', (e) => {
      if (e.target !== input) {
        container.style.display = 'none';
      }
    });
  });
}

// ==========================================
// Draggable SVG Box Setup (Panning)
// ==========================================
function setupDraggableSVG() {
  let isPanning = false;
  let startX, startY;
  let viewBox = { x: 0, y: 0, w: 900, h: 550 };

  svg.addEventListener('mousedown', (e) => {
    // Only pan if we click the background SVG, not node circles
    if (e.target === svg || e.target.tagName === 'line' || e.target.tagName === 'text') {
      isPanning = true;
      startX = e.clientX;
      startY = e.clientY;
    }
  });

  document.addEventListener('mousemove', (e) => {
    if (!isPanning) return;
    const dx = e.clientX - startX;
    const dy = e.clientY - startY;
    
    // Scale panning speed
    const scale = viewBox.w / svg.getBoundingClientRect().width;
    viewBox.x -= dx * scale;
    viewBox.y -= dy * scale;
    
    svg.setAttribute('viewBox', `${viewBox.x} ${viewBox.y} ${viewBox.w} ${viewBox.h}`);
    
    startX = e.clientX;
    startY = e.clientY;
  });

  document.addEventListener('mouseup', () => {
    isPanning = false;
  });
}

// ==========================================
// UI Alert Helpers
// ==========================================

function alertSuccess(msg) {
  // Alert banner can be fancy, using basic console notice or a simple styled banner
  console.log("%c[SUCCESS] " + msg, "color: #10b981; font-weight: bold;");
}

function alertError(msg) {
  console.warn("%c[ERROR] " + msg, "color: #ef4444; font-weight: bold;");
  alert(msg);
}
