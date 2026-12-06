package com.example.labmap_project;

import android.content.Context;

import androidx.annotation.NonNull;

import com.example.labmap.data.AccountDatabaseHelper;
import com.example.labmap.model.UserAccount;
import com.example.labmap.utils.UserManager;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ValueEventListener;

import java.util.Locale;
import java.util.function.Consumer;

/**
 * Firebase Authentication + the role profile an admin created at /users/{emailKey}.
 * Signing in only works for emails an administrator has added.
 */
public final class AuthManager {
    public interface Callback {
        void onSuccess(UserAccount profile);

        /** maybeFirstTime: wrong password OR the account doesn't exist yet (Firebase doesn't say which). */
        void onError(String message, boolean maybeFirstTime);
    }

    private AuthManager() {}

    public static boolean isSignedIn() {
        return FirebaseAuth.getInstance().getCurrentUser() != null;
    }

    public static void signIn(String email, String password, Callback cb) {
        FirebaseAuth.getInstance().signInWithEmailAndPassword(email.trim(), password)
                .addOnSuccessListener(r -> loadProfile(cb))
                .addOnFailureListener(e -> cb.onError(describe(e),
                        e instanceof FirebaseAuthInvalidUserException
                                || e instanceof FirebaseAuthInvalidCredentialsException));
    }

    /** First-time setup: creates the login, but only keeps it if an admin already added this email. */
    public static void register(String email, String password, Callback cb) {
        if (password.length() < 6) {
            cb.onError("Password must be at least 6 characters", false);
            return;
        }
        FirebaseAuth.getInstance().createUserWithEmailAndPassword(email.trim(), password)
                .addOnSuccessListener(r -> loadProfile(cb))
                .addOnFailureListener(e -> cb.onError(describe(e), false));
    }

    public static void sendPasswordReset(String email, Consumer<String> result) {
        FirebaseAuth.getInstance().sendPasswordResetEmail(email.trim())
                .addOnSuccessListener(v -> result.accept("If that email has an account, a reset link was sent"))
                .addOnFailureListener(e -> result.accept(describe(e)));
    }

    private static void loadProfile(Callback cb) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || user.getEmail() == null) {
            cb.onError("Sign-in failed", false);
            return;
        }
        String email = user.getEmail().toLowerCase(Locale.ROOT);
        FirebaseSyncManager.getInstance().getRoot().child("users").child(CloudData.emailKey(email))
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snap) {
                        if (!snap.exists()) {
                            // Not added by an admin: don't leave a usable login behind.
                            user.delete();
                            FirebaseAuth.getInstance().signOut();
                            cb.onError("This email hasn't been added by an administrator yet.", false);
                            return;
                        }
                        cb.onSuccess(toAccount(email, snap));
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        FirebaseAuth.getInstance().signOut();
                        cb.onError("Could not load your profile: " + error.getMessage(), false);
                    }
                });
    }

    /** On app start: confirm the admin hasn't removed this user and pick up role changes. */
    public static void checkSession(Runnable onRevoked, Consumer<UserAccount> onOk) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || user.getEmail() == null) {
            onRevoked.run();
            return;
        }
        String email = user.getEmail().toLowerCase(Locale.ROOT);
        FirebaseSyncManager.getInstance().getRoot().child("users").child(CloudData.emailKey(email))
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snap) {
                        if (!snap.exists()) {
                            onRevoked.run();
                        } else {
                            onOk.accept(toAccount(email, snap));
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {}
                });
    }

    private static UserAccount toAccount(String email, DataSnapshot s) {
        Object y = s.child("yearLevel").getValue();
        int year = y instanceof Number ? ((Number) y).intValue() : 0;
        return new UserAccount(0, email, "",
                str(s.child("fullName").getValue(), email),
                str(s.child("role").getValue(), "student").toLowerCase(Locale.ROOT),
                year,
                str(s.child("department").getValue(), ""),
                str(s.child("section").getValue(), ""),
                str(s.child("studentId").getValue(), ""));
    }

    /** Stores the signed-in user's role/profile locally (UserManager + profile cache). */
    public static void applyLogin(Context ctx, UserAccount p) {
        AccountDatabaseHelper.getInstance(ctx).saveProfile(p);
        String role = p.getRole().toLowerCase(Locale.ROOT);
        if ("student".equals(role)) {
            UserManager.loginStudent(ctx, p.getEmail(), p.getFullName(), p.getYearLevel(), p.getStudentId());
        } else if ("admin".equals(role)) {
            UserManager.loginAdmin(ctx, p.getEmail(), p.getFullName());
        } else {
            UserManager.loginInstructor(ctx, p.getEmail(), p.getFullName());
        }
    }

    public static void signOut(Context ctx) {
        CloudData.getInstance().stop();
        FirebaseAuth.getInstance().signOut();
        AccountDatabaseHelper.getInstance(ctx).clear();
        UserManager.logout(ctx);
    }

    private static String describe(Exception e) {
        if (e instanceof FirebaseNetworkException) return "No internet connection";
        if (e instanceof FirebaseAuthInvalidUserException || e instanceof FirebaseAuthInvalidCredentialsException)
            return "Wrong email or password";
        if (e instanceof FirebaseAuthUserCollisionException)
            return "An account already exists for this email. Sign in instead.";
        return e.getMessage() != null ? e.getMessage() : "Something went wrong";
    }

    private static String str(Object v, String fb) { return v != null ? String.valueOf(v) : fb; }
}
