package com.example.labmap.utils;

import android.content.Context;
import android.content.SharedPreferences;

public class UserManager {
    public static final String ROLE_STUDENT = "STUDENT";
    public static final String ROLE_INSTRUCTOR = "INSTRUCTOR";
    public static final String ROLE_ADMIN = "ADMIN";

    private static final String PREF_NAME = "labmap_prefs";
    private static final String KEY_LOGGED_IN = "is_logged_in";
    private static final String KEY_ROLE = "user_role";
    private static final String KEY_EMAIL = "user_email";
    private static final String KEY_NAME = "user_name";
    private static final String KEY_YEAR_LEVEL = "student_year_level";
    private static final String KEY_STUDENT_ID = "student_id";
    private static final String KEY_NOTIFICATIONS = "notifications_enabled";
    private static final String KEY_REMINDER_LEAD = "reminder_lead_time";

    private static SharedPreferences getPrefs(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isLoggedIn(Context context) {
        return getPrefs(context).getBoolean(KEY_LOGGED_IN, false);
    }

    public static void loginInstructor(Context context, String email) {
        String name = extractNameFromEmail(email, "Instructor");
        getPrefs(context).edit()
                .putBoolean(KEY_LOGGED_IN, true)
                .putString(KEY_ROLE, ROLE_INSTRUCTOR)
                .putString(KEY_EMAIL, email)
                .putString(KEY_NAME, name)
                .apply();
    }

    public static void loginInstructor(Context context, String email, String fullName) {
        String name = (fullName != null && !fullName.trim().isEmpty())
                ? fullName.trim()
                : extractNameFromEmail(email, "Instructor");
        getPrefs(context).edit()
                .putBoolean(KEY_LOGGED_IN, true)
                .putString(KEY_ROLE, ROLE_INSTRUCTOR)
                .putString(KEY_EMAIL, email)
                .putString(KEY_NAME, name)
                .apply();
    }

    public static void loginStudent(Context context, String email, int yearLevel, String studentId) {
        String name = extractNameFromEmail(email, "Student");
        getPrefs(context).edit()
                .putBoolean(KEY_LOGGED_IN, true)
                .putString(KEY_ROLE, ROLE_STUDENT)
                .putString(KEY_EMAIL, email)
                .putString(KEY_NAME, name)
                .putInt(KEY_YEAR_LEVEL, yearLevel)
                .putString(KEY_STUDENT_ID, studentId)
                .apply();
    }

    public static void loginStudent(Context context, String email, String fullName, int yearLevel, String studentId) {
        String name = (fullName != null && !fullName.trim().isEmpty())
                ? fullName.trim()
                : extractNameFromEmail(email, "Student");
        getPrefs(context).edit()
                .putBoolean(KEY_LOGGED_IN, true)
                .putString(KEY_ROLE, ROLE_STUDENT)
                .putString(KEY_EMAIL, email)
                .putString(KEY_NAME, name)
                .putInt(KEY_YEAR_LEVEL, yearLevel)
                .putString(KEY_STUDENT_ID, studentId)
                .apply();
    }

    public static void loginAdmin(Context context, String email) {
        String name = "Dr. Ahmed Hassan (Dept. Head)";
        getPrefs(context).edit()
                .putBoolean(KEY_LOGGED_IN, true)
                .putString(KEY_ROLE, ROLE_ADMIN)
                .putString(KEY_EMAIL, email)
                .putString(KEY_NAME, name)
                .apply();
    }

    public static void loginAdmin(Context context, String email, String fullName) {
        String name = (fullName != null && !fullName.trim().isEmpty())
                ? fullName.trim()
                : "Dr. Ahmed Hassan (Dept. Head)";
        getPrefs(context).edit()
                .putBoolean(KEY_LOGGED_IN, true)
                .putString(KEY_ROLE, ROLE_ADMIN)
                .putString(KEY_EMAIL, email)
                .putString(KEY_NAME, name)
                .apply();
    }

    public static void logout(Context context) {
        getPrefs(context).edit()
                .putBoolean(KEY_LOGGED_IN, false)
                .apply();
    }

    public static String getUserRole(Context context) {
        return getPrefs(context).getString(KEY_ROLE, ROLE_STUDENT);
    }

    public static boolean isStudent(Context context) {
        return ROLE_STUDENT.equals(getUserRole(context));
    }

    public static boolean isAdmin(Context context) {
        return ROLE_ADMIN.equals(getUserRole(context));
    }

    public static String getUserEmail(Context context) {
        if (isAdmin(context)) {
            return getPrefs(context).getString(KEY_EMAIL, "admin@fci.kfs.edu.eg");
        } else if (isStudent(context)) {
            return getPrefs(context).getString(KEY_EMAIL, "student.y2@fci.kfs.edu.eg");
        } else {
            return getPrefs(context).getString(KEY_EMAIL, "sarah.j@fci.kfs.edu.eg");
        }
    }

    public static String getUserName(Context context) {
        if (isAdmin(context)) {
            return getPrefs(context).getString(KEY_NAME, "Dr. Ahmed Hassan (Dept. Head)");
        } else if (isStudent(context)) {
            return getPrefs(context).getString(KEY_NAME, "Student");
        } else {
            return getPrefs(context).getString(KEY_NAME, "Eng. Sarah Johnson");
        }
    }

    public static int getStudentYearLevel(Context context) {
        return getPrefs(context).getInt(KEY_YEAR_LEVEL, 2);
    }

    public static void setStudentYearLevel(Context context, int yearLevel) {
        getPrefs(context).edit().putInt(KEY_YEAR_LEVEL, yearLevel).apply();
    }

    public static String getStudentId(Context context) {
        return getPrefs(context).getString(KEY_STUDENT_ID, "20240189");
    }

    public static boolean isNotificationEnabled(Context context) {
        return getPrefs(context).getBoolean(KEY_NOTIFICATIONS, true);
    }

    public static void setNotificationEnabled(Context context, boolean enabled) {
        getPrefs(context).edit().putBoolean(KEY_NOTIFICATIONS, enabled).apply();
    }

    public static String getReminderLeadTime(Context context) {
        return getPrefs(context).getString(KEY_REMINDER_LEAD, "30 mins before");
    }

    public static void setReminderLeadTime(Context context, String leadTime) {
        getPrefs(context).edit().putString(KEY_REMINDER_LEAD, leadTime).apply();
    }

    private static String extractNameFromEmail(String email, String defaultType) {
        if (email == null || !email.contains("@")) {
            return defaultType + " User";
        }
        String localPart = email.substring(0, email.indexOf("@"));
        String[] parts = localPart.split("[._-]");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (!part.isEmpty()) {
                if (sb.length() > 0) sb.append(" ");
                sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1).toLowerCase());
            }
        }
        return sb.length() > 0 ? sb.toString() : defaultType + " User";
    }
}
