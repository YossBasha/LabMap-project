package com.example.labmap;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class TimetableRepository {
    public static final int STATUS_AVAILABLE = 0;
    public static final int STATUS_OCCUPIED = 1;
    public static final int STATUS_INSTRUCTOR = 2;
    public static final int STATUS_UNAVAILABLE = 3;

    public static final int START_OF_DAY_MINUTES = 9 * 60;  // 9:00 AM
    public static final int END_OF_DAY_MINUTES = 17 * 60;  // 5:00 PM

    public static final int[] SLOT_END_MINUTES = {
            11 * 60,
            13 * 60,
            15 * 60,
            17 * 60
    };

    public static class InstructorAccount {
        public final String id;
        public final String email;
        public final String name;
        public final String role;
        public final Set<String> courses = new LinkedHashSet<>();

        public InstructorAccount(String id, String email, String name, String role) {
            this.id = id;
            this.email = email;
            this.name = name;
            this.role = role;
        }

        public String getCoursesSummary() {
            if (courses.isEmpty()) return "General Faculty";
            return String.join(" • ", courses);
        }
    }

    public static class SlotEntry {
        public final int status;
        public final String desc;
        public final String ownerEmail;

        public SlotEntry(int status, String desc, String ownerEmail) {
            this.status = status;
            this.desc = desc;
            this.ownerEmail = ownerEmail;
        }
    }

    public static class TimetableSeed {
        public final String track;
        public final int day;
        public final int slot;
        public final String room;
        public final String course;
        public final String sessionType;
        public final String instructorName;
        public final String instructorEmail;
        /** Firebase key of this entry under /timetable (null until saved). */
        public String key;

        public TimetableSeed(String track, int day, int slot, String room, String course,
                             String sessionType, String instructorName, String instructorEmail) {
            this.track = track;
            this.day = day;
            this.slot = slot;
            this.room = room;
            this.course = course;
            this.sessionType = sessionType;
            this.instructorName = instructorName;
            this.instructorEmail = instructorEmail;
        }
    }

    public List<InstructorAccount> getAllAccounts() {
        return new ArrayList<>(accountList);
    }

    public static class ScheduledClassItem {
        public final String track;
        public final int day;
        public final int slot;
        public final String room;
        public final String course;
        public final String sessionType;
        public final String instructorName;
        public final String instructorEmail;

        public ScheduledClassItem(TimetableSeed seed) {
            this.track = seed.track;
            this.day = seed.day;
            this.slot = seed.slot;
            this.room = seed.room;
            this.course = seed.course;
            this.sessionType = seed.sessionType;
            this.instructorName = seed.instructorName;
            this.instructorEmail = seed.instructorEmail;
        }

        public String getDayName() {
            String[] days = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday"};
            return (day >= 0 && day < days.length) ? days[day] : "Day " + day;
        }

        public String getSlotTime() {
            String[] slots = {"9:00 AM – 11:00 AM", "11:00 AM – 1:00 PM", "1:00 PM – 3:00 PM", "3:00 PM – 5:00 PM"};
            return (slot >= 0 && slot < slots.length) ? slots[slot] : "Slot " + slot;
        }

        public String getTitle() {
            return course + " • " + sessionType;
        }
    }

    private final Map<String, InstructorAccount> accountsByEmail = new LinkedHashMap<>();
    private final List<InstructorAccount> accountList = new ArrayList<>();
    private final List<TimetableSeed> allSeeds = new ArrayList<>();
    private InstructorAccount currentInstructor;

    private static TimetableRepository instance;

    public static synchronized TimetableRepository getInstance() {
        if (instance == null) {
            instance = new TimetableRepository();
        }
        return instance;
    }

    public TimetableRepository() {
        init();
    }

    private void init() {
        // Data now arrives live from Firebase (see CloudData); nothing is bundled in code.
        accountsByEmail.clear();
        accountList.clear();
        allSeeds.clear();
    }

    /** Replaces the instructor directory with the live one, keeping the signed-in user. */
    public synchronized void setAccountsFromRemote(List<InstructorAccount> accounts) {
        InstructorAccount prev = currentInstructor;
        accountsByEmail.clear();
        accountList.clear();
        for (InstructorAccount a : accounts) {
            addAccount(a.id, a.email, a.name, a.role);
        }
        if (prev != null) {
            String key = prev.email.toLowerCase(Locale.ROOT);
            if (!accountsByEmail.containsKey(key)) {
                addAccount(prev.id, prev.email, prev.name, prev.role); // e.g. the admin
            }
            currentInstructor = accountsByEmail.get(key);
        }
        recomputeCourses();
    }

    /** Replaces the whole timetable with the live one. */
    public synchronized void setSeedsFromRemote(List<TimetableSeed> seeds) {
        allSeeds.clear();
        allSeeds.addAll(seeds);
        recomputeCourses();
    }

    private void recomputeCourses() {
        for (InstructorAccount acc : accountList) acc.courses.clear();
        for (TimetableSeed s : allSeeds) {
            InstructorAccount acc = accountsByEmail.get(s.instructorEmail.toLowerCase(Locale.ROOT));
            if (acc != null) acc.courses.add(s.course);
        }
    }

    private void commitNew(TimetableSeed s) {
        s.key = CloudData.getInstance().newSeedKey();
        allSeeds.add(s);
        CloudData.getInstance().putSeed(s);
    }

    /** Finds an account by email, or registers one so any signed-in user maps to themselves. */
    public InstructorAccount getOrCreateAccount(String email, String name, String role) {
        if (email == null || email.trim().isEmpty()) return null;
        String key = email.trim().toLowerCase(Locale.ROOT);
        InstructorAccount existing = accountsByEmail.get(key);
        if (existing != null) return existing;
        String id = "U" + (accountList.size() + 1);
        addAccount(id, key, (name != null && !name.trim().isEmpty()) ? name.trim() : key, role != null ? role : "Instructor");
        return accountsByEmail.get(key);
    }

    private void addAccount(String id, String email, String name, String role) {
        InstructorAccount account = new InstructorAccount(id, email, name, role);
        accountsByEmail.put(email.toLowerCase(Locale.ROOT), account);
        accountList.add(account);
    }

    private void seed(String track, int day, int slot, String room, String course,
                      String sessionType, String instructorName, String instructorEmail) {
        TimetableSeed entry = new TimetableSeed(
                track, day, slot, room, course, sessionType, instructorName, instructorEmail
        );
        allSeeds.add(entry);

        InstructorAccount acc = accountsByEmail.get(instructorEmail.toLowerCase(Locale.ROOT));
        if (acc != null) {
            acc.courses.add(course);
        }
    }

    public InstructorAccount getCurrentInstructor() {
        return currentInstructor;
    }

    public void setCurrentInstructor(InstructorAccount instructor) {
        this.currentInstructor = instructor;
    }

    private List<ScheduledClassItem> deduplicateSeeds(List<TimetableSeed> seeds) {
        Map<String, ScheduledClassItem> unique = new LinkedHashMap<>();
        for (TimetableSeed s : seeds) {
            String key = (s.day + "|" + s.slot + "|" + s.room + "|" + s.course + "|" + s.instructorEmail)
                    .toLowerCase(Locale.ROOT);
            ScheduledClassItem existing = unique.get(key);
            if (existing == null) {
                unique.put(key, new ScheduledClassItem(s));
            } else if ("Rescheduled".equalsIgnoreCase(existing.sessionType)
                    && !"Rescheduled".equalsIgnoreCase(s.sessionType)) {
                unique.put(key, new ScheduledClassItem(s));
            }
        }
        return new ArrayList<>(unique.values());
    }

    public List<ScheduledClassItem> getCurrentInstructorClasses() {
        if (currentInstructor == null) return new ArrayList<>();
        List<TimetableSeed> matched = new ArrayList<>();
        for (TimetableSeed seed : allSeeds) {
            if (seed.instructorEmail.equalsIgnoreCase(currentInstructor.email)) {
                matched.add(seed);
            }
        }
        return deduplicateSeeds(matched);
    }

    public InstructorAccount resolveAccount(String rawInput) {
        if (rawInput == null || rawInput.trim().isEmpty() || accountList.isEmpty()) {
            return null;
        }

        String cleaned = rawInput.trim().toLowerCase(Locale.ROOT);
        if (accountsByEmail.containsKey(cleaned)) {
            return accountsByEmail.get(cleaned);
        }

        for (InstructorAccount acc : accountList) {
            if (acc.id.equalsIgnoreCase(cleaned) || acc.email.equalsIgnoreCase(cleaned)) {
                return acc;
            }
        }
        // Loose matching (only for bare IDs/usernames, never for full emails).
        if (!cleaned.contains("@") && cleaned.length() >= 3) {
            for (InstructorAccount acc : accountList) {
                if (acc.email.toLowerCase(Locale.ROOT).startsWith(cleaned + "@")
                        || acc.email.toLowerCase(Locale.ROOT).startsWith(cleaned + ".")) {
                    return acc;
                }
            }
        }

        return null;
    }

    public int getActiveMinutesOfDay(DebugClockOverlay clock) {
        if (clock != null && clock.isSimulated()) {
            return clock.getSimulatedMinutesOfDay();
        }
        Calendar now = Calendar.getInstance();
        return now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
    }

    public int getActiveDayIndex(DebugClockOverlay clock) {
        if (clock != null && clock.isSimulated()) {
            return clock.getSimulatedDayIndex();
        }
        int calDay = Calendar.getInstance().get(Calendar.DAY_OF_WEEK);
        switch (calDay) {
            case Calendar.SUNDAY:
                return 0;
            case Calendar.MONDAY:
                return 1;
            case Calendar.TUESDAY:
                return 2;
            case Calendar.WEDNESDAY:
                return 3;
            case Calendar.THURSDAY:
                return 4;
            default:
                return -1;
        }
    }

    public SlotEntry[][] getDetailedRoomSchedule(String roomName, DebugClockOverlay clock) {
        SlotEntry[][] schedule = new SlotEntry[5][4];

        for (int d = 0; d < 5; d++) {
            for (int s = 0; s < 4; s++) {
                schedule[d][s] = new SlotEntry(STATUS_AVAILABLE, "Available for reservation", null);
            }
        }

        String activeEmail = (currentInstructor != null) ? currentInstructor.email : "";

        for (TimetableSeed seed : allSeeds) {
            if (!seed.room.equalsIgnoreCase(roomName)) continue;

            boolean isCurrentOwner = seed.instructorEmail.equalsIgnoreCase(activeEmail);
            String label = seed.course + " • " + seed.sessionType + " (" + seed.instructorName + ")";
            SlotEntry existing = schedule[seed.day][seed.slot];

            if (existing.status == STATUS_INSTRUCTOR) {
                continue;
            }

            if (isCurrentOwner) {
                schedule[seed.day][seed.slot] = new SlotEntry(
                        STATUS_INSTRUCTOR,
                        seed.course + " • " + seed.sessionType,
                        seed.instructorEmail
                );
            } else if (existing.status == STATUS_AVAILABLE) {
                schedule[seed.day][seed.slot] = new SlotEntry(
                        STATUS_OCCUPIED,
                        label,
                        seed.instructorEmail
                );
            } else if (!existing.desc.contains(label) && !existing.desc.contains(" | ")) {
                schedule[seed.day][seed.slot] = new SlotEntry(
                        STATUS_OCCUPIED,
                        existing.desc + " | " + label,
                        existing.ownerEmail
                );
            }
        }

        for (int d = 0; d < 5; d++) {
            for (int s = 0; s < 4; s++) {
                SlotEntry entry = schedule[d][s];
                if (entry.status == STATUS_INSTRUCTOR || entry.status == STATUS_OCCUPIED) continue;

                schedule[d][s] = new SlotEntry(STATUS_AVAILABLE, "Available for reservation", null);
            }
        }

        return schedule;
    }

    public String getLiveRoomDirectoryStatus(String roomName, DebugClockOverlay clock) {
        int nowMinutes = getActiveMinutesOfDay(clock);
        int dayIndex = getActiveDayIndex(clock);
        if (dayIndex < 0 || dayIndex >= 5 || nowMinutes < START_OF_DAY_MINUTES || nowMinutes >= END_OF_DAY_MINUTES) {
            return "Available";
        }

        SlotEntry[][] roomSchedule = getDetailedRoomSchedule(roomName, clock);
        for (int s = 0; s < 4; s++) {
            int startMinutes = 9 * 60 + s * 120;
            int endMinutes = SLOT_END_MINUTES[s];
            if (nowMinutes >= startMinutes && nowMinutes < endMinutes) {
                int status = roomSchedule[dayIndex][s].status;
                if (status == STATUS_OCCUPIED || status == STATUS_INSTRUCTOR) {
                    return "In use";
                }
                return "Available";
            }
        }

        return "Available";
    }

    public String getDynamicRoomSubtitle(String roomName, String rawSubtitle, DebugClockOverlay clock) {
        String base = rawSubtitle != null ? rawSubtitle.trim() : "";

        String[] markers = {" • Free at ", " • Free until ", " • Available", " • Unavailable"};
        for (String marker : markers) {
            int idx = base.indexOf(marker);
            if (idx != -1) {
                base = base.substring(0, idx).trim();
            }
        }

        int nowMinutes = getActiveMinutesOfDay(clock);
        int dayIndex = getActiveDayIndex(clock);
        if (dayIndex < 0 || dayIndex >= 5 || nowMinutes < START_OF_DAY_MINUTES || nowMinutes >= END_OF_DAY_MINUTES) {
            return formatWithSuffix(base, "Available");
        }

        SlotEntry[][] schedule = getDetailedRoomSchedule(roomName, clock);
        String[] slotStartLabels = {"9:00 AM", "11:00 AM", "1:00 PM", "3:00 PM"};
        String[] slotEndLabels = {"11:00 AM", "1:00 PM", "3:00 PM", "5:00 PM"};

        for (int s = 0; s < 4; s++) {
            int startMin = 9 * 60 + s * 120;
            int endMin = SLOT_END_MINUTES[s];
            if (nowMinutes >= startMin && nowMinutes < endMin) {
                int st = schedule[dayIndex][s].status;
                if (st == STATUS_OCCUPIED || st == STATUS_INSTRUCTOR) {
                    return formatWithSuffix(base, "Free at " + slotEndLabels[s]);
                }
                for (int next = s + 1; next < 4; next++) {
                    int nextSt = schedule[dayIndex][next].status;
                    if (nextSt == STATUS_OCCUPIED || nextSt == STATUS_INSTRUCTOR) {
                        return formatWithSuffix(base, "Free until " + slotStartLabels[next]);
                    }
                }
                return formatWithSuffix(base, "Available");
            }
        }

        return formatWithSuffix(base, "Available");
    }

    private String formatWithSuffix(String base, String suffix) {
        return base.isEmpty() ? suffix : base + " • " + suffix;
    }

    public List<ScheduledClassItem> getStudentClassesForYear(int yearLevel) {
        return getStudentClassesForYear(yearLevel, "CS", "");
    }

    public List<ScheduledClassItem> getStudentClassesForYear(int yearLevel, String department, String section) {
        List<ScheduledClassItem> result = new ArrayList<>();
        if (yearLevel == 3) {
            String targetTrack = (department != null && !department.trim().isEmpty()) ? department.trim() : "CS";
            String normSec = section != null ? section.trim().toLowerCase(Locale.ROOT) : "";
            String secNum = normSec.replace("sec", "").trim();

            for (TimetableSeed seed : allSeeds) {
                if (!targetTrack.equalsIgnoreCase(seed.track)) continue;
                if (!secNum.isEmpty()) {
                    String st = seed.sessionType != null ? seed.sessionType.toLowerCase(Locale.ROOT) : "";
                    boolean isLecture = st.contains("lecture") || st.contains("all");
                    boolean matchesSec = st.contains("sec " + secNum) || st.contains("sec" + secNum)
                            || (st.contains("1-3") && ("1".equals(secNum) || "2".equals(secNum) || "3".equals(secNum)))
                            || (st.contains("1-4") && ("1".equals(secNum) || "2".equals(secNum) || "3".equals(secNum) || "4".equals(secNum)))
                            || (st.contains("2-3") && ("2".equals(secNum) || "3".equals(secNum)));
                    if (!isLecture && !matchesSec) continue;
                }
                result.add(new ScheduledClassItem(seed));
            }
            return result;
        }

        String yearTrack = "Y" + yearLevel;
        List<TimetableSeed> yearMatched = new ArrayList<>();
        for (TimetableSeed seed : allSeeds) {
            if (yearTrack.equalsIgnoreCase(seed.track)) {
                yearMatched.add(seed);
            }
        }
        return deduplicateSeeds(yearMatched);
    }

    public List<ScheduledClassItem> getAllScheduledClasses() {
        return deduplicateSeeds(allSeeds);
    }

    public static int parseDayIndex(String dayName) {
        if (dayName == null) return 0;
        switch (dayName.trim().toLowerCase(Locale.ROOT)) {
            case "monday": return 1;
            case "tuesday": return 2;
            case "wednesday": return 3;
            case "thursday": return 4;
            default: return 0;
        }
    }

    public static int parseSlotIndex(String slotTime) {
        if (slotTime == null) return 0;
        String s = slotTime.trim();
        if (s.startsWith("9:00") || s.startsWith("9 AM")) return 0;
        if (s.startsWith("11:00") || s.startsWith("11 AM")) return 1;
        if (s.startsWith("1:00") || s.startsWith("1 PM") || s.startsWith("13:00")) return 2;
        if (s.startsWith("3:00") || s.startsWith("3 PM") || s.startsWith("15:00")) return 3;
        return 0;
    }

    public void bookRoomSlot(String room, String day, String slotTime, String note,
                             String instructorName, String instructorEmail) {
        int dayIdx = parseDayIndex(day);
        int slotIdx = parseSlotIndex(slotTime);
        String requestedCourse = (note != null && !note.trim().isEmpty()) ? note.trim() : "";
        String ownerName = (instructorName != null && !instructorName.isEmpty()) ? instructorName : "Instructor";
        String ownerEmail = (instructorEmail != null && !instructorEmail.isEmpty()) ? instructorEmail : "";

        String matchedCourse = requestedCourse;
        String matchedTrack = "CS";
        String matchedSession = "Reserved";

        for (TimetableSeed existing : allSeeds) {
            boolean sameInstructor = !ownerEmail.isEmpty() && existing.instructorEmail.equalsIgnoreCase(ownerEmail);
            boolean courseMatches = !requestedCourse.isEmpty()
                    && (existing.course.equalsIgnoreCase(requestedCourse)
                    || existing.course.toLowerCase(Locale.ROOT).contains(requestedCourse.toLowerCase(Locale.ROOT))
                    || requestedCourse.toLowerCase(Locale.ROOT).contains(existing.course.toLowerCase(Locale.ROOT)));

            if (courseMatches && (sameInstructor || requestedCourse.equalsIgnoreCase(existing.course))) {
                matchedCourse = existing.course;
                matchedTrack = existing.track;
                matchedSession = existing.sessionType + " (Reserved)";
                break;
            }
        }

        if (matchedCourse.isEmpty()) {
            InstructorAccount acc = accountsByEmail.get(ownerEmail.toLowerCase(Locale.ROOT));
            if (acc != null && !acc.courses.isEmpty()) {
                matchedCourse = acc.courses.iterator().next();
            } else {
                matchedCourse = "Reserved Session";
            }
        }

        commitNew(new TimetableSeed(
                matchedTrack,
                dayIdx,
                slotIdx,
                room,
                matchedCourse,
                matchedSession,
                ownerName,
                ownerEmail
        ));
    }

    public TimetableSeed rescheduleClass(String fromRoom, String fromDay, String fromSlotTime,
                                         String classTitle, String toRoom, String toDay, String toSlotTime,
                                         String instructorName, String instructorEmail) {
        int oldDayIdx = parseDayIndex(fromDay);
        int oldSlotIdx = parseSlotIndex(fromSlotTime);
        int newDayIdx = parseDayIndex(toDay);
        int newSlotIdx = parseSlotIndex(toSlotTime);
        String normalizedTitle = classTitle != null ? classTitle.trim() : "";

        for (int i = 0; i < allSeeds.size(); i++) {
            TimetableSeed oldSeed = allSeeds.get(i);
            boolean roomMatches = fromRoom == null || fromRoom.isEmpty() || oldSeed.room.equalsIgnoreCase(fromRoom);
            boolean slotMatches = oldSeed.day == oldDayIdx && oldSeed.slot == oldSlotIdx;
            boolean courseMatches = normalizedTitle.isEmpty()
                    || normalizedTitle.toLowerCase(Locale.ROOT).contains(oldSeed.course.toLowerCase(Locale.ROOT))
                    || oldSeed.course.toLowerCase(Locale.ROOT).contains(normalizedTitle.toLowerCase(Locale.ROOT));

            if (roomMatches && slotMatches && courseMatches) {
                TimetableSeed movedSeed = new TimetableSeed(
                        oldSeed.track,
                        newDayIdx,
                        newSlotIdx,
                        toRoom,
                        oldSeed.course,
                        oldSeed.sessionType,
                        oldSeed.instructorName,
                        oldSeed.instructorEmail
                );
                movedSeed.key = oldSeed.key;
                allSeeds.set(i, movedSeed);
                CloudData.getInstance().putSeed(movedSeed);
                return movedSeed;
            }
        }

        String courseName = normalizedTitle.isEmpty() ? "Rescheduled Class" : normalizedTitle;
        String ownerName = (instructorName != null && !instructorName.isEmpty()) ? instructorName : "Instructor";
        String ownerEmail = (instructorEmail != null && !instructorEmail.isEmpty()) ? instructorEmail : "";

        for (int i = allSeeds.size() - 1; i >= 0; i--) {
            TimetableSeed existing = allSeeds.get(i);
            if ("Rescheduled".equalsIgnoreCase(existing.sessionType)
                    && existing.day == newDayIdx
                    && existing.slot == newSlotIdx
                    && existing.room.equalsIgnoreCase(toRoom)
                    && existing.course.equalsIgnoreCase(courseName)
                    && existing.instructorEmail.equalsIgnoreCase(ownerEmail)) {
                CloudData.getInstance().removeSeed(existing.key);
                allSeeds.remove(i);
            }
        }

        TimetableSeed created = new TimetableSeed("CS", newDayIdx, newSlotIdx, toRoom, courseName, "Rescheduled", ownerName, ownerEmail);
        commitNew(created);
        return created;
    }

    public TimetableSeed cancelClass(String room, String day, String slotTime, String classTitle) {
        int dayIdx = parseDayIndex(day);
        int slotIdx = parseSlotIndex(slotTime);
        String normalizedTitle = classTitle != null ? classTitle.trim() : "";

        for (int i = 0; i < allSeeds.size(); i++) {
            TimetableSeed oldSeed = allSeeds.get(i);
            boolean roomMatches = room == null || room.isEmpty() || oldSeed.room.equalsIgnoreCase(room);
            boolean slotMatches = oldSeed.day == dayIdx && oldSeed.slot == slotIdx;
            boolean courseMatches = normalizedTitle.isEmpty()
                    || normalizedTitle.toLowerCase(Locale.ROOT).contains(oldSeed.course.toLowerCase(Locale.ROOT))
                    || oldSeed.course.toLowerCase(Locale.ROOT).contains(normalizedTitle.toLowerCase(Locale.ROOT));

            if (roomMatches && slotMatches && courseMatches) {
                allSeeds.remove(i);
                CloudData.getInstance().removeSeed(oldSeed.key);
                return oldSeed;
            }
        }
        return null;
    }
}