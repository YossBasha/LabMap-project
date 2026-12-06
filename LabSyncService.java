package com.example.labmap;

import android.app.Service;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.core.app.ServiceCompat;

import com.example.labmap.data.AccountDatabaseHelper;
import com.example.labmap.model.ReservationRequest;
import com.example.labmap.model.UserAccount;
import com.example.labmap.repository.LabRepository;
import com.example.labmap.utils.UserManager;
import com.google.firebase.auth.FirebaseAuth;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class LabSyncService extends Service {
    public static final int FOREGROUND_NOTIFICATION_ID = 9001;
    private static final String SERVICE_TAG = "service";
    private static final String PREFS = "labmap_notified_state";

    private boolean requestListenerAttached = false;
    private String boundEmail = null; // user the in-memory notification state belongs to

    private final Set<String> notifiedPendingAdminIds = new HashSet<>();
    private final Map<String, String> lastNotifiedInstructorStatus = new HashMap<>();
    private boolean baselineDone = false; // first snapshot per user is recorded silently, not notified

    @Override
    public void onCreate() {
        super.onCreate();
        promoteToForeground();
        refreshForCurrentUser();
    }

    @Override
    public int onStartCommand(@Nullable Intent intent, int flags, int startId) {
        promoteToForeground();
        // MainActivity restarts the service after every sign-in / sign-out, so re-bind to whoever is active now.
        refreshForCurrentUser();
        return START_STICKY;
    }

    private void promoteToForeground() {
        NotificationHelper.ensureChannel(this);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                    this,
                    FOREGROUND_NOTIFICATION_ID,
                    NotificationHelper.buildServiceNotification(this),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            );
        } else {
            startForeground(
                    FOREGROUND_NOTIFICATION_ID,
                    NotificationHelper.buildServiceNotification(this)
            );
        }
    }

    private String activeEmail() {
        if (!UserManager.isLoggedIn(this)) return "";
        String e = UserManager.getUserEmail(this);
        return e == null ? "" : e.trim().toLowerCase(Locale.ROOT);
    }

    private SharedPreferences statePrefs() {
        return getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** (Re)binds listeners and notification state to the currently signed-in user. */
    private void refreshForCurrentUser() {
        String email = activeEmail();

        if (!email.equals(boundEmail)) {
            // Different user (or signed out): forget the previous user's state.
            boundEmail = email;
            notifiedPendingAdminIds.clear();
            lastNotifiedInstructorStatus.clear();
            baselineDone = false;
            if (!email.isEmpty()) {
                loadPersistedState(email);
            }
        }

        // Firebase rules need a signed-in user: listen only while one exists.
        boolean authed = !email.isEmpty() && FirebaseAuth.getInstance().getCurrentUser() != null;
        if (!authed) {
            FirebaseSyncManager.getInstance().stopRequests(SERVICE_TAG);
            requestListenerAttached = false;
            attachStudentListener("");
            return;
        }

        if (!requestListenerAttached) {
            requestListenerAttached = true;
            FirebaseSyncManager.getInstance().observeRequests(SERVICE_TAG, remoteList -> {
                processRequestNotifications(remoteList);
                LabRepository.getInstance().replaceAllRequestsFromRemote(remoteList);
            });
        }

        attachStudentListener(email);
    }

    private void loadPersistedState(String email) {
        SharedPreferences p = statePrefs();
        Set<String> admin = p.getStringSet("admin_pending_" + email, null);
        Set<String> inst = p.getStringSet("inst_status_" + email, null);
        if (admin != null) notifiedPendingAdminIds.addAll(admin);
        if (inst != null) {
            for (String entry : inst) {
                int sep = entry.indexOf('|');
                if (sep > 0) lastNotifiedInstructorStatus.put(entry.substring(0, sep), entry.substring(sep + 1));
            }
        }
        // If we have never stored anything for this user, treat the first snapshot as a baseline.
        baselineDone = admin != null || inst != null;
    }

    private void persistState(String email) {
        Set<String> inst = new HashSet<>();
        for (Map.Entry<String, String> e : lastNotifiedInstructorStatus.entrySet()) {
            inst.add(e.getKey() + "|" + e.getValue());
        }
        statePrefs().edit()
                .putStringSet("admin_pending_" + email, new HashSet<>(notifiedPendingAdminIds))
                .putStringSet("inst_status_" + email, inst)
                .apply();
    }

    private void attachStudentListener(String email) {
        if (email.isEmpty() || !UserManager.isStudent(this)) {
            FirebaseSyncManager.getInstance().stopStudentUpdates(SERVICE_TAG);
            return;
        }
        int yearLevel = UserManager.getStudentYearLevel(this);
        UserAccount stuAcc = AccountDatabaseHelper.getInstance(this).getAccountByEmail(email);
        String dept = stuAcc != null ? stuAcc.getDepartment() : "";
        String sec = stuAcc != null ? stuAcc.getSection() : "";

        FirebaseSyncManager.getInstance().observeStudentUpdates(
                SERVICE_TAG,
                this,
                yearLevel,
                dept,
                sec,
                (updateId, subject, message) -> {
                    if (UserManager.isLoggedIn(this) && UserManager.isStudent(this)
                            && UserManager.isNotificationEnabled(this)) {
                        int notifId = Math.abs((updateId + "_" + subject).hashCode());
                        NotificationHelper.showRescheduleNotification(this, notifId, subject, message);
                    }
                },
                null
        );
    }

    private void processRequestNotifications(List<ReservationRequest> remoteList) {
        String email = activeEmail();
        if (remoteList == null || email.isEmpty() || UserManager.isStudent(this)) {
            return;
        }
        boolean notificationsOn = UserManager.isNotificationEnabled(this);
        boolean quiet = !baselineDone || !notificationsOn; // baseline / disabled: record state, don't notify
        boolean admin = UserManager.isAdmin(this);

        Set<String> activeIds = new HashSet<>();

        for (ReservationRequest req : remoteList) {
            if (req == null || req.getId() == null) continue;
            String id = req.getId();
            String status = req.getStatus() != null ? req.getStatus() : "";
            activeIds.add(id);

            if (admin) {
                if ("Pending".equalsIgnoreCase(status)) {
                    if (!notifiedPendingAdminIds.contains(id)) {
                        notifiedPendingAdminIds.add(id);
                        if (!quiet) {
                            String title = "New Request • " + req.getRoomName();
                            String msg = req.getInstructorName() + " requested " + req.getDay() + " • " + req.getTimeSlot();
                            NotificationHelper.showAlertNotification(this, Math.abs(("admin_" + id).hashCode()), title, msg);
                        }
                    }
                } else {
                    notifiedPendingAdminIds.remove(id);
                }
            } else {
                // Instructor: only requests that belong to the signed-in user.
                String reqEmail = req.getInstructorEmail() != null
                        ? req.getInstructorEmail().trim().toLowerCase(Locale.ROOT)
                        : "";
                if (!email.equals(reqEmail)) continue;

                if ("Pending".equalsIgnoreCase(status)) {
                    // Allow a later re-decision (e.g. re-requested) to notify again.
                    lastNotifiedInstructorStatus.remove(id);
                    continue;
                }
                String prevStatus = lastNotifiedInstructorStatus.get(id);
                if (!status.equalsIgnoreCase(prevStatus)) {
                    lastNotifiedInstructorStatus.put(id, status);
                    if (!quiet) {
                        String title = "Request " + status + " • " + req.getRoomName();
                        String msg = (req.getNote() != null && !req.getNote().isEmpty())
                                ? req.getNote()
                                : (req.getDay() + " • " + req.getTimeSlot());
                        NotificationHelper.showAlertNotification(
                                this,
                                Math.abs(("inst_" + id + "_" + status).hashCode()),
                                title,
                                msg
                        );
                    }
                }
            }
        }

        notifiedPendingAdminIds.retainAll(activeIds);
        lastNotifiedInstructorStatus.keySet().retainAll(activeIds);
        baselineDone = true;
        persistState(email);
    }

    @Override
    public void onDestroy() {
        FirebaseSyncManager.getInstance().stopStudentUpdates(SERVICE_TAG);
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
