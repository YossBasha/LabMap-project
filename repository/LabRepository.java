package com.example.labmap.repository;

import android.content.Context;

import com.example.labmap.DebugClockOverlay;
import com.example.labmap.FirebaseSyncManager;
import com.example.labmap.TimetableRepository;
import com.example.labmap.CloudData;
import com.example.labmap.model.ReservationRequest;
import com.example.labmap.model.Room;
import com.example.labmap.model.ScheduleUpdate;
import com.example.labmap.model.TimeSlot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public class LabRepository {
    private static LabRepository instance;

    private final Map<String, Room> roomMap = new LinkedHashMap<>();
    private final List<ReservationRequest> reservationRequests = new ArrayList<>();
    private final AtomicInteger requestIdCounter = new AtomicInteger(1);
    private boolean suppressRemotePush = false;
    private List<RoomRow> remoteRooms = new ArrayList<>();

    /** A room as stored in Firebase (/rooms). */
    public static class RoomRow {
        public final String id, name, subtitle;
        public final int floor;
        public final boolean available;

        public RoomRow(String id, String name, int floor, String subtitle, boolean available) {
            this.id = id; this.name = name; this.floor = floor; this.subtitle = subtitle; this.available = available;
        }
    }

    public synchronized void setRoomsFromRemote(List<RoomRow> rows) {
        remoteRooms = new ArrayList<>(rows);
        rebuildRooms();
    }

    /** Rebuilds rooms from the live list, then re-marks slots taken by approved requests. */
    private void rebuildRooms() {
        roomMap.clear();
        initRooms();
        for (ReservationRequest req : reservationRequests) {
            if ("Approved".equalsIgnoreCase(req.getStatus())) markSlotOccupied(req);
        }
    }

    private LabRepository() {
        initRooms();
    }

    public static synchronized LabRepository getInstance() {
        if (instance == null) {
            instance = new LabRepository();
        }
        return instance;
    }

    public Room getRoomById(String id) {
        return roomMap.get(id);
    }

    public List<Room> getAllRooms() {
        return new ArrayList<>(roomMap.values());
    }

    public List<ReservationRequest> getReservationRequests() {
        checkAndMarkConflicts();
        return new ArrayList<>(reservationRequests);
    }

    public List<ReservationRequest> getRequestsForInstructor(String email) {
        checkAndMarkConflicts();
        List<ReservationRequest> result = new ArrayList<>();
        if (email == null) return result;
        for (ReservationRequest req : reservationRequests) {
            if (email.equalsIgnoreCase(req.getInstructorEmail())) {
                result.add(req);
            }
        }
        return result;
    }

    public void syncRequestToCloud(ReservationRequest req) {
        if (suppressRemotePush || req == null) return;
        FirebaseSyncManager.getInstance().upsertRequest(req);
    }

    public synchronized void replaceAllRequestsFromRemote(List<ReservationRequest> remoteList) {
        suppressRemotePush = true;
        try {
            reservationRequests.clear();
            int maxNumericId = 0;

            if (remoteList != null) {
                for (ReservationRequest remoteReq : remoteList) {
                    if (remoteReq == null) continue;
                    reservationRequests.add(remoteReq);
                    try {
                        int parsed = Integer.parseInt(remoteReq.getId().trim());
                        if (parsed > maxNumericId) maxNumericId = parsed;
                    } catch (NumberFormatException ignored) {
                    }
                }
            }

            if (maxNumericId >= requestIdCounter.get()) {
                requestIdCounter.set(maxNumericId + 1);
            }
            // The timetable itself is live in Firebase now, so approved requests are NOT replayed
            // onto it here; they only mark room slots as taken.
            rebuildRooms();
            checkAndMarkConflicts();
        } finally {
            suppressRemotePush = false;
        }
    }

    public ReservationRequest addReservationRequestWithInstructor(String roomId, String day, String timeSlotText, String instructorName, String instructorEmail) {
        Room room = getRoomById(roomId);
        String roomName = room != null ? room.getName() : "Lab A";
        String subtitle = room != null ? "Floor " + room.getFloor() + " • " + room.getSubtitle() : "Floor 1 • General CS";

        for (int i = 0; i < reservationRequests.size(); i++) {
            ReservationRequest existing = reservationRequests.get(i);
            if ("Pending".equalsIgnoreCase(existing.getStatus())
                    && existing.getInstructorEmail().equalsIgnoreCase(instructorEmail)
                    && existing.getDay().equalsIgnoreCase(day)
                    && existing.getTimeSlot().equalsIgnoreCase(timeSlotText)) {
                ReservationRequest replacement = new ReservationRequest(
                        existing.getId(),
                        roomId,
                        roomName,
                        subtitle,
                        day,
                        timeSlotText,
                        "Pending",
                        "Awaiting admin review",
                        instructorName,
                        instructorEmail
                );
                replacement.setTargetYearLevel(existing.getTargetYearLevel());
                reservationRequests.set(i, replacement);
                checkAndMarkConflicts();
                syncRequestToCloud(replacement);
                return replacement;
            }
        }

        String id = String.format(Locale.US, "%02d", requestIdCounter.getAndIncrement());
        ReservationRequest request = new ReservationRequest(
                id,
                roomId,
                roomName,
                subtitle,
                day,
                timeSlotText,
                "Pending",
                "Awaiting admin review",
                instructorName,
                instructorEmail
        );
        reservationRequests.add(0, request);
        checkAndMarkConflicts();
        syncRequestToCloud(request);
        return request;
    }

    private int inferTargetYearLevel(TimetableRepository.TimetableSeed seed, int fallbackYear) {
        if (fallbackYear > 0) return fallbackYear;
        if (seed != null && seed.track != null) {
            String t = seed.track.trim().toUpperCase(Locale.ROOT);
            if (t.startsWith("Y1")) return 1;
            if (t.startsWith("Y2")) return 2;
            if (t.startsWith("Y4")) return 4;
            if ("CS".equals(t) || "IT".equals(t) || "IS".equals(t) || "BIO".equals(t)) return 3;
        }
        return 0;
    }

    private void markSlotOccupied(ReservationRequest req) {
        Room room = getRoomById(req.getRoomId());
        if (room != null) {
            List<TimeSlot> slots = room.getSlotsForDay(req.getDay());
            if (slots != null) {
                for (TimeSlot slot : slots) {
                    if (slot.getTimeRange().equalsIgnoreCase(req.getTimeSlot())) {
                        slot.setOccupied(true);
                        break;
                    }
                }
            }
        }
    }

    /** Runs once, on the device that approves: updates the live timetable and notifies students. */
    private void applyApprovedEffect(ReservationRequest req, boolean pushStudentUpdate) {
        markSlotOccupied(req);

        if (req.isRescheduleRequest()) {
            TimetableRepository.TimetableSeed moved =
                    TimetableRepository.getInstance().rescheduleClass(
                            req.getFromRoomName(),
                            req.getFromDay(),
                            req.getFromTimeSlot(),
                            req.getClassTitle(),
                            req.getRoomName(),
                            req.getDay(),
                            req.getTimeSlot(),
                            req.getInstructorName(),
                            req.getInstructorEmail()
                    );
            if (pushStudentUpdate && !suppressRemotePush) {
                String subj = moved != null ? moved.course : (req.getClassTitle() != null ? req.getClassTitle() : "Class");
                String dept = (moved != null && !moved.track.startsWith("Y")) ? moved.track : "";
                String sec = moved != null ? moved.sessionType : "";
                int targetYear = inferTargetYearLevel(moved, req.getTargetYearLevel());
                String msg = subj + (sec.isEmpty() ? "" : " (" + sec + (dept.isEmpty() ? "" : " " + dept) + ")")
                        + " moved from " + req.getFromRoomName() + " (" + req.getFromDay() + " • " + req.getFromTimeSlot() + ")"
                        + " to " + req.getRoomName() + " (" + req.getDay() + " • " + req.getTimeSlot() + ").";
                ScheduleUpdate update = StudentRepository.getInstance().addScheduleUpdate(subj, msg, targetYear, dept, sec);
                if (update != null) {
                    FirebaseSyncManager.getInstance().pushStudentUpdate(update);
                }
            }
        } else if (req.isCancellationRequest()) {
            TimetableRepository.TimetableSeed cancelled =
                    TimetableRepository.getInstance().cancelClass(
                            req.getFromRoomName(),
                            req.getFromDay(),
                            req.getFromTimeSlot(),
                            req.getClassTitle()
                    );
            if (pushStudentUpdate && !suppressRemotePush) {
                String subj = cancelled != null ? cancelled.course : (req.getClassTitle() != null ? req.getClassTitle() : "Class");
                String dept = (cancelled != null && !cancelled.track.startsWith("Y")) ? cancelled.track : "";
                String sec = cancelled != null ? cancelled.sessionType : "";
                int targetYear = inferTargetYearLevel(cancelled, req.getTargetYearLevel());
                String msg = subj + (sec.isEmpty() ? "" : " (" + sec + (dept.isEmpty() ? "" : " " + dept) + ")")
                        + " session in " + req.getFromRoomName()
                        + " (" + req.getFromDay() + " • " + req.getFromTimeSlot() + ") has been cancelled.";
                ScheduleUpdate update = StudentRepository.getInstance().addScheduleUpdate(subj, msg, targetYear, dept, sec);
                if (update != null) {
                    FirebaseSyncManager.getInstance().pushStudentUpdate(update);
                }
            }
        } else {
            String courseName = (req.getClassTitle() != null && !req.getClassTitle().trim().isEmpty())
                    ? req.getClassTitle().trim()
                    : "Reserved Session";
            TimetableRepository.getInstance().bookRoomSlot(
                    req.getRoomName(),
                    req.getDay(),
                    req.getTimeSlot(),
                    courseName,
                    req.getInstructorName(),
                    req.getInstructorEmail()
            );
        }
    }

    public void approveReservationRequest(String requestId) {
        for (ReservationRequest req : reservationRequests) {
            if (req.getId().equalsIgnoreCase(requestId)) {
                req.setStatus("Approved");
                req.setNote("Approved by Department Admin");
                applyApprovedEffect(req, true);
                syncRequestToCloud(req);
                break;
            }
        }
        checkAndMarkConflicts();
    }

    public void rejectReservationRequest(String requestId, String adminNote) {
        for (ReservationRequest req : reservationRequests) {
            if (req.getId().equalsIgnoreCase(requestId)) {
                req.setStatus("Rejected");
                req.setNote(adminNote != null && !adminNote.trim().isEmpty() ? adminNote : "Declined by Admin due to schedule priority");
                syncRequestToCloud(req);
                break;
            }
        }
        checkAndMarkConflicts();
    }

    public void suggestAlternativeRoom(String requestId, String alternativeRoomId, String adminNote) {
        Room altRoom = getRoomById(alternativeRoomId);
        String altName = altRoom != null ? altRoom.getName() : "Lab B";

        for (ReservationRequest req : reservationRequests) {
            if (req.getId().equalsIgnoreCase(requestId)) {
                req.setStatus("Alternative Suggested");
                req.setAlternativeSuggestedRoomName(altName);
                String extraNote = (adminNote != null && !adminNote.trim().isEmpty())
                        ? " " + adminNote.trim()
                        : "";
                req.setNote("Admin suggested alternative: " + altName + "." + extraNote);
                syncRequestToCloud(req);
                break;
            }
        }
        checkAndMarkConflicts();
    }

    public void acceptSuggestedAlternative(String requestId) {
        for (ReservationRequest req : reservationRequests) {
            if (req.getId().equalsIgnoreCase(requestId)) {
                String altName = req.getAlternativeSuggestedRoomName();
                if (altName != null && !altName.trim().isEmpty()) {
                    req.setNote("Instructor accepted alternative room (" + altName.trim() + ")");
                } else {
                    req.setNote("Instructor accepted alternative room (" + req.getRoomName() + ")");
                }
                req.setStatus("Approved");
                applyApprovedEffect(req, true);
                syncRequestToCloud(req);
                break;
            }
        }
        checkAndMarkConflicts();
    }

    public void declineSuggestedAlternative(String requestId) {
        for (ReservationRequest req : reservationRequests) {
            if (req.getId().equalsIgnoreCase(requestId)) {
                req.setStatus("Rejected");
                req.setNote("Instructor declined alternative room suggestion");
                syncRequestToCloud(req);
                break;
            }
        }
        checkAndMarkConflicts();
    }

    public void cancelReservationRequest(String requestId) {
        for (int i = 0; i < reservationRequests.size(); i++) {
            ReservationRequest req = reservationRequests.get(i);
            if (req.getId().equalsIgnoreCase(requestId)) {
                reservationRequests.remove(i);
                if (!suppressRemotePush) {
                    FirebaseSyncManager.getInstance().deleteRequest(req.getId());
                }
                break;
            }
        }
        checkAndMarkConflicts();
    }

    /** Admin: clears all requests and restores the bundled starter data everywhere. */
    public void resetSchedulesAndRequests(Context context) {
        suppressRemotePush = true;
        try {
            List<ReservationRequest> existing = new ArrayList<>(reservationRequests);
            reservationRequests.clear();
            requestIdCounter.set(1);
            for (ReservationRequest req : existing) {
                if (req != null && req.getId() != null) {
                    FirebaseSyncManager.getInstance().deleteRequest(req.getId());
                }
            }
            CloudData.getInstance().overwriteFromBundle(context);
        } finally {
            suppressRemotePush = false;
        }
    }

    public void setRoomAvailability(Context context, Room room, boolean available) {
        if (room == null) return;
        room.setAvailable(available);
        CloudData.getInstance().setRoomAvailable(room.getId(), available);
    }

    public int getPendingCount() {
        int count = 0;
        for (ReservationRequest req : reservationRequests) {
            if ("Pending".equalsIgnoreCase(req.getStatus())) {
                count++;
            }
        }
        return count;
    }

    public int getConflictsCount() {
        int count = 0;
        for (ReservationRequest req : reservationRequests) {
            if (req.hasConflict() && "Pending".equalsIgnoreCase(req.getStatus())) {
                count++;
            }
        }
        return count;
    }

    public int getAvailableRoomsCount(DebugClockOverlay clock) {
        TimetableRepository repo = TimetableRepository.getInstance();
        int count = 0;
        for (Room room : roomMap.values()) {
            if (!room.isAvailable()) continue;
            String live = repo.getLiveRoomDirectoryStatus(room.getName(), clock);
            if ("Available".equalsIgnoreCase(live)) {
                count++;
            }
        }
        return count;
    }

    public int getAvailableRoomsCount() {
        return getAvailableRoomsCount(null);
    }

    public void checkAndMarkConflicts() {
        Map<String, List<ReservationRequest>> slotGroupMap = new HashMap<>();

        for (ReservationRequest req : reservationRequests) {
            req.setHasConflict(false);
            if ("Pending".equalsIgnoreCase(req.getStatus())) {
                String key = req.getRoomId() + "_" + req.getDay() + "_" + req.getTimeSlot();
                slotGroupMap.computeIfAbsent(key, k -> new ArrayList<>()).add(req);
            }
        }

        for (List<ReservationRequest> group : slotGroupMap.values()) {
            if (group != null && group.size() > 1) {
                for (ReservationRequest req : group) {
                    req.setHasConflict(true);
                }
            }
        }
    }

    private void initRooms() {
        for (RoomRow r : remoteRooms) {
            addRoom(r.id, r.name, r.floor, r.subtitle, r.available, r.available ? "Available" : "In Use");
        }
    }

    private void addRoom(String id, String name, int floor, String subtitle, boolean isAvailable, String statusText) {
        Map<String, List<TimeSlot>> schedule = createDefaultSchedule(isAvailable);
        Room room = new Room(id, name, floor, subtitle, isAvailable, statusText, schedule);
        roomMap.put(id, room);
    }

    private Map<String, List<TimeSlot>> createDefaultSchedule(boolean isAvailable) {
        Map<String, List<TimeSlot>> map = new HashMap<>();
        String[] days = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday"};

        for (String day : days) {
            List<TimeSlot> slots = new ArrayList<>();
            slots.add(new TimeSlot(day + "_1", "9:00 AM – 11:00 AM", !isAvailable, isAvailable ? "Available" : "Occupied"));
            slots.add(new TimeSlot(day + "_2", "11:00 AM – 1:00 PM", !isAvailable, isAvailable ? "Available" : "Occupied"));
            slots.add(new TimeSlot(day + "_3", "1:00 PM – 3:00 PM", false, "Available"));
            slots.add(new TimeSlot(day + "_4", "3:00 PM – 5:00 PM", false, "Available"));
            map.put(day, slots);
        }
        return map;
    }
}