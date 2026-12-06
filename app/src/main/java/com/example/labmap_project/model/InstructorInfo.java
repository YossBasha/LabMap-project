package com.example.labmap.model;

public class InstructorInfo {
    private String name;
    private String email;
    private String sections;
    private String assignedLab;
    private String officeHours;

    public InstructorInfo(String name, String email, String sections, String assignedLab, String officeHours) {
        this.name = name;
        this.email = email;
        this.sections = sections;
        this.assignedLab = assignedLab;
        this.officeHours = officeHours;
    }

    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getSections() { return sections; }
    public String getAssignedLab() { return assignedLab; }
    public String getOfficeHours() { return officeHours; }
}
