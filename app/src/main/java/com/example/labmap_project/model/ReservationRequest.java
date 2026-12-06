package com.example.labmap.model;

public class ReservationRequest {
    private String id;
    private String roomId;
    private String roomName;
    private String subtitle;
    private String day;
    private String timeSlot;
    private String status;
    private String note;
    private String instructorName;
    private String instructorEmail;
    private String alternativeSuggestedRoomName;
    private boolean hasConflict;
    private boolean rescheduleRequest;
    private boolean cancellationRequest;
    private String fromRoomName;
    private String fromDay;
    private String fromTimeSlot;
    private String classTitle;
    private int targetYearLevel;

    public ReservationRequest(String id, String roomId, String roomName, String subtitle, String day, String timeSlot, String status, String note, String instructorName, String instructorEmail) {
        this.id = id;
        this.roomId = roomId;
        this.roomName = roomName;
        this.subtitle = subtitle;
        this.day = day;
        this.timeSlot = timeSlot;
        this.status = status;
        this.note = note;
        this.instructorName = instructorName;
        this.instructorEmail = instructorEmail;
        this.alternativeSuggestedRoomName = null;
        this.hasConflict = false;
        this.targetYearLevel = 0;
    }

    public String getId() { return id; }
    public String getRoomId() { return roomId; }
    public String getRoomName() { return roomName; }
    public String getSubtitle() { return subtitle; }
    public String getDay() { return day; }
    public String getTimeSlot() { return timeSlot; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public String getInstructorName() { return instructorName != null ? instructorName : "Eng. Sarah Johnson"; }
    public String getInstructorEmail() { return instructorEmail != null ? instructorEmail : "sarah.j@fci.kfs.edu.eg"; }
    public String getAlternativeSuggestedRoomName() { return alternativeSuggestedRoomName; }
    public void setAlternativeSuggestedRoomName(String alternativeSuggestedRoomName) { this.alternativeSuggestedRoomName = alternativeSuggestedRoomName; }
    public boolean hasConflict() { return hasConflict; }
    public void setHasConflict(boolean hasConflict) { this.hasConflict = hasConflict; }
    public int getTargetYearLevel() { return targetYearLevel; }
    public void setTargetYearLevel(int targetYearLevel) { this.targetYearLevel = targetYearLevel; }

    public void setRescheduleDetails(String fromRoomName, String fromDay, String fromTimeSlot, String classTitle) {
        this.rescheduleRequest = true;
        this.fromRoomName = fromRoomName;
        this.fromDay = fromDay;
        this.fromTimeSlot = fromTimeSlot;
        this.classTitle = classTitle;
    }

    public void setCancellationDetails(String roomName, String day, String timeSlot, String classTitle) {
        this.cancellationRequest = true;
        this.fromRoomName = roomName;
        this.fromDay = day;
        this.fromTimeSlot = timeSlot;
        this.classTitle = classTitle;
    }

    public boolean isCancellationRequest() { return cancellationRequest; }
    public boolean isRescheduleRequest() { return rescheduleRequest; }
    public String getFromRoomName() { return fromRoomName; }
    public String getFromDay() { return fromDay; }
    public String getFromTimeSlot() { return fromTimeSlot; }
    public String getClassTitle() { return classTitle; }
}
