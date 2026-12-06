package com.example.labmap;

import android.app.Application;

import com.google.firebase.database.FirebaseDatabase;

public class LabMapApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        try {
            // Offline cache: the app keeps working with the last data and syncs when back online.
            FirebaseDatabase.getInstance(FirebaseSyncManager.DB_URL).setPersistenceEnabled(true);
        } catch (RuntimeException ignored) {
            // Already initialised (e.g. process restarted components): safe to ignore.
        }
    }
}
