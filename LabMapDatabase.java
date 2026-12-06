package com.example.labmap.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.example.labmap.TimetableRepository.TimetableSeed;
import com.example.labmap.model.InstructorInfo;
import com.example.labmap.model.Subject;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * SQLite store for the reference data (rooms, instructors, baseline timetable, subjects).
 * First launch fills it from assets/labmap_seed.json. Bump DB_VERSION (and the JSON) to ship new data.
 */
public class LabMapDatabase extends SQLiteOpenHelper {
    private static final String DB_NAME = "labmap_data.db";
    private static final int DB_VERSION = 1;

    private static LabMapDatabase instance;

    public static class RoomRow {
        public final String id, name, subtitle;
        public final int floor;
        public final boolean available;

        RoomRow(String id, String name, int floor, String subtitle, boolean available) {
            this.id = id; this.name = name; this.floor = floor; this.subtitle = subtitle; this.available = available;
        }
    }

    public static class AccountRow {
        public final String id, email, name, role;

        AccountRow(String id, String email, String name, String role) {
            this.id = id; this.email = email; this.name = name; this.role = role;
        }
    }

    public static synchronized LabMapDatabase init(Context context) {
        if (instance == null) {
            instance = new LabMapDatabase(context.getApplicationContext());
        }
        return instance;
    }

    public static synchronized LabMapDatabase get() {
        if (instance == null) {
            throw new IllegalStateException("LabMapDatabase not initialised: register LabMapApp in the manifest.");
        }
        return instance;
    }

    private final Context appContext;

    private LabMapDatabase(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
        this.appContext = context;
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE rooms (id TEXT PRIMARY KEY, name TEXT NOT NULL UNIQUE, floor INTEGER NOT NULL,"
                + " subtitle TEXT NOT NULL DEFAULT '', available INTEGER NOT NULL DEFAULT 1, sort_order INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE instructor_accounts (id TEXT PRIMARY KEY, email TEXT NOT NULL UNIQUE,"
                + " name TEXT NOT NULL, role TEXT NOT NULL, sort_order INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE timetable_seeds (_id INTEGER PRIMARY KEY AUTOINCREMENT, track TEXT NOT NULL,"
                + " day INTEGER NOT NULL, slot INTEGER NOT NULL, room TEXT NOT NULL, course TEXT NOT NULL,"
                + " session_type TEXT NOT NULL, instructor_name TEXT NOT NULL, instructor_email TEXT NOT NULL)");
        db.execSQL("CREATE INDEX idx_seed_room ON timetable_seeds(room, day, slot)");
        db.execSQL("CREATE INDEX idx_seed_instructor ON timetable_seeds(instructor_email)");
        db.execSQL("CREATE TABLE subjects (id TEXT PRIMARY KEY, code TEXT NOT NULL, name TEXT NOT NULL,"
                + " year_level INTEGER NOT NULL, badge TEXT NOT NULL, lecture_hall TEXT NOT NULL,"
                + " description TEXT NOT NULL, sort_order INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE subject_instructors (_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + " subject_id TEXT NOT NULL REFERENCES subjects(id) ON DELETE CASCADE,"
                + " name TEXT NOT NULL, email TEXT NOT NULL, sections TEXT NOT NULL,"
                + " assigned_lab TEXT NOT NULL, office_hours TEXT NOT NULL)");
        db.execSQL("CREATE INDEX idx_subject_year ON subjects(year_level)");
        seed(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Reference data only (runtime requests live in Firebase), so re-seeding is safe.
        db.execSQL("DROP TABLE IF EXISTS subject_instructors");
        db.execSQL("DROP TABLE IF EXISTS subjects");
        db.execSQL("DROP TABLE IF EXISTS timetable_seeds");
        db.execSQL("DROP TABLE IF EXISTS instructor_accounts");
        db.execSQL("DROP TABLE IF EXISTS rooms");
        onCreate(db);
    }

    private void seed(SQLiteDatabase db) {
        try {
            JSONObject root = SeedLoader.load(appContext);

            JSONArray rooms = root.getJSONArray("rooms");
            for (int i = 0; i < rooms.length(); i++) {
                JSONObject o = rooms.getJSONObject(i);
                ContentValues v = new ContentValues();
                v.put("id", o.getString("id"));
                v.put("name", o.getString("name"));
                v.put("floor", o.getInt("floor"));
                v.put("subtitle", o.optString("subtitle", ""));
                v.put("available", o.optBoolean("available", true) ? 1 : 0);
                v.put("sort_order", i);
                db.insertOrThrow("rooms", null, v);
            }

            JSONArray accs = root.getJSONArray("instructorAccounts");
            for (int i = 0; i < accs.length(); i++) {
                JSONObject o = accs.getJSONObject(i);
                ContentValues v = new ContentValues();
                v.put("id", o.getString("id"));
                v.put("email", o.getString("email").trim().toLowerCase(java.util.Locale.ROOT));
                v.put("name", o.getString("name"));
                v.put("role", o.getString("role"));
                v.put("sort_order", i);
                db.insertOrThrow("instructor_accounts", null, v);
            }

            JSONArray tt = root.getJSONArray("timetable");
            for (int i = 0; i < tt.length(); i++) {
                JSONObject o = tt.getJSONObject(i);
                ContentValues v = new ContentValues();
                v.put("track", o.getString("track"));
                v.put("day", o.getInt("day"));
                v.put("slot", o.getInt("slot"));
                v.put("room", o.getString("room"));
                v.put("course", o.getString("course"));
                v.put("session_type", o.getString("sessionType"));
                v.put("instructor_name", o.getString("instructorName"));
                v.put("instructor_email", o.getString("instructorEmail"));
                db.insertOrThrow("timetable_seeds", null, v);
            }

            JSONArray subs = root.getJSONArray("subjects");
            for (int i = 0; i < subs.length(); i++) {
                JSONObject o = subs.getJSONObject(i);
                ContentValues v = new ContentValues();
                v.put("id", o.getString("id"));
                v.put("code", o.getString("code"));
                v.put("name", o.getString("name"));
                v.put("year_level", o.getInt("yearLevel"));
                v.put("badge", o.getString("badge"));
                v.put("lecture_hall", o.getString("lectureHall"));
                v.put("description", o.getString("description"));
                v.put("sort_order", i);
                db.insertOrThrow("subjects", null, v);

                JSONArray insts = o.getJSONArray("instructors");
                for (int j = 0; j < insts.length(); j++) {
                    JSONObject io = insts.getJSONObject(j);
                    ContentValues iv = new ContentValues();
                    iv.put("subject_id", o.getString("id"));
                    iv.put("name", io.getString("name"));
                    iv.put("email", io.getString("email"));
                    iv.put("sections", io.getString("sections"));
                    iv.put("assigned_lab", io.getString("assignedLab"));
                    iv.put("office_hours", io.getString("officeHours"));
                    db.insertOrThrow("subject_instructors", null, iv);
                }
            }
        } catch (JSONException e) {
            throw new IllegalStateException("Invalid " + SeedLoader.ASSET_NAME, e);
        }
    }

    public List<RoomRow> loadRooms() {
        List<RoomRow> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("rooms", null, null, null, null, null, "sort_order")) {
            while (c.moveToNext()) {
                out.add(new RoomRow(
                        c.getString(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("name")),
                        c.getInt(c.getColumnIndexOrThrow("floor")),
                        c.getString(c.getColumnIndexOrThrow("subtitle")),
                        c.getInt(c.getColumnIndexOrThrow("available")) == 1));
            }
        }
        return out;
    }

