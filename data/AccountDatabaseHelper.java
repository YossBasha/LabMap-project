package com.example.labmap.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.labmap.model.UserAccount;

import java.util.Locale;

/**
 * No longer a database: accounts live in Firebase Authentication + /users.
 * This keeps the signed-in user's profile cached on the device so existing screens
 * can still call getAccountByEmail() synchronously.
 */
public class AccountDatabaseHelper {
    private static final String PREFS = "labmap_profile_cache";
    private static AccountDatabaseHelper instance;
    private final SharedPreferences prefs;

    public static synchronized AccountDatabaseHelper getInstance(Context context) {
        if (instance == null) instance = new AccountDatabaseHelper(context.getApplicationContext());
        return instance;
    }

    private AccountDatabaseHelper(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public void saveProfile(UserAccount a) {
        prefs.edit()
                .putString("email", a.getEmail().trim().toLowerCase(Locale.ROOT))
                .putString("fullName", a.getFullName())
                .putString("role", a.getRole())
                .putInt("yearLevel", a.getYearLevel())
                .putString("department", a.getDepartment())
                .putString("section", a.getSection())
                .putString("studentId", a.getStudentId())
                .apply();
    }

    public UserAccount getCachedProfile() {
        String email = prefs.getString("email", null);
        if (email == null) return null;
        return new UserAccount(0, email, "",
                prefs.getString("fullName", ""), prefs.getString("role", "student"),
                prefs.getInt("yearLevel", 0), prefs.getString("department", ""),
                prefs.getString("section", ""), prefs.getString("studentId", ""));
    }

    public UserAccount getAccountByEmail(String email) {
        UserAccount cached = getCachedProfile();
        if (cached != null && email != null && cached.getEmail().equalsIgnoreCase(email.trim())) {
            return cached;
        }
        return null;
    }

    public void clear() {
        prefs.edit().clear().apply();
    }
}
