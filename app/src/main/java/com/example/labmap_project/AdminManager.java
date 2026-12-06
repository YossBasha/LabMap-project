package com.example.labmap;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.example.labmap.TimetableRepository.InstructorAccount;
import com.example.labmap.model.InstructorInfo;
import com.example.labmap.model.Room;
import com.example.labmap.model.Subject;
import com.example.labmap.model.UserAccount;
import com.example.labmap.repository.LabRepository;
import com.example.labmap.repository.StudentRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntConsumer;

/** Admin-only screens (built in code, no layout files) for managing labs, subjects, instructors and students. */
public final class AdminManager {
    private static final String TAG_BTN = "admin_manage_btn";

    private AdminManager() {}

    // ------------------------------------------------------------------ entry button

    public static void syncManageButton(Activity a, boolean show) {
        ViewGroup content = a.findViewById(android.R.id.content);
        if (content == null) return;
        View old = content.findViewWithTag(TAG_BTN);
        if (old != null) content.removeView(old);
        if (!show) return;

        float d = a.getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#B8F87B"));
        bg.setCornerRadius(Math.round(20 * d));

        TextView b = new TextView(a);
        b.setTag(TAG_BTN);
        b.setText("⚙  Manage data");
        b.setTextColor(Color.parseColor("#111613"));
        b.setTextSize(13f);
        b.setTypeface(null, Typeface.BOLD);
        b.setBackground(bg);
        b.setPadding(Math.round(16 * d), Math.round(10 * d), Math.round(16 * d), Math.round(10 * d));
        b.setElevation(10 * d);
        b.setOnClickListener(v -> showMenu(a));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.START;
        lp.setMargins(Math.round(12 * d), 0, 0, Math.round(86 * d));
        content.addView(b, lp);
    }

    private static void showMenu(Activity a) {
        String[] items = {"Labs & rooms", "Subjects", "Instructors", "Students"};
        new AlertDialog.Builder(a).setTitle("Manage data")
                .setItems(items, (dlg, i) -> {
                    if (i == 0) labs(a);
                    else if (i == 1) subjects(a);
                    else if (i == 2) instructors(a);
                    else students(a);
                })
                .setNegativeButton("Close", null).show();
    }

    // ------------------------------------------------------------------ labs

    private static void labs(Activity a) {
        List<Room> rooms = new ArrayList<>(LabRepository.getInstance().getAllRooms());
        List<String> labels = new ArrayList<>();
        for (Room r : rooms) {
            labels.add(r.getName() + " • Floor " + r.getFloor() + (r.isAvailable() ? "" : " • unavailable"));
        }
        list(a, "Labs & rooms", labels, () -> labForm(a, null), i -> {
            Room r = rooms.get(i);
            editOrDelete(a, r.getName(), () -> labForm(a, r), () -> CloudData.getInstance().deleteRoom(r.getId()));
        });
    }

    private static void labForm(Activity a, Room existing) {
        F[] fields = {
                new F("name", "Name (e.g. Lab 9)", F.TEXT),
                new F("floor", "Floor (0 = ground)", F.NUMBER),
                new F("subtitle", "Details (e.g. 30 Workstations • General CS)", F.TEXT),
                new F("available", "Available for use", F.CHECK)
        };
        Map<String, String> init = new HashMap<>();
        if (existing != null) {
            init.put("name", existing.getName());
            init.put("floor", String.valueOf(existing.getFloor()));
            init.put("subtitle", existing.getSubtitle());
            init.put("available", String.valueOf(existing.isAvailable()));
        } else {
            init.put("available", "true");
        }
        form(a, existing == null ? "Add lab / room" : "Edit " + existing.getName(), fields, init, v -> {
            String name = v.get("name").trim();
            if (name.isEmpty()) return "Name is required";
            int floor;
            try { floor = Integer.parseInt(v.get("floor").trim()); } catch (NumberFormatException e) { return "Floor must be a number"; }
            String id = existing != null ? existing.getId() : name.toLowerCase(Locale.ROOT).replace(" ", "_").replaceAll("[.$#\\[\\]/]", "_");
            if (existing == null) {
                for (Room r : LabRepository.getInstance().getAllRooms()) {
                    if (r.getId().equals(id) || r.getName().equalsIgnoreCase(name)) return "A room with this name already exists";
                }
            }
            CloudData.getInstance().putRoom(id, name, floor, v.get("subtitle").trim(), "true".equals(v.get("available")));
            return null;
        });
    }

