package smartroute.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A custom 2D spatial indexing KD-Tree for range/radius searches.
 */
public class KDTree {
    private static class KDNode {
        Location location;
        KDNode left;
        KDNode right;
        boolean depthEven; // true if split on X, false if split on Y

        KDNode(Location location, boolean depthEven) {
            this.location = location;
            this.depthEven = depthEven;
        }
    }

    private KDNode root;

    /**
     * Builds/rebuilds the 2D KD-Tree from a list of locations.
     */
    public void rebuild(List<Location> locations) {
        this.root = buildTree(new ArrayList<>(locations), 0);
    }

    private KDNode buildTree(List<Location> locations, int depth) {
        if (locations.isEmpty()) {
            return null;
        }

        boolean depthEven = (depth % 2 == 0);
        if (depthEven) {
            locations.sort(Comparator.comparingDouble(Location::getX));
        } else {
            locations.sort(Comparator.comparingDouble(Location::getY));
        }

        int medianIndex = locations.size() / 2;
        Location medianLocation = locations.get(medianIndex);
        KDNode node = new KDNode(medianLocation, depthEven);

        // Sublist creates views, so we instantiate sublists using ArrayList to prevent recursion overhead issues
        node.left = buildTree(new ArrayList<>(locations.subList(0, medianIndex)), depth + 1);
        node.right = buildTree(new ArrayList<>(locations.subList(medianIndex + 1, locations.size())), depth + 1);

        return node;
    }

    /**
     * Performs a range search, returning all locations within the specified radius.
     */
    public List<Location> radiusSearch(double targetX, double targetY, double radius) {
        List<Location> results = new ArrayList<>();
        radiusSearchHelper(root, targetX, targetY, radius, results);
        return results;
    }

    private void radiusSearchHelper(KDNode node, double targetX, double targetY, double radius, List<Location> results) {
        if (node == null) {
            return;
        }

        double dx = node.location.getX() - targetX;
        double dy = node.location.getY() - targetY;
        double euclideanDistance = Math.sqrt(dx * dx + dy * dy);

        if (euclideanDistance <= radius) {
            results.add(node.location);
        }

        // Determine splitting dimension coordinate diff
        double splitDiff = node.depthEven ? (targetX - node.location.getX()) : (targetY - node.location.getY());

        if (splitDiff < 0) {
            // Target is on the left side of splitting plane
            radiusSearchHelper(node.left, targetX, targetY, radius, results);
            // If radius crosses the splitting plane, check the right side as well
            if (Math.abs(splitDiff) <= radius) {
                radiusSearchHelper(node.right, targetX, targetY, radius, results);
            }
        } else {
            // Target is on the right side of splitting plane
            radiusSearchHelper(node.right, targetX, targetY, radius, results);
            // If radius crosses the splitting plane, check the left side as well
            if (Math.abs(splitDiff) <= radius) {
                radiusSearchHelper(node.left, targetX, targetY, radius, results);
            }
        }
    }
}
