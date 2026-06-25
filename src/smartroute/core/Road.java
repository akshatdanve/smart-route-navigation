package smartroute.core;

public class Road {
    private String origin;
    private String destination;
    private double distance;
    private boolean active;
    private double trafficMultiplier; // Default is 1.0 (multiplier for real-time congestion)

    public Road(String origin, String destination, double distance, boolean active) {
        this.origin = origin;
        this.destination = destination;
        this.distance = distance;
        this.active = active;
        this.trafficMultiplier = 1.0;
    }

    public Road(String origin, String destination, double distance, boolean active, double trafficMultiplier) {
        this.origin = origin;
        this.destination = destination;
        this.distance = distance;
        this.active = active;
        this.trafficMultiplier = trafficMultiplier;
    }

    public String getOrigin() {
        return origin;
    }

    public String getDestination() {
        return destination;
    }

    public double getDistance() {
        return distance;
    }

    public void setDistance(double distance) {
        this.distance = distance;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public double getTrafficMultiplier() {
        return trafficMultiplier;
    }

    public void setTrafficMultiplier(double trafficMultiplier) {
        this.trafficMultiplier = trafficMultiplier;
    }

    // Calculated cost: distance * trafficMultiplier
    public double getCost() {
        return distance * trafficMultiplier;
    }

    @Override
    public String toString() {
        return origin + " -> " + destination + " (Cost: " + getCost() + ", Distance: " + distance + ", Multiplier: " + trafficMultiplier + ", Status: " + (active ? "Active" : "Closed") + ")";
    }
}
