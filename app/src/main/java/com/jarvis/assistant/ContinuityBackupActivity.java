package com.jarvis.assistant;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * M09/M14 first portable continuity slice.
 * Only owner-curated notes, timeline, knowledge graph and idea versions are included.
 * Account credentials, active sessions, recent conversation text and device-bound keys
 * are intentionally excluded. Restore is previewed and requires a separate confirmation.
 */
public final class ContinuityBackupActivity extends Activity {
    private static final int REQUEST_CREATE_BACKUP = 9401;
    private static final int REQUEST_OPEN_BACKUP = 9402;
    private static final String FORMAT = ContinuityBackupSnapshotRules.FORMAT;
    private static final int SCHEMA_VERSION = ContinuityBackupSnapshotRules.SCHEMA_VERSION;
    private static final int MAX_READ_BYTES = ContinuityBackupCodec.MAX_BACKUP_BYTES + 128;

    private SharedPreferences preferences;
    private char[] pendingCreatePassword;
    private char[] pendingRestorePassword;
    private JSONObject pendingRestoreData;
    private TextView status;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = getSharedPreferences("jarvis_preferences", MODE_PRIVATE);
        String recoveryMessage = recoverPendingRestore();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(28, 28, 28, 28);
        root.setBackgroundColor(0xFF080509);

        TextView title = new TextView(this);
        title.setText("J.A.R.V.I.S. • INFINITY CONTINUITY");
        title.setTextColor(0xFFFF4652);
        title.setTextSize(21);
        root.addView(title);

        TextView explanation = new TextView(this);
        explanation.setText("Create a password-protected backup of owner-curated memory, then restore it on another supported JARVIS Android installation. Keep the passphrase somewhere safe: it is never saved by JARVIS.");
        explanation.setTextColor(0xFFE7C9CE);
        explanation.setTextSize(14);
        explanation.setPadding(0, 16, 0, 20);
        root.addView(explanation);

        Button export = new Button(this);
        export.setText("CREATE ENCRYPTED PORTABLE BACKUP");
        export.setOnClickListener(v -> promptCreatePassphrase());
        root.addView(export, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Button restore = new Button(this);
        restore.setText("VERIFY AND RESTORE BACKUP");
        restore.setOnClickListener(v -> promptRestorePassphrase());
        LinearLayout.LayoutParams restoreParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        restoreParams.topMargin = 12;
        root.addView(restore, restoreParams);

        status = new TextView(this);
        status.setText(recoveryMessage != null ? recoveryMessage
                : "Backup contents: saved notes, personal timeline, knowledge graph and idea versions.");
        status.setTextColor(0xFFFFFFFF);
        status.setTextSize(13);
        status.setPadding(0, 20, 0, 0);
        root.addView(status);

        TextView exclusions = new TextView(this);
        exclusions.setText("Not included: Appwrite credentials, active login sessions, recent conversation text, contacts, messages, device-bound Keystore archives or phone settings. A new device must sign in separately.");
        exclusions.setTextColor(0xFFBBAEB2);
        exclusions.setTextSize(12);
        exclusions.setPadding(0, 14, 0, 0);
        root.addView(exclusions);

        setContentView(root);
    }

