package com.example.labmap.repository;

import com.example.labmap.model.InstructorInfo;
import com.example.labmap.model.ScheduleUpdate;
import com.example.labmap.model.Subject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class StudentRepository {
    private static StudentRepository instance;

    private final Map<String, Subject> subjectMap = new LinkedHashMap<>();
    private final List<ScheduleUpdate> scheduleUpdates = new ArrayList<>();

    private StudentRepository() {
        initSubjects();
    }

    public static synchronized StudentRepository getInstance() {
        if (instance == null) {
            instance = new StudentRepository();
        }
        return instance;
    }

    public boolean hasScheduleUpdate(String updateId) {
        if (updateId == null) return false;
        for (ScheduleUpdate update : scheduleUpdates) {
            if (updateId.equals(update.getId())) {
                return true;
            }
        }
        return false;
    }

    public void upsertScheduleUpdate(ScheduleUpdate incoming) {
        if (incoming == null) return;
        for (int i = 0; i < scheduleUpdates.size(); i++) {
            ScheduleUpdate existing = scheduleUpdates.get(i);
            if (existing.getId().equals(incoming.getId())) {
                incoming.setRead(existing.isRead());
                scheduleUpdates.set(i, incoming);
                return;
            }
        }
        scheduleUpdates.add(0, incoming);
    }

    private boolean matchesTrack(String department, String sections) {
        if (department == null || department.isEmpty()) return false;
        String s = sections != null ? sections.toLowerCase() : "";
        switch (department) {
            case "bio":
                return s.contains("bio");
            case "cs":
                return s.contains("cs");
            case "it":
                return s.contains("it");
            case "is":
                return s.contains("is");
            default:
                return false;
        }
    }

    public List<Subject> getSubjectsForYear(int yearLevel) {
        List<Subject> result = new ArrayList<>();
        for (Subject subject : subjectMap.values()) {
            if (subject.getYearLevel() == yearLevel) {
                result.add(subject);
            }
        }
        return result;
    }

    public List<Subject> getSubjectsForStudent(int yearLevel, String department, String section) {
        List<Subject> yearSubjects = getSubjectsForYear(yearLevel);
        String dept = department != null ? department.trim().toLowerCase() : "";
        if (yearLevel != 3 || dept.isEmpty()) {
            return yearSubjects;
        }
        String secNum = section != null ? section.trim().toLowerCase().replace("sec", "").trim() : "";
        List<Subject> filtered = new ArrayList<>();
        for (Subject subject : yearSubjects) {
            boolean matchesAnyTrack = false;
            for (InstructorInfo info : subject.getInstructors()) {
                if (matchesTrack(dept, info.getSections())) {
                    matchesAnyTrack = true;
                    break;
                }
            }
            if (!matchesAnyTrack) continue;

            List<InstructorInfo> matchingInstructors = new ArrayList<>();
            for (InstructorInfo info : subject.getInstructors()) {
                String s = info.getSections() != null ? info.getSections().toLowerCase() : "";
                if (!matchesTrack(dept, s)) continue;

                if (secNum.isEmpty() || s.contains("lecture") || s.contains("all")
                        || s.contains("sec " + secNum) || s.contains("sec" + secNum)
                        || (s.contains("1-3") && ("1".equals(secNum) || "2".equals(secNum) || "3".equals(secNum)))
                        || (s.contains("1-4") && ("1".equals(secNum) || "2".equals(secNum) || "3".equals(secNum) || "4".equals(secNum)))
                        || (s.contains("2-3") && ("2".equals(secNum) || "3".equals(secNum)))) {
                    matchingInstructors.add(info);
                }
            }
            if (matchingInstructors.isEmpty()) {
                matchingInstructors = subject.getInstructors();
            }
            filtered.add(new Subject(
                    subject.getId(),
                    subject.getCode(),
                    subject.getName(),
                    subject.getYearLevel(),
                    subject.getBadgeText(),
                    subject.getLectureHall(),
                    subject.getDescription(),
                    matchingInstructors
            ));
        }
        return filtered;
    }

    public List<Subject> searchSubjects(int yearLevel, String query) {
        List<Subject> result = new ArrayList<>();
        String lower = query == null ? "" : query.trim().toLowerCase();
        for (Subject subject : subjectMap.values()) {
            if (yearLevel > 0 && subject.getYearLevel() != yearLevel) {
                continue;
            }
            if (lower.isEmpty()
                    || subject.getName().toLowerCase().contains(lower)
                    || subject.getCode().toLowerCase().contains(lower)) {
                result.add(subject);
            }
        }
        return result;
    }

    public ScheduleUpdate addScheduleUpdate(String subjectName, String message, int targetYearLevel,
                                            String targetDepartment, String targetSection) {
        String id = "up_" + System.currentTimeMillis();
        ScheduleUpdate update = new ScheduleUpdate(
                id,
                subjectName,
                message,
                System.currentTimeMillis(),
                targetYearLevel,
                targetDepartment,
                targetSection,
                false
        );
        if (!hasScheduleUpdate(id)) {
            upsertScheduleUpdate(update);
        }
        return update;
    }

    public List<ScheduleUpdate> getScheduleUpdatesForStudent(int yearLevel, String department, String section) {
        List<ScheduleUpdate> result = new ArrayList<>();
        String stuDept = department != null ? department.trim().toLowerCase() : "";
        String stuSecNum = section != null ? section.trim().toLowerCase().replace("sec", "").trim() : "";

        for (ScheduleUpdate update : scheduleUpdates) {
            if (update.isRead()) continue;
            if (update.getTargetYearLevel() != 0 && update.getTargetYearLevel() != yearLevel) {
                continue;
            }
            String updDept = update.getTargetDepartment().trim().toLowerCase();
            if (!updDept.isEmpty() && !stuDept.isEmpty() && !updDept.equals(stuDept)) {
                continue;
            }
            String updSec = update.getTargetSection().trim().toLowerCase();
            if (!updSec.isEmpty() && !stuSecNum.isEmpty()
                    && !updSec.contains("lecture") && !updSec.contains("all")) {
                boolean matches = updSec.contains("sec " + stuSecNum) || updSec.contains("sec" + stuSecNum)
                        || (updSec.contains("1-3") && ("1".equals(stuSecNum) || "2".equals(stuSecNum) || "3".equals(stuSecNum)))
                        || (updSec.contains("1-4") && ("1".equals(stuSecNum) || "2".equals(stuSecNum) || "3".equals(stuSecNum) || "4".equals(stuSecNum)))
                        || (updSec.contains("2-3") && ("2".equals(stuSecNum) || "3".equals(stuSecNum)));
                if (!matches) continue;
            }
            result.add(update);
        }
        return result;
    }

    public void markScheduleUpdateRead(String updateId) {
        for (ScheduleUpdate update : scheduleUpdates) {
            if (update.getId().equals(updateId)) {
                update.setRead(true);
                break;
            }
        }
    }

    private void initSubjects() {
        // Subjects arrive live from Firebase (see CloudData).
    }

    public synchronized void setSubjectsFromRemote(List<Subject> subjects) {
        subjectMap.clear();
        for (Subject s : subjects) addSubject(s);
    }

    private void addSubject(Subject subject) {
        subjectMap.put(subject.getId(), subject);
    }
}