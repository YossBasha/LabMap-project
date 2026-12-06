package com.example.labmap;

import android.content.Context;

import androidx.annotation.NonNull;

import com.example.labmap.TimetableRepository.InstructorAccount;
import com.example.labmap.TimetableRepository.TimetableSeed;
import com.example.labmap.data.SeedLoader;
import com.example.labmap.model.InstructorInfo;
import com.example.labmap.model.Subject;
import com.example.labmap.model.UserAccount;
import com.example.labmap.repository.LabRepository;
import com.example.labmap.repository.StudentRepository;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Realtime data hub. Listens to rooms, timetable, instructors and subjects in Firebase,
 * pushes them into the repositories, and offers write methods used by the admin screens.
 */
public class CloudData {
    private static CloudData instance;

    public static synchronized CloudData getInstance() {
        if (instance == null) instance = new CloudData();
        return instance;
    }

    private final DatabaseReference root = FirebaseSyncManager.getInstance().getRoot();
    private final Map<String, ValueEventListener> listeners = new HashMap<>();
    private Runnable onChanged;

    private CloudData() {}

    public void setOnChanged(Runnable r) { this.onChanged = r; }

    private void changed() { if (onChanged != null) onChanged.run(); }

    public static String emailKey(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT).replace('.', ',');
    }

    /** Safe Firebase key / room id: lower-case, spaces to underscores, no forbidden characters. */
    public static String slug(String s) {
        String t = s == null ? "" : s.trim().toLowerCase(Locale.ROOT).replace(" ", "_");
        return t.replaceAll("[.$#\\[\\]/]", "_");
    }

    // ------------------------------------------------------------------ listeners

    public synchronized void start() {
        stop();
        attach("rooms", snap -> {
            List<LabRepository.RoomRow> rows = new ArrayList<>();
            for (DataSnapshot c : snap.getChildren()) {
                String name = str(c.child("name").getValue(), null);
                if (name == null) continue;
                Object av = c.child("available").getValue();
                rows.add(new LabRepository.RoomRow(
                        c.getKey(), name,
                        (int) lng(c.child("floor").getValue(), 0),
                        str(c.child("subtitle").getValue(), ""),
                        av == null || bool(av)));
            }
            rows.sort((a, b) -> a.floor != b.floor ? Integer.compare(a.floor, b.floor) : a.name.compareToIgnoreCase(b.name));
            LabRepository.getInstance().setRoomsFromRemote(rows);
        });

        attach("instructors", snap -> {
            List<InstructorAccount> list = new ArrayList<>();
            for (DataSnapshot c : snap.getChildren()) {
                String email = str(c.child("email").getValue(), null);
                if (email == null) continue;
                list.add(new InstructorAccount(
                        str(c.child("id").getValue(), c.getKey()), email,
                        str(c.child("name").getValue(), email),
                        str(c.child("role").getValue(), "Instructor")));
            }
            TimetableRepository.getInstance().setAccountsFromRemote(list);
        });

        attach("timetable", snap -> {
            List<TimetableSeed> list = new ArrayList<>();
            for (DataSnapshot c : snap.getChildren()) {
                String room = str(c.child("room").getValue(), null);
                if (room == null) continue;
                TimetableSeed s = new TimetableSeed(
                        str(c.child("track").getValue(), "CS"),
                        (int) lng(c.child("day").getValue(), 0),
                        (int) lng(c.child("slot").getValue(), 0),
                        room,
                        str(c.child("course").getValue(), ""),
                        str(c.child("sessionType").getValue(), ""),
                        str(c.child("instructorName").getValue(), ""),
                        str(c.child("instructorEmail").getValue(), ""));
                s.key = c.getKey();
                list.add(s);
            }
            TimetableRepository.getInstance().setSeedsFromRemote(list);
        });

        attach("subjects", snap -> {
            List<Subject> list = new ArrayList<>();
            for (DataSnapshot c : snap.getChildren()) {
                List<InstructorInfo> insts = new ArrayList<>();
                for (DataSnapshot i : c.child("instructors").getChildren()) {
                    insts.add(new InstructorInfo(
                            str(i.child("name").getValue(), ""),
                            str(i.child("email").getValue(), ""),
                            str(i.child("sections").getValue(), ""),
                            str(i.child("assignedLab").getValue(), ""),
                            str(i.child("officeHours").getValue(), "")));
                }
                list.add(new Subject(
                        c.getKey(),
                        str(c.child("code").getValue(), ""),
                        str(c.child("name").getValue(), c.getKey()),
                        (int) lng(c.child("yearLevel").getValue(), 1),
                        str(c.child("badge").getValue(), ""),
                        str(c.child("lectureHall").getValue(), ""),
                        str(c.child("description").getValue(), ""),
                        insts));
            }
            StudentRepository.getInstance().setSubjectsFromRemote(list);
        });
    }

    public synchronized void stop() {
        for (Map.Entry<String, ValueEventListener> e : listeners.entrySet()) {
            root.child(e.getKey()).removeEventListener(e.getValue());
        }
        listeners.clear();
    }

    private void attach(String path, Consumer<DataSnapshot> handler) {
        ValueEventListener l = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                handler.accept(snapshot);
                changed();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                android.util.Log.w("CloudData", path + " listener cancelled: " + error.getMessage());
            }
        };
        listeners.put(path, l);
        root.child(path).addValueEventListener(l);
    }

    // ------------------------------------------------------------------ timetable writes

    public String newSeedKey() { return root.child("timetable").push().getKey(); }

    public void putSeed(TimetableSeed s) {
        if (s == null) return;
        if (s.key == null) s.key = newSeedKey();
        Map<String, Object> m = new HashMap<>();
        m.put("track", s.track);
        m.put("day", s.day);
        m.put("slot", s.slot);
        m.put("room", s.room);
        m.put("course", s.course);
        m.put("sessionType", s.sessionType);
        m.put("instructorName", s.instructorName);
        m.put("instructorEmail", s.instructorEmail);
        root.child("timetable").child(s.key).setValue(m);
    }

    public void removeSeed(String key) {
        if (key != null && !key.isEmpty()) root.child("timetable").child(key).removeValue();
    }

    // ------------------------------------------------------------------ admin writes

    public void putRoom(String id, String name, int floor, String subtitle, boolean available) {
        root.child("rooms").child(id).setValue(roomMap(name, floor, subtitle, available));
    }

    public void setRoomAvailable(String id, boolean available) {
        if (id != null) root.child("rooms").child(id).child("available").setValue(available);
    }

    public void deleteRoom(String id) {
        if (id != null) root.child("rooms").child(id).removeValue();
    }

    public void saveInstructor(String id, String name, String email, String role) {
        String k = emailKey(email);
        Map<String, Object> updates = new HashMap<>();
        updates.put("instructors/" + k, instructorMap(id != null ? id : k, email, name, role));
        Map<String, Object> user = new HashMap<>();
        user.put("role", "instructor");
        user.put("fullName", name);
        user.put("email", email.trim().toLowerCase(Locale.ROOT));
        updates.put("users/" + k, user);
        root.updateChildren(updates);
    }

    public void deleteInstructor(String email) {
        String k = emailKey(email);
        Map<String, Object> updates = new HashMap<>();
        updates.put("instructors/" + k, null);
        updates.put("users/" + k, null);
        root.updateChildren(updates);
    }

    public void saveStudent(String email, String fullName, int year, String dept, String section, String studentId) {
        Map<String, Object> user = new HashMap<>();
        user.put("role", "student");
        user.put("fullName", fullName);
        user.put("email", email.trim().toLowerCase(Locale.ROOT));
        user.put("yearLevel", year);
        user.put("department", dept);
        user.put("section", section);
        user.put("studentId", studentId);
        root.child("users").child(emailKey(email)).setValue(user);
    }

    public void deleteUser(String email) {
        root.child("users").child(emailKey(email)).removeValue();
    }

    public void putSubject(String id, String code, String name, int year, String badge,
                           String hall, String description, List<InstructorInfo> instructors) {
        Map<String, Object> m = new HashMap<>();
        m.put("code", code);
        m.put("name", name);
        m.put("yearLevel", year);
        m.put("badge", badge);
        m.put("lectureHall", hall);
        m.put("description", description);
        Map<String, Object> insts = new LinkedHashMap<>();
        for (int i = 0; i < instructors.size(); i++) {
            InstructorInfo ii = instructors.get(i);
            Map<String, Object> im = new HashMap<>();
            im.put("name", ii.getName());
            im.put("email", ii.getEmail());
            im.put("sections", ii.getSections());
            im.put("assignedLab", ii.getAssignedLab());
            im.put("officeHours", ii.getOfficeHours());
            insts.put(String.format(Locale.US, "i%02d", i), im);
        }
        m.put("instructors", insts);
        root.child("subjects").child(id).setValue(m);
    }

    public void deleteSubject(String id) {
        if (id != null) root.child("subjects").child(id).removeValue();
    }

    /** One-shot read of every student profile (admin only). */
    public void loadStudents(Consumer<List<UserAccount>> callback) {
        root.child("users").addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<UserAccount> out = new ArrayList<>();
                for (DataSnapshot c : snapshot.getChildren()) {
                    if (!"student".equalsIgnoreCase(str(c.child("role").getValue(), ""))) continue;
                    out.add(new UserAccount(0,
                            str(c.child("email").getValue(), c.getKey().replace(',', '.')), "",
                            str(c.child("fullName").getValue(), ""), "student",
                            (int) lng(c.child("yearLevel").getValue(), 0),
                            str(c.child("department").getValue(), ""),
                            str(c.child("section").getValue(), ""),
                            str(c.child("studentId").getValue(), "")));
                }
                out.sort((a, b) -> a.getFullName().compareToIgnoreCase(b.getFullName()));
                callback.accept(out);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.accept(new ArrayList<>());
            }
        });
    }

    // ------------------------------------------------------------------ bundled starter data

    /** Admin first run: if the database has never been filled, upload the bundled starter data. */
    public void seedIfEmpty(Context ctx) {
        final Context app = ctx.getApplicationContext();
        root.child("meta").child("seeded").addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) overwriteFromBundle(app);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    /** Replaces rooms, instructors, timetable and subjects with the bundled starter data. */
    public void overwriteFromBundle(Context ctx) {
        try {
            JSONObject j = SeedLoader.load(ctx.getApplicationContext());
            Map<String, Object> updates = new HashMap<>();

            Map<String, Object> rooms = new LinkedHashMap<>();
            JSONArray ra = j.getJSONArray("rooms");
            for (int i = 0; i < ra.length(); i++) {
                JSONObject o = ra.getJSONObject(i);
                rooms.put(o.getString("id"), roomMap(o.getString("name"), o.getInt("floor"),
                        o.optString("subtitle", ""), o.optBoolean("available", true)));
            }
            updates.put("rooms", rooms);

            Map<String, Object> instructors = new LinkedHashMap<>();
            JSONArray ia = j.getJSONArray("instructorAccounts");
            for (int i = 0; i < ia.length(); i++) {
                JSONObject o = ia.getJSONObject(i);
                instructors.put(emailKey(o.getString("email")),
                        instructorMap(o.getString("id"), o.getString("email"), o.getString("name"), o.getString("role")));
            }
            updates.put("instructors", instructors);

            Map<String, Object> timetable = new LinkedHashMap<>();
            JSONArray ta = j.getJSONArray("timetable");
            for (int i = 0; i < ta.length(); i++) {
                JSONObject o = ta.getJSONObject(i);
                Map<String, Object> m = new HashMap<>();
                m.put("track", o.getString("track"));
                m.put("day", o.getInt("day"));
                m.put("slot", o.getInt("slot"));
                m.put("room", o.getString("room"));
                m.put("course", o.getString("course"));
                m.put("sessionType", o.getString("sessionType"));
                m.put("instructorName", o.getString("instructorName"));
                m.put("instructorEmail", o.getString("instructorEmail"));
                timetable.put(String.format(Locale.US, "t%03d", i), m);
            }
            updates.put("timetable", timetable);

            Map<String, Object> subjects = new LinkedHashMap<>();
            JSONArray sa = j.getJSONArray("subjects");
            for (int i = 0; i < sa.length(); i++) {
                JSONObject o = sa.getJSONObject(i);
                Map<String, Object> m = new HashMap<>();
                m.put("code", o.getString("code"));
                m.put("name", o.getString("name"));
                m.put("yearLevel", o.getInt("yearLevel"));
                m.put("badge", o.getString("badge"));
                m.put("lectureHall", o.getString("lectureHall"));
                m.put("description", o.getString("description"));
                Map<String, Object> insts = new LinkedHashMap<>();
                JSONArray in = o.getJSONArray("instructors");
                for (int k = 0; k < in.length(); k++) {
                    JSONObject io = in.getJSONObject(k);
                    Map<String, Object> im = new HashMap<>();
                    im.put("name", io.getString("name"));
                    im.put("email", io.getString("email"));
                    im.put("sections", io.getString("sections"));
                    im.put("assignedLab", io.getString("assignedLab"));
                    im.put("officeHours", io.getString("officeHours"));
                    insts.put(String.format(Locale.US, "i%02d", k), im);
                }
                m.put("instructors", insts);
                subjects.put(o.getString("id"), m);
            }
            updates.put("subjects", subjects);
            updates.put("meta/seeded", true);

            root.updateChildren(updates);
        } catch (JSONException e) {
            android.util.Log.e("CloudData", "Bad seed file", e);
        }
    }

    // ------------------------------------------------------------------ helpers

    private static Map<String, Object> roomMap(String name, int floor, String subtitle, boolean available) {
        Map<String, Object> m = new HashMap<>();
        m.put("name", name);
        m.put("floor", floor);
        m.put("subtitle", subtitle);
        m.put("available", available);
        return m;
    }

    private static Map<String, Object> instructorMap(String id, String email, String name, String role) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", id);
        m.put("email", email.trim().toLowerCase(Locale.ROOT));
        m.put("name", name);
        m.put("role", role);
        return m;
    }

    private static String str(Object v, String fallback) { return v != null ? String.valueOf(v) : fallback; }

    private static long lng(Object v, long fallback) {
        if (v instanceof Number) return ((Number) v).longValue();
        try { return v != null ? Long.parseLong(String.valueOf(v)) : fallback; }
        catch (NumberFormatException e) { return fallback; }
    }

    private static boolean bool(Object v) {
        return v instanceof Boolean ? (Boolean) v : Boolean.parseBoolean(String.valueOf(v));
    }
}