    public List<AccountRow> loadInstructorAccounts() {
        List<AccountRow> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("instructor_accounts", null, null, null, null, null, "sort_order")) {
            while (c.moveToNext()) {
                out.add(new AccountRow(
                        c.getString(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("email")),
                        c.getString(c.getColumnIndexOrThrow("name")),
                        c.getString(c.getColumnIndexOrThrow("role"))));
            }
        }
        return out;
    }

    public List<TimetableSeed> loadBaselineTimetable() {
        List<TimetableSeed> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("timetable_seeds", null, null, null, null, null, "_id")) {
            while (c.moveToNext()) {
                out.add(new TimetableSeed(
                        c.getString(c.getColumnIndexOrThrow("track")),
                        c.getInt(c.getColumnIndexOrThrow("day")),
                        c.getInt(c.getColumnIndexOrThrow("slot")),
                        c.getString(c.getColumnIndexOrThrow("room")),
                        c.getString(c.getColumnIndexOrThrow("course")),
                        c.getString(c.getColumnIndexOrThrow("session_type")),
                        c.getString(c.getColumnIndexOrThrow("instructor_name")),
                        c.getString(c.getColumnIndexOrThrow("instructor_email"))));
            }
        }
        return out;
    }

    public List<Subject> loadSubjects() {
        SQLiteDatabase db = getReadableDatabase();
        List<Subject> out = new ArrayList<>();
        try (Cursor c = db.query("subjects", null, null, null, null, null, "sort_order")) {
            while (c.moveToNext()) {
                String id = c.getString(c.getColumnIndexOrThrow("id"));
                List<InstructorInfo> insts = new ArrayList<>();
                try (Cursor ic = db.query("subject_instructors", null, "subject_id = ?", new String[]{id},
                        null, null, "_id")) {
                    while (ic.moveToNext()) {
                        insts.add(new InstructorInfo(
                                ic.getString(ic.getColumnIndexOrThrow("name")),
                                ic.getString(ic.getColumnIndexOrThrow("email")),
                                ic.getString(ic.getColumnIndexOrThrow("sections")),
                                ic.getString(ic.getColumnIndexOrThrow("assigned_lab")),
                                ic.getString(ic.getColumnIndexOrThrow("office_hours"))));
                    }
                }
                out.add(new Subject(
                        id,
                        c.getString(c.getColumnIndexOrThrow("code")),
                        c.getString(c.getColumnIndexOrThrow("name")),
                        c.getInt(c.getColumnIndexOrThrow("year_level")),
                        c.getString(c.getColumnIndexOrThrow("badge")),
                        c.getString(c.getColumnIndexOrThrow("lecture_hall")),
                        c.getString(c.getColumnIndexOrThrow("description")),
                        insts));
            }
        }
        return out;
    }
}
