package com.example.labmap.model;

import java.util.List;

public class Subject {
    private String id;
    private String code;
    private String name;
    private int yearLevel;
    private String badgeText;
    private String lectureHall;
    private String description;
    private List<InstructorInfo> instructors;

    public Subject(String id, String code, String name, int yearLevel, String badgeText, String lectureHall, String description, List<InstructorInfo> instructors) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.yearLevel = yearLevel;
        this.badgeText = badgeText;
        this.lectureHall = lectureHall;
        this.description = description;
        this.instructors = instructors;
    }

    public String getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public int getYearLevel() { return yearLevel; }
    public String getBadgeText() { return badgeText; }
    public String getLectureHall() { return lectureHall; }
    public String getDescription() { return description; }
    public List<InstructorInfo> getInstructors() { return instructors; }
}
