package com.example.labmap.model;

public class UserAccount {
    private final long id;
    private final String email;
    private final String password;
    private final String fullName;
    private final String role;       // "student", "instructor", "admin"
    private final int yearLevel;     // 1..4 for students (0 for non-students)
    private final String department; // e.g., "IT", "CS"
    private final String section;    // e.g., "Sec3", "Sec4"
    private final String studentId;  // e.g., "202401303"

    public UserAccount(long id, String email, String password, String fullName,
                       String role, int yearLevel, String department, String section, String studentId) {
        this.id = id;
        this.email = email;
        this.password = password;
        this.fullName = fullName;
        this.role = role;
        this.yearLevel = yearLevel;
        this.department = department;
        this.section = section;
        this.studentId = studentId;
    }

    public long getId() { return id; }
    public String getEmail() { return email; }
    public String getPassword() { return password; }
    public String getFullName() { return fullName; }
    public String getRole() { return role; }
    public int getYearLevel() { return yearLevel; }
    public String getDepartment() { return department; }
    public String getSection() { return section; }
    public String getStudentId() { return studentId; }

    public String getFormattedSection() {
        String dept = department != null ? department.trim() : "";
        String sec = section != null ? section.trim() : "";
        if (!dept.isEmpty() && !sec.isEmpty()) {
            return dept + " " + sec;
        }
        return !sec.isEmpty() ? sec : dept;
    }
}
