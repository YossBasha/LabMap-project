package com.example.labmap.model;

public class TimeSlot {
    private String id;
    private String timeRange;
    private boolean isOccupied;
    private String statusText;

    public TimeSlot(String id, String timeRange, boolean isOccupied, String statusText) {
        this.id = id;
        this.timeRange = timeRange;
        this.isOccupied = isOccupied;
        this.statusText = statusText;
    }

    public String getId() { return id; }
    public String getTimeRange() { return timeRange; }
    public boolean isOccupied() { return isOccupied; }
    public void setOccupied(boolean occupied) {
        isOccupied = occupied;
        this.statusText = occupied ? "Occupied" : "Available";
    }
    public String getStatusText() { return statusText; }
    public void setStatusText(String statusText) { this.statusText = statusText; }
}