    private void promptCreatePassphrase() {
        LinearLayout form = passwordForm();
        EditText first = passwordField("Create passphrase (12–128 characters)");
        EditText second = passwordField("Confirm passphrase");
        form.addView(first);
        form.addView(second);
        new AlertDialog.Builder(this).setTitle("Protect portable backup")
                .setMessage("Use a unique passphrase. Anyone with both the backup file and its passphrase may read the included memory.")
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Continue", (d, w) -> {
                    String a = first.getText().toString();
                    String b = second.getText().toString();
                    if (a.length() < 12 || a.length() > 128 || !a.equals(b)) {
                        toast("Passphrases must match and contain 12–128 characters.");
                        return;
                    }
                    clear(pendingCreatePassword);
                    pendingCreatePassword = a.toCharArray();
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("application/octet-stream");
                    intent.putExtra(Intent.EXTRA_TITLE, "jarvis-infinity-continuity.jicb");
                    try {
                        startActivityForResult(intent, REQUEST_CREATE_BACKUP);
                    } catch (Exception e) {
                        clear(pendingCreatePassword);
                        pendingCreatePassword = null;
                        toast("Android file picker is unavailable.");
                    }
                }).show();
    }

    private void promptRestorePassphrase() {
        EditText password = passwordField("Backup passphrase");
        LinearLayout form = passwordForm();
        form.addView(password);
        new AlertDialog.Builder(this).setTitle("Unlock continuity backup")
                .setMessage("Enter the passphrase used when this backup was created.")
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Choose backup", (d, w) -> {
                    String value = password.getText().toString();
                    if (value.length() < 12 || value.length() > 128) {
                        toast("Passphrase must contain 12–128 characters.");
                        return;
                    }
                    clear(pendingRestorePassword);
                    pendingRestorePassword = value.toCharArray();
                    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("application/octet-stream");
                    try {
                        startActivityForResult(intent, REQUEST_OPEN_BACKUP);
                    } catch (Exception e) {
                        clear(pendingRestorePassword);
                        pendingRestorePassword = null;
                        toast("Android file picker is unavailable.");
                    }
                }).show();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            if (requestCode == REQUEST_CREATE_BACKUP) clearCreatePassword();
            if (requestCode == REQUEST_OPEN_BACKUP) clearRestorePassword();
            return;
        }
        if (requestCode == REQUEST_CREATE_BACKUP) writeBackup(data.getData());
        else if (requestCode == REQUEST_OPEN_BACKUP) readAndPreviewBackup(data.getData());
    }

    private void writeBackup(Uri destination) {
        if (Build.VERSION.SDK_INT < 26) {
            clearCreatePassword();
            toast("Portable continuity backup requires Android 8.0 or newer.");
            return;
        }
        if (pendingCreatePassword == null) {
            status.setText("Backup cancelled: passphrase is unavailable.");
            return;
        }
        try {
            JSONObject snapshot = createSnapshot();
            byte[] plain = snapshot.toString().getBytes(StandardCharsets.UTF_8);
            byte[] encrypted = ContinuityBackupCodec.encrypt(plain, pendingCreatePassword);
            try (OutputStream output = getContentResolver().openOutputStream(destination, "w")) {
                if (output == null) throw new IllegalStateException("Selected destination cannot be written.");
                output.write(encrypted);
                output.flush();
            }
            status.setText("Encrypted backup created. Keep the file and passphrase separately.");
            toast("Portable encrypted backup created.");
            java.util.Arrays.fill(plain, (byte) 0);
            java.util.Arrays.fill(encrypted, (byte) 0);
        } catch (Exception e) {
            status.setText("Backup failed. Existing JARVIS memory was not changed.");
            toast("Backup failed: " + safeMessage(e));
        } finally {
            clearCreatePassword();
        }
    }

    private JSONObject createSnapshot() throws Exception {
        JSONObject data = new JSONObject();
        data.put("notes", preferences.getString("notes", preferences.getString("jarvis_notes", "")));
        data.put("timeline", preferences.getString("memory_timeline_v1", "[]"));
        data.put("knowledgeGraph", preferences.getString("memory_graph_v1", "[]"));
        data.put("ideaVersions", preferences.getString("idea_versions_v1", "[]"));

        JSONObject snapshot = new JSONObject();
        snapshot.put("format", FORMAT);
        snapshot.put("schemaVersion", SCHEMA_VERSION);
        snapshot.put("createdAt", System.currentTimeMillis());
        snapshot.put("sourceAppId", getPackageName());
        snapshot.put("data", data);
        return snapshot;
    }

    private void readAndPreviewBackup(Uri source) {
        if (Build.VERSION.SDK_INT < 26) {
            clearRestorePassword();
            toast("Portable continuity backup requires Android 8.0 or newer.");
            return;
        }
        if (pendingRestorePassword == null) {
            status.setText("Restore cancelled: passphrase is unavailable.");
            return;
        }
        byte[] encrypted = null;
        byte[] plain = null;
        try {
            encrypted = readBounded(source);
            plain = ContinuityBackupCodec.decrypt(encrypted, pendingRestorePassword);
            JSONObject snapshot = new JSONObject(new String(plain, StandardCharsets.UTF_8));
            validateSnapshot(snapshot);
            pendingRestoreData = snapshot.getJSONObject("data");

            JSONArray timeline = new JSONArray(pendingRestoreData.getString("timeline"));
            JSONArray graph = new JSONArray(pendingRestoreData.getString("knowledgeGraph"));
            JSONArray ideas = new JSONArray(pendingRestoreData.getString("ideaVersions"));
            String created = new SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
                    .format(new Date(snapshot.optLong("createdAt", 0L)));
            String preview = "Backup created: " + created
                    + "\nNotes: " + pendingRestoreData.optString("notes", "").length() + " characters"
                    + "\nTimeline entries: " + timeline.length()
                    + "\nKnowledge graph items: " + graph.length()
                    + "\nIdea versions: " + ideas.length()
                    + "\n\nRestore replaces only these four memory fields on this device. Current values will be replaced. No account, session, conversation or phone settings are imported.";
            new AlertDialog.Builder(this).setTitle("Backup verified • Review restore")
                    .setMessage(preview)
                    .setNegativeButton("Cancel", (d, w) -> clearPendingRestore())
                    .setPositiveButton("Restore selected memory", (d, w) -> confirmRestore())
                    .setOnCancelListener(d -> clearPendingRestore())
                    .show();
            status.setText("Backup authentication and format checks passed. Waiting for restore approval.");
        } catch (Exception e) {
            status.setText("Backup could not be verified. No memory was changed.");
            toast("Backup verification failed: " + safeMessage(e));
            clearPendingRestore();
        } finally {
            if (encrypted != null) java.util.Arrays.fill(encrypted, (byte) 0);
            if (plain != null) java.util.Arrays.fill(plain, (byte) 0);
            clearRestorePassword();
        }
    }

    private static final String RESTORE_JOURNAL_KEY = "continuity_restore_journal_v1";

    private void confirmRestore() {
        if (pendingRestoreData == null) {
            toast("Restore data is no longer available. Verify the backup again.");
            return;
        }
        try {
            final String notes = pendingRestoreData.getString("notes");
            final String timeline = pendingRestoreData.getString("timeline");
            final String graph = pendingRestoreData.getString("knowledgeGraph");
            final String ideas = pendingRestoreData.getString("ideaVersions");

            final JSONObject journal = new JSONObject();
            journal.put("version", ContinuityRestoreJournalRules.VERSION);
            journal.put("state", ContinuityRestoreJournalRules.PREPARED);
            journal.put("before", captureCurrentMemory());

            ContinuityRestoreTransaction.Result result =
                    ContinuityRestoreTransaction.execute(
                            new ContinuityRestoreTransaction.Persistence() {
                @Override public boolean writePreparedJournal() {
                    return preferences.edit()
                            .putString(RESTORE_JOURNAL_KEY, journal.toString()).commit();
                }

                @Override public boolean applyReplacement() {
                    return preferences.edit()
                            .putString("notes", notes)
                            .putString("jarvis_notes", notes)
                            .putString("memory_timeline_v1", timeline)
                            .putString("memory_graph_v1", graph)
                            .putString("idea_versions_v1", ideas)
                            .commit();
                }

                @Override public boolean markCommitted() {
                    try {
                        journal.put("state", ContinuityRestoreJournalRules.COMMITTED);
                        return preferences.edit()
                                .putString(RESTORE_JOURNAL_KEY, journal.toString()).commit();
                    } catch (Exception error) {
                        return false;
                    }
                }

                @Override public boolean clearJournal() {
                    return preferences.edit().remove(RESTORE_JOURNAL_KEY).commit();
                }

                @Override public boolean rollbackFromJournal() {
                    return ContinuityBackupActivity.this.rollbackFromJournal();
                }
            });

            switch (result) {
                case RESTORED:
                    status.setText("Selected memory restored. Sign in separately on this device.");
                    toast("Memory restore completed.");
                    break;
                case RESTORED_CLEANUP_PENDING:
                    status.setText("Memory was restored. Final journal cleanup will retry next time.");
                    toast("Memory restore completed; cleanup is pending.");
                    break;
                case ROLLED_BACK:
                    status.setText("Restore did not complete. Previous memory was restored.");
                    toast("Restore failed safely; previous memory was recovered.");
                    break;
                case RECOVERY_PENDING:
                    status.setText("Restore recovery is pending. Reopen Infinity Continuity to retry recovery.");
                    toast("Restore stopped safely; recovery is pending.");
                    break;
                case CHECKPOINT_FAILED:
                default:
                    status.setText("A restore checkpoint could not be confirmed. No replacement was started.");
                    toast("Restore could not start because checkpoint creation failed.");
                    break;
            }
        } catch (Exception e) {
            status.setText("Restore could not start. No memory replacement was attempted.");
            toast("Restore failed: " + safeMessage(e));
        } finally {
            clearPendingRestore();
        }
    }

    private JSONObject captureCurrentMemory() throws Exception {
        JSONObject before = new JSONObject();
        for (String key : ContinuityRestoreJournalRules.keys()) {
            JSONObject entry = new JSONObject();
            boolean present = preferences.contains(key);
            entry.put("present", present);
            if (present) entry.put("value", preferences.getString(key, ""));
            before.put(key, entry);
        }
        return before;
    }

    private ContinuityRestoreJournalRules.Plan parseRestorePlan(JSONObject journal) throws Exception {
        JSONObject rawBefore = journal.optJSONObject("before");
        Map<String, ContinuityRestoreJournalRules.Entry> before = null;
        if (rawBefore != null) {
            before = new LinkedHashMap<>();
            java.util.Iterator<String> keys = rawBefore.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                JSONObject entry = rawBefore.optJSONObject(key);
                if (entry == null) {
                    before.put(key, null);
                    continue;
                }
                Object presentField = entry.opt("present");
                if (!(presentField instanceof Boolean)) {
                    before.put(key, null);
                    continue;
                }
                boolean present = ((Boolean) presentField).booleanValue();
                Object valueField = entry.opt("value");
                if (present && !(valueField instanceof String)) {
                    before.put(key, null);
                    continue;
                }
                String value = present ? (String) valueField : null;
                before.put(key, new ContinuityRestoreJournalRules.Entry(present, value));
            }
        }
        return ContinuityRestoreJournalRules.evaluate(
                journal.optInt("version", -1), journal.optString("state", null), before);
    }

    private boolean applyRollback(ContinuityRestoreJournalRules.Plan plan) {
        if (plan.action != ContinuityRestoreJournalRules.Action.ROLLBACK) return false;
        SharedPreferences.Editor editor = preferences.edit();
        for (String key : ContinuityRestoreJournalRules.keys()) {
            ContinuityRestoreJournalRules.Entry entry = plan.before.get(key);
            if (entry.present) editor.putString(key, entry.value);
            else editor.remove(key);
        }
        return editor.commit();
    }

    private boolean rollbackFromJournal() {
        try {
            String raw = preferences.getString(RESTORE_JOURNAL_KEY, null);
            if (raw == null) return true;
            ContinuityRestoreJournalRules.Plan plan =
                    parseRestorePlan(new JSONObject(raw));
            ContinuityRestoreRecovery.Result result =
                    ContinuityRestoreRecovery.recover(plan, new ContinuityRestoreRecovery.Persistence() {
                @Override public boolean applyRollback(ContinuityRestoreJournalRules.Plan recoveryPlan) {
                    return ContinuityBackupActivity.this.applyRollback(recoveryPlan);
                }
                @Override public boolean clearJournal() {
                    return preferences.edit().remove(RESTORE_JOURNAL_KEY).commit();
                }
            });
            return result == ContinuityRestoreRecovery.Result.ROLLED_BACK
                    || result == ContinuityRestoreRecovery.Result.COMMITTED_CLEANED
                    || result == ContinuityRestoreRecovery.Result.NO_JOURNAL;
        } catch (Exception ignored) {
            return false;
        }
    }

    private String recoverPendingRestore() {
        String raw = preferences.getString(RESTORE_JOURNAL_KEY, null);
        if (raw == null) return null;
        try {
            ContinuityRestoreJournalRules.Plan plan =
                    parseRestorePlan(new JSONObject(raw));
            ContinuityRestoreRecovery.Result result =
                    ContinuityRestoreRecovery.recover(plan, new ContinuityRestoreRecovery.Persistence() {
                @Override public boolean applyRollback(ContinuityRestoreJournalRules.Plan recoveryPlan) {
                    return ContinuityBackupActivity.this.applyRollback(recoveryPlan);
                }
                @Override public boolean clearJournal() {
                    return preferences.edit().remove(RESTORE_JOURNAL_KEY).commit();
                }
            });
            switch (result) {
                case COMMITTED_CLEANED:
                    return "A completed restore was finalized after an earlier interruption.";
                case COMMITTED_CLEANUP_PENDING:
                    return "A completed restore is safe; journal cleanup will retry next time.";
                case ROLLED_BACK:
                    return "An interrupted restore was rolled back. Previous memory is back.";
                case ROLLBACK_CLEANUP_PENDING:
                    return "Previous memory was restored; journal cleanup will retry next time.";
                case ROLLBACK_FAILED:
                    return "Restore rollback could not finish. Reopen this screen to retry.";
                case BLOCKED:
                default:
                    return "A restore journal could not be verified. Current memory was left unchanged.";
            }
        } catch (Exception ignored) {
            return "A restore journal could not be verified. Current memory was left unchanged.";
        }
    }

    private void validateSnapshot(JSONObject snapshot) throws Exception {
        JSONObject data = snapshot.optJSONObject("data");
        Map<String, Object> fields = new LinkedHashMap<>();
        boolean timelineValid = false;
        boolean graphValid = false;
        boolean ideasValid = false;
        if (data != null) {
            java.util.Iterator<String> keys = data.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                fields.put(key, data.opt(key));
            }
            try {
                Object timeline = data.opt("timeline");
                if (timeline instanceof String) {
                    new JSONArray((String) timeline);
                    timelineValid = true;
                }
            } catch (Exception ignored) { }
            try {
                Object graph = data.opt("knowledgeGraph");
                if (graph instanceof String) {
                    new JSONArray((String) graph);
                    graphValid = true;
                }
            } catch (Exception ignored) { }
            try {
                Object ideas = data.opt("ideaVersions");
                if (ideas instanceof String) {
                    new JSONArray((String) ideas);
                    ideasValid = true;
                }
            } catch (Exception ignored) { }
        }
        ContinuityBackupSnapshotRules.validate(
                snapshot.opt("format"), snapshot.opt("schemaVersion"),
                snapshot.opt("createdAt"), snapshot.opt("sourceAppId"),
                getPackageName(), fields, timelineValid, graphValid, ideasValid);
    }

    private byte[] readBounded(Uri uri) throws Exception {
        try (InputStream input = getContentResolver().openInputStream(uri);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (input == null) throw new IllegalStateException("Selected backup cannot be opened.");
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > MAX_READ_BYTES) {
                    throw new IllegalArgumentException("Backup file exceeds the 5 MB limit.");
                }
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        }
    }

    private LinearLayout passwordForm() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        form.setPadding(pad, pad, pad, 0);
        return form;
    }

    private EditText passwordField(String hint) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return field;
    }

    private void clearCreatePassword() {
        clear(pendingCreatePassword);
        pendingCreatePassword = null;
    }

    private void clearRestorePassword() {
        clear(pendingRestorePassword);
        pendingRestorePassword = null;
    }

    private void clearPendingRestore() {
        pendingRestoreData = null;
    }

    private static void clear(char[] value) {
        if (value != null) java.util.Arrays.fill(value, (char) 0);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private String safeMessage(Exception error) {
        String message = error.getMessage();
        if (message == null || message.trim().isEmpty()) return "unknown error";
        return message.length() > 120 ? message.substring(0, 120) : message;
    }

    @Override protected void onDestroy() {
        clearCreatePassword();
        clearRestorePassword();
        clearPendingRestore();
        super.onDestroy();
    }
}