    // ------------------------------------------------------------------ instructors

    private static void instructors(Activity a) {
        List<InstructorAccount> accs = new ArrayList<>();
        for (InstructorAccount x : TimetableRepository.getInstance().getAllAccounts()) {
            if (!"admin".equalsIgnoreCase(x.role)) accs.add(x);
        }
        List<String> labels = new ArrayList<>();
        for (InstructorAccount x : accs) labels.add(x.name + " • " + x.email + " • " + x.role);
        list(a, "Instructors", labels, () -> instructorForm(a, null), i -> {
            InstructorAccount x = accs.get(i);
            editOrDelete(a, x.name, () -> instructorForm(a, x), () -> CloudData.getInstance().deleteInstructor(x.email));
        });
    }

    private static void instructorForm(Activity a, InstructorAccount existing) {
        F[] fields = {
                new F("name", "Full name", F.TEXT),
                new F("email", existing == null ? "Email (they sign in with this)" : "Email (can't be changed)", F.TEXT),
                new F("role", "Role (Professor / Teaching Assistant)", F.TEXT)
        };
        Map<String, String> init = new HashMap<>();
        if (existing != null) {
            init.put("name", existing.name);
            init.put("email", existing.email);
            init.put("role", existing.role);
        } else {
            init.put("role", "Teaching Assistant");
        }
        form(a, existing == null ? "Add instructor" : "Edit instructor", fields, init, v -> {
            String name = v.get("name").trim();
            String email = existing != null ? existing.email : v.get("email").trim().toLowerCase(Locale.ROOT);
            String role = v.get("role").trim();
            if (name.isEmpty()) return "Name is required";
            if (!email.contains("@")) return "Enter a valid email";
            if (role.isEmpty()) role = "Teaching Assistant";
            if (existing == null) {
                for (InstructorAccount x : TimetableRepository.getInstance().getAllAccounts()) {
                    if (x.email.equalsIgnoreCase(email)) return "An instructor with this email already exists";
                }
            }
            CloudData.getInstance().saveInstructor(existing != null ? existing.id : null, name, email, role);
            return null;
        });
    }

    // ------------------------------------------------------------------ students

    private static void students(Activity a) {
        Toast.makeText(a, "Loading students…", Toast.LENGTH_SHORT).show();
        CloudData.getInstance().loadStudents(students -> {
            List<String> labels = new ArrayList<>();
            for (UserAccount s : students) {
                labels.add(s.getFullName() + " • Year " + s.getYearLevel() + " • " + s.getFormattedSection()
                        + (s.getStudentId().isEmpty() ? "" : " • " + s.getStudentId()) + "\n" + s.getEmail());
            }
            list(a, "Students (" + students.size() + ")", labels, () -> studentForm(a, null), i -> {
                UserAccount s = students.get(i);
                editOrDelete(a, s.getFullName(), () -> studentForm(a, s), () -> CloudData.getInstance().deleteUser(s.getEmail()));
            });
        });
    }

    private static void studentForm(Activity a, UserAccount existing) {
        F[] fields = {
                new F("name", "Full name", F.TEXT),
                new F("email", existing == null ? "Email (they sign in with this)" : "Email (can't be changed)", F.TEXT),
                new F("year", "Year level (1-4)", F.NUMBER),
                new F("dept", "Department (CS / IT / IS / Bio)", F.TEXT),
                new F("section", "Section (e.g. Sec3)", F.TEXT),
                new F("sid", "Student ID", F.TEXT)
        };
        Map<String, String> init = new HashMap<>();
        if (existing != null) {
            init.put("name", existing.getFullName());
            init.put("email", existing.getEmail());
            init.put("year", String.valueOf(existing.getYearLevel()));
            init.put("dept", existing.getDepartment());
            init.put("section", existing.getSection());
            init.put("sid", existing.getStudentId());
        }
        form(a, existing == null ? "Add student" : "Edit student", fields, init, v -> {
            String name = v.get("name").trim();
            String email = existing != null ? existing.getEmail() : v.get("email").trim().toLowerCase(Locale.ROOT);
            if (name.isEmpty()) return "Name is required";
            if (!email.contains("@")) return "Enter a valid email";
            int year;
            try { year = Integer.parseInt(v.get("year").trim()); } catch (NumberFormatException e) { return "Year must be 1-4"; }
            if (year < 1 || year > 4) return "Year must be 1-4";
            CloudData.getInstance().saveStudent(email, name, year, v.get("dept").trim(), v.get("section").trim(), v.get("sid").trim());
            return null;
        });
    }

