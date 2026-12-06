package com.example.labmap_project;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import com.example.labmap.model.ReservationRequest;
import com.example.labmap.model.ScheduleUpdate;
import com.example.labmap.repository.StudentRepository;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public class FirebaseSyncManager {
    public static final String DB_URL = "https://labmap-sync-default-rtdb.asia-southeast1.firebasedatabase.app";
    private static final String PREFS_NAME = "labmap_firebase_sync";
    private static final String KEY_SEEN_UPDATES = "seen_student_updates";

    private static FirebaseSyncManager instance;
    private final DatabaseReference rootRef;

    // One listener per owner tag (e.g. "activity", "service") so they don't overwrite each other.
    private final Map<String, ValueEventListener> requestsListeners = new HashMap<>();
    private final Map<String, ValueEventListener> studentUpdatesListeners = new HashMap<>();

    public interface StudentAlertListener {
        void onAlertReceived(String updateId, String subject, String message);
    }

    private FirebaseSyncManager() {
        rootRef = FirebaseDatabase.getInstance(DB_URL).getReference();
    }

    public static synchronized FirebaseSyncManager getInstance() {
        if (instance == null) {
            instance = new FirebaseSyncManager();
        }
        return instance;
    }

    public DatabaseReference getRoot() {
        return rootRef;
    }

    public synchronized void stopRequests(String ownerTag) {
        ValueEventListener old = requestsListeners.remove(ownerTag);
        if (old != null) {
            rootRef.child("requests").removeEventListener(old);
        }
    }

    public void upsertRequest(ReservationRequest req) {
        if (req == null || req.getId() == null) return;

        Map<String, Object> map = new HashMap<>();
        map.put("id", req.getId());
        map.put("roomId", req.getRoomId());
        map.put("roomName", req.getRoomName());
        map.put("subtitle", req.getSubtitle());
        map.put("day", req.getDay());
        map.put("timeSlot", req.getTimeSlot());
        map.put("status", req.getStatus());
        map.put("note", req.getNote());
        map.put("instructorName", req.getInstructorName());
        map.put("instructorEmail", req.getInstructorEmail());
        map.put("alternativeSuggestedRoomName", req.getAlternativeSuggestedRoomName());
        map.put("rescheduleRequest", req.isRescheduleRequest());
        map.put("cancellationRequest", req.isCancellationRequest());
        map.put("fromRoomName", req.getFromRoomName());
        map.put("fromDay", req.getFromDay());
        map.put("fromTimeSlot", req.getFromTimeSlot());
        map.put("classTitle", req.getClassTitle());
        map.put("targetYearLevel", req.getTargetYearLevel());
        map.put("updatedAt", System.currentTimeMillis());

        rootRef.child("requests").child(req.getId()).setValue(map);
    }

    public void deleteRequest(String requestId) {
        if (requestId == null || requestId.isEmpty()) return;
        rootRef.child("requests").child(requestId).removeValue();
    }

    public void pushStudentUpdate(ScheduleUpdate update) {
        if (update == null || update.getId() == null) return;

        Map<String, Object> map = new HashMap<>();
        map.put("id", update.getId());
        map.put("subjectName", update.getSubjectName());
        map.put("message", update.getMessage());
        map.put("createdAtMillis", update.getCreatedAtMillis());
        map.put("targetYearLevel", update.getTargetYearLevel());
        map.put("targetDepartment", update.getTargetDepartment());
        map.put("targetSection", update.getTargetSection());

        rootRef.child("student_updates").child(update.getId()).setValue(map);
    }

    public synchronized void observeRequests(String ownerTag, Consumer<List<ReservationRequest>> onLoaded) {
        DatabaseReference reqRef = rootRef.child("requests");
        ValueEventListener old = requestsListeners.remove(ownerTag);
        if (old != null) {
            reqRef.removeEventListener(old);
        }
        ValueEventListener requestsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<ReservationRequest> list = new ArrayList<>();
                for (DataSnapshot child : snapshot.getChildren()) {
                    ReservationRequest req = parseRequest(child);
                    if (req != null) {
                        list.add(req);
                    }
                }
                if (onLoaded != null) {
                    onLoaded.accept(list);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        };
        requestsListeners.put(ownerTag, requestsListener);
        reqRef.addValueEventListener(requestsListener);
    }

    public synchronized void stopStudentUpdates(String ownerTag) {
        ValueEventListener old = studentUpdatesListeners.remove(ownerTag);
        if (old != null) {
            rootRef.child("student_updates").removeEventListener(old);
        }
    }

    public synchronized void observeStudentUpdates(
            String ownerTag,
            Context context,
            int yearLevel,
            String department,
            String section,
            StudentAlertListener alertListener,
            Runnable onListUpdated
    ) {
        Context appCtx = context.getApplicationContext();
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        DatabaseReference updatesRef = rootRef.child("student_updates");

        stopStudentUpdates(ownerTag);

        ValueEventListener studentUpdatesListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Set<String> seenIds = new HashSet<>(prefs.getStringSet(KEY_SEEN_UPDATES, new HashSet<>()));
                boolean addedAny = false;
                boolean markedSeen = false;

                for (DataSnapshot child : snapshot.getChildren()) {
                    String id = str(child.child("id").getValue(), child.getKey());
                    if (id == null) continue;

                    String subject = str(child.child("subjectName").getValue(), "Schedule Update");
                    String message = str(child.child("message").getValue(), "");
                    long createdAt = lng(child.child("createdAtMillis").getValue(), System.currentTimeMillis());
                    int targetYear = (int) lng(child.child("targetYearLevel").getValue(), 0L);
                    String targetDept = str(child.child("targetDepartment").getValue(), "");
                    String targetSec = str(child.child("targetSection").getValue(), "");

                    if (!matchesStudent(yearLevel, department, section, targetYear, targetDept, targetSec)) {
                        continue;
                    }

                    if (!StudentRepository.getInstance().hasScheduleUpdate(id)) {
                        StudentRepository.getInstance().upsertScheduleUpdate(
                                new ScheduleUpdate(id, subject, message, createdAt, targetYear, targetDept, targetSec, false)
                        );
                        addedAny = true;
                    }

                    // Only the listener that actually shows alerts may mark an update as "seen";
                    // otherwise the UI listener would swallow notifications meant for the service.
                    if (alertListener != null && !seenIds.contains(id)) {
                        seenIds.add(id);
                        markedSeen = true;
                        alertListener.onAlertReceived(id, subject, message);
                    }
                }

                if (markedSeen) {
                    prefs.edit().putStringSet(KEY_SEEN_UPDATES, seenIds).apply();
                }
                if (addedAny && onListUpdated != null) {
                    onListUpdated.run();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        };
        studentUpdatesListeners.put(ownerTag, studentUpdatesListener);
        updatesRef.addValueEventListener(studentUpdatesListener);
    }

    private boolean matchesStudent(
            int yearLevel,
            String department,
            String section,
            int targetYear,
            String targetDept,
            String targetSec
    ) {
        if (targetYear != 0 && targetYear != yearLevel) {
            return false;
        }
        String stuDept = department != null ? department.trim().toLowerCase() : "";
        String updDept = targetDept != null ? targetDept.trim().toLowerCase() : "";
        if (!updDept.isEmpty() && !stuDept.isEmpty() && !updDept.equals(stuDept)) {
            return false;
        }

        String stuSecNum = section != null ? section.trim().toLowerCase().replace("sec", "").trim() : "";
        String updSec = targetSec != null ? targetSec.trim().toLowerCase() : "";
        if (!updSec.isEmpty() && !stuSecNum.isEmpty()
                && !updSec.contains("lecture") && !updSec.contains("all")) {
            return updSec.contains("sec " + stuSecNum) || updSec.contains("sec" + stuSecNum)
                    || (updSec.contains("1-3") && ("1".equals(stuSecNum) || "2".equals(stuSecNum) || "3".equals(stuSecNum)))
                    || (updSec.contains("1-4") && ("1".equals(stuSecNum) || "2".equals(stuSecNum) || "3".equals(stuSecNum) || "4".equals(stuSecNum)))
                    || (updSec.contains("2-3") && ("2".equals(stuSecNum) || "3".equals(stuSecNum)));
        }
        return true;
    }

    private ReservationRequest parseRequest(DataSnapshot child) {
        String id = str(child.child("id").getValue(), child.getKey());
        if (id == null) return null;

        String roomId = str(child.child("roomId").getValue(), "lab_a");
        String roomName = str(child.child("roomName").getValue(), "Lab A");
        String subtitle = str(child.child("subtitle").getValue(), "");
        String day = str(child.child("day").getValue(), "Monday");
        String timeSlot = str(child.child("timeSlot").getValue(), "");
        String status = str(child.child("status").getValue(), "Pending");
        String note = str(child.child("note").getValue(), "");
        String instructorName = str(child.child("instructorName").getValue(), "");
        String instructorEmail = str(child.child("instructorEmail").getValue(), "");
        String altRoom = str(child.child("alternativeSuggestedRoomName").getValue(), null);

        ReservationRequest req = new ReservationRequest(
                id, roomId, roomName, subtitle, day, timeSlot, status, note, instructorName, instructorEmail
        );
        req.setAlternativeSuggestedRoomName(altRoom);
        req.setTargetYearLevel((int) lng(child.child("targetYearLevel").getValue(), 0L));

        boolean isMove = bool(child.child("rescheduleRequest").getValue());
        boolean isCancel = bool(child.child("cancellationRequest").getValue());
        String fromRoom = str(child.child("fromRoomName").getValue(), null);
        String fromDay = str(child.child("fromDay").getValue(), null);
        String fromSlot = str(child.child("fromTimeSlot").getValue(), null);
        String classTitle = str(child.child("classTitle").getValue(), null);

        if (isMove) {
            req.setRescheduleDetails(fromRoom, fromDay, fromSlot, classTitle);
        } else if (isCancel) {
            req.setCancellationDetails(fromRoom != null ? fromRoom : roomName,
                    fromDay != null ? fromDay : day,
                    fromSlot != null ? fromSlot : timeSlot,
                    classTitle);
        }
        return req;
    }

    private String str(Object val, String fallback) {
        return val != null ? String.valueOf(val) : fallback;
    }

    private long lng(Object val, long fallback) {
        if (val instanceof Number) return ((Number) val).longValue();
        try {
            return val != null ? Long.parseLong(String.valueOf(val)) : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private boolean bool(Object val) {
        return val instanceof Boolean ? (Boolean) val : Boolean.parseBoolean(String.valueOf(val));
    }
}