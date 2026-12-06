package com.example.labmap.model;

public class ScheduleUpdate {
    private String id;
    private String subjectName;
    private String message;
    private long createdAtMillis;
    private int targetYearLevel;
    private String targetDepartment;
    private String targetSection;
    private boolean isRead;

    public ScheduleUpdate(String id, String subjectName, String message, long createdAtMillis,
                          int targetYearLevel, String targetDepartment, String targetSection, boolean isRead) {
        this.id = id;
        this.subjectName = subjectName;
        this.message = message;
        this.createdAtMillis = createdAtMillis;
        this.targetYearLevel = targetYearLevel;
        this.targetDepartment = targetDepartment != null ? targetDepartment : "";
        this.targetSection = targetSection != null ? targetSection : "";
        this.isRead = isRead;
    }

    public String getId() { return id; }
    public String getSubjectName() { return subjectName; }
    public String getMessage() { return message; }
    public long getCreatedAtMillis() { return createdAtMillis; }
    public int getTargetYearLevel() { return targetYearLevel; }
    public String getTargetDepartment() { return targetDepartment; }
    public String getTargetSection() { return targetSection; }
    public boolean isRead() { return isRead; }
    public void setRead(boolean read) { isRead = read; }

    public String getRelativeTimestamp() {
        long diff = Math.max(0L, System.currentTimeMillis() - createdAtMillis);
        long mins = diff / 60_000L;
        if (mins < 1) return "Just now";
        if (mins < 60) return mins + (mins == 1 ? " min ago" : " mins ago");
        long hours = mins / 60L;
        if (hours < 24) return hours + (hours == 1 ? " hour ago" : " hours ago");
        long days = hours / 24L;
        return days + (days == 1 ? " day ago" : " days ago");
    }
}