    // ------------------------------------------------------------------ subjects

    private static void subjects(Activity a) {
        List<Subject> subs = new ArrayList<>();
        for (int y = 1; y <= 4; y++) subs.addAll(StudentRepository.getInstance().getSubjectsForYear(y));
        List<String> labels = new ArrayList<>();
        for (Subject s : subs) labels.add(s.getCode() + " • " + s.getName() + " (Year " + s.getYearLevel() + ")");
        list(a, "Subjects", labels, () -> subjectForm(a, null), i -> {
            Subject s = subs.get(i);
            editOrDelete(a, s.getCode(), () -> subjectForm(a, s), () -> CloudData.getInstance().deleteSubject(s.getId()));
        });
    }

    private static void subjectForm(Activity a, Subject existing) {
        F[] fields = {
                new F("code", "Code (e.g. CS301)", F.TEXT),
                new F("name", "Name", F.TEXT),
                new F("year", "Year level (1-4)", F.NUMBER),
                new F("badge", "Short badge (e.g. SE)", F.TEXT),
                new F("hall", "Lecture hall", F.TEXT),
                new F("desc", "Description", F.MULTI),
                new F("insts", "Instructors, one per line:\nname; email; sections; lab; office hours", F.MULTI)
        };
        Map<String, String> init = new HashMap<>();
        if (existing != null) {
            init.put("code", existing.getCode());
            init.put("name", existing.getName());
            init.put("year", String.valueOf(existing.getYearLevel()));
            init.put("badge", existing.getBadgeText());
            init.put("hall", existing.getLectureHall());
            init.put("desc", existing.getDescription());
            StringBuilder sb = new StringBuilder();
            for (InstructorInfo i : existing.getInstructors()) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(i.getName()).append("; ").append(i.getEmail()).append("; ").append(i.getSections())
                        .append("; ").append(i.getAssignedLab()).append("; ").append(i.getOfficeHours());
            }
            init.put("insts", sb.toString());
        }
        form(a, existing == null ? "Add subject" : "Edit subject", fields, init, v -> {
            String code = v.get("code").trim();
            String name = v.get("name").trim();
            if (code.isEmpty() || name.isEmpty()) return "Code and name are required";
            int year;
            try { year = Integer.parseInt(v.get("year").trim()); } catch (NumberFormatException e) { return "Year must be 1-4"; }
            if (year < 1 || year > 4) return "Year must be 1-4";

            List<InstructorInfo> insts = new ArrayList<>();
            String[] lines = v.get("insts").split("\\n");
            for (int i = 0; i < lines.length; i++) {
                if (lines[i].trim().isEmpty()) continue;
                String[] p = lines[i].split(";", -1);
                if (p.length < 2 || p[0].trim().isEmpty() || !p[1].contains("@")) {
                    return "Instructor line " + (i + 1) + ": need at least  name; email";
                }
                insts.add(new InstructorInfo(p[0].trim(), p[1].trim().toLowerCase(Locale.ROOT),
                        p.length > 2 ? p[2].trim() : "", p.length > 3 ? p[3].trim() : "", p.length > 4 ? p[4].trim() : ""));
            }
            String id = existing != null ? existing.getId() : CloudData.slug(code);
            if (existing == null) {
                for (int y = 1; y <= 4; y++) {
                    for (Subject s : StudentRepository.getInstance().getSubjectsForYear(y)) {
                        if (s.getId().equals(id)) return "A subject with this code already exists";
                    }
                }
            }
            CloudData.getInstance().putSubject(id, code, name, year, v.get("badge").trim(),
                    v.get("hall").trim(), v.get("desc").trim(), insts);
            return null;
        });
    }

    // ------------------------------------------------------------------ UI helpers

    private static final class F {
        static final int TEXT = 0, NUMBER = 1, MULTI = 2, CHECK = 3;
        final String key, label;
        final int type;

        F(String key, String label, int type) { this.key = key; this.label = label; this.type = type; }
    }

    private interface Saver {
        /** Returns an error message to show (dialog stays open) or null when saved. */
        String save(Map<String, String> values);
    }

    private static void form(Activity a, String title, F[] fields, Map<String, String> init, Saver saver) {
        float d = a.getResources().getDisplayMetrics().density;
        int pad = Math.round(20 * d);
        ScrollView sv = new ScrollView(a);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(pad, Math.round(8 * d), pad, 0);
        sv.addView(col);

        Map<String, View> views = new LinkedHashMap<>();
        for (F f : fields) {
            String initial = init.get(f.key) != null ? init.get(f.key) : "";
            if (f.type == F.CHECK) {
                CheckBox cb = new CheckBox(a);
                cb.setText(f.label);
                cb.setChecked("true".equals(initial));
                col.addView(cb);
                views.put(f.key, cb);
                continue;
            }
            TextView label = new TextView(a);
            label.setText(f.label);
            label.setTextSize(12f);
            label.setPadding(0, Math.round(10 * d), 0, 0);
            col.addView(label);
            EditText et = new EditText(a);
            et.setText(initial);
            if (f.type == F.NUMBER) {
                et.setInputType(InputType.TYPE_CLASS_NUMBER);
            } else if (f.type == F.MULTI) {
                et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
                et.setMinLines(3);
                et.setGravity(Gravity.TOP);
            } else {
                et.setInputType(InputType.TYPE_CLASS_TEXT);
                et.setSingleLine(true);
            }
            col.addView(et);
            views.put(f.key, et);
        }

        AlertDialog dlg = new AlertDialog.Builder(a).setTitle(title).setView(sv)
                .setPositiveButton("Save", null).setNegativeButton("Cancel", null).create();
        dlg.setOnShowListener(x -> dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(btn -> {
            Map<String, String> vals = new HashMap<>();
            for (Map.Entry<String, View> e : views.entrySet()) {
                View v = e.getValue();
                if (v instanceof CheckBox) vals.put(e.getKey(), String.valueOf(((CheckBox) v).isChecked()));
                else vals.put(e.getKey(), ((EditText) v).getText().toString());
            }
            String err = saver.save(vals);
            if (err != null) {
                Toast.makeText(a, err, Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(a, "Saved", Toast.LENGTH_SHORT).show();
                dlg.dismiss();
            }
        }));
        dlg.show();
    }

    private static void list(Activity a, String title, List<String> labels, Runnable onAdd, IntConsumer onPick) {
        String[] arr = labels.isEmpty() ? new String[]{"(nothing here yet)"} : labels.toArray(new String[0]);
        new AlertDialog.Builder(a).setTitle(title)
                .setItems(arr, (dlg, i) -> { if (!labels.isEmpty()) onPick.accept(i); })
                .setPositiveButton("＋ Add", (dlg, i) -> onAdd.run())
                .setNegativeButton("Close", null).show();
    }

    private static void editOrDelete(Activity a, String title, Runnable edit, Runnable delete) {
        new AlertDialog.Builder(a).setTitle(title)
                .setItems(new String[]{"Edit", "Delete"}, (dlg, i) -> {
                    if (i == 0) {
                        edit.run();
                    } else {
                        new AlertDialog.Builder(a).setTitle("Delete " + title + "?")
                                .setMessage("This updates every device straight away.")
                                .setPositiveButton("Delete", (d2, w) -> {
                                    delete.run();
                                    Toast.makeText(a, "Deleted", Toast.LENGTH_SHORT).show();
                                })
                                .setNegativeButton("Cancel", null).show();
                    }
                })
                .setNegativeButton("Cancel", null).show();
    }
}
