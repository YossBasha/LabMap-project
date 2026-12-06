package com.example.labmap.model;

import java.util.List;
import java.util.Map;

public class Room {
    private String id;
    private String name;
    private int floor;
    private String subtitle;
    private boolean isAvailable;
    private String statusText;
    private Map<String, List<TimeSlot>> scheduleByDay;

    public Room(String id, String name, int floor, String subtitle, boolean isAvailable, String statusText, Map<String, List<TimeSlot>> scheduleByDay) {
        this.id = id;
        this.name = name;
        this.floor = floor;
        this.subtitle = subtitle;
        this.isAvailable = isAvailable;
        this.statusText = statusText;
        this.scheduleByDay = scheduleByDay;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public int getFloor() { return floor; }
    public String getSubtitle() { return subtitle; }
    public boolean isAvailable() { return isAvailable; }
    public void setAvailable(boolean available) {
        isAvailable = available;
        this.statusText = available ? "Available" : "In Use";
    }
    public String getStatusText() { return statusText; }
    public Map<String, List<TimeSlot>> getScheduleByDay() { return scheduleByDay; }
    public List<TimeSlot> getSlotsForDay(String day) { return scheduleByDay.get(day); }
}
