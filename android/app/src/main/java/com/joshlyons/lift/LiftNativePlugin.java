package com.joshlyons.lift;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.view.Window;

import androidx.activity.result.ActivityResult;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;

import org.json.JSONObject;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * The few things Lift's web page can't do by itself on Android:
 * saving files where the user chooses, automatic backups to a folder the user picked,
 * matching the system bars to the page, opening a download link, and the back button.
 * Lift asks for no storage permission: the user grants one folder through Android's own picker.
 */
@CapacitorPlugin(name = "LiftNative")
public class LiftNativePlugin extends Plugin {

    private static final String PREFS = "lift_native";
    private static final String KEY_TREE = "backup_tree";
    private static final String KEY_FILES = "backup_files";

    private SharedPreferences prefs() {
        return getContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private void writeText(Uri uri, String text) throws Exception {
        ContentResolver cr = getContext().getContentResolver();
        OutputStream os;
        try {
            os = cr.openOutputStream(uri, "wt");
        } catch (IllegalArgumentException | UnsupportedOperationException e) {
            os = cr.openOutputStream(uri, "w");
        }
        if (os == null) throw new Exception("Couldn't open the file for writing.");
        try {
            os.write(text.getBytes(StandardCharsets.UTF_8));
            os.flush();
        } finally {
            os.close();
        }
    }

    // ---------- Save a file wherever the user chooses ----------

    @PluginMethod
    public void saveFileAs(PluginCall call) {
        String name = call.getString("name", "lift.txt");
        String mime = call.getString("mime", "application/octet-stream");
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(mime);
        intent.putExtra(Intent.EXTRA_TITLE, name);
        try {
            startActivityForResult(call, intent, "saveFileResult");
        } catch (Exception e) {
            call.reject("This phone has no app for choosing where to save a file.");
        }
    }

    @ActivityCallback
    private void saveFileResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        JSObject ret = new JSObject();
        Intent data = result.getData();
        if (result.getResultCode() != Activity.RESULT_OK || data == null || data.getData() == null) {
            ret.put("saved", false);
            call.resolve(ret);
            return;
        }
        try {
            writeText(data.getData(), call.getString("text", ""));
            ret.put("saved", true);
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("Lift couldn't write that file.", e);
        }
    }

    // ---------- Automatic backups to a folder ----------

    private Uri backupTree() {
        String s = prefs().getString(KEY_TREE, null);
        return s == null ? null : Uri.parse(s);
    }

    private String folderName(Uri tree) {
        try {
            Uri doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
            try (Cursor c = getContext().getContentResolver().query(doc,
                    new String[] { DocumentsContract.Document.COLUMN_DISPLAY_NAME }, null, null, null)) {
                if (c != null && c.moveToFirst()) {
                    String n = c.getString(0);
                    if (n != null && !n.isEmpty()) return n;
                }
            }
        } catch (Exception ignored) {}
        String seg = tree.getLastPathSegment();
        if (seg == null) return "your folder";
        int i = Math.max(seg.lastIndexOf('/'), seg.lastIndexOf(':'));
        String tail = i >= 0 ? seg.substring(i + 1) : seg;
        return tail.isEmpty() ? "your folder" : tail;
    }

    private boolean stillGranted(Uri tree) {
        for (android.content.UriPermission p : getContext().getContentResolver().getPersistedUriPermissions()) {
            if (p.getUri().equals(tree) && p.isWritePermission()) return true;
        }
        return false;
    }

    @PluginMethod
    public void getBackupInfo(PluginCall call) {
        JSObject ret = new JSObject();
        Uri tree = backupTree();
        if (tree != null && !stillGranted(tree)) {
            prefs().edit().remove(KEY_TREE).remove(KEY_FILES).apply();
            tree = null;
        }
        if (tree != null) ret.put("folder", folderName(tree));
        call.resolve(ret);
    }

    @PluginMethod
    public void pickBackupFolder(PluginCall call) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(call, intent, "pickFolderResult");
        } catch (Exception e) {
            call.reject("This phone has no app for choosing a folder.");
        }
    }

    @ActivityCallback
    private void pickFolderResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        JSObject ret = new JSObject();
        Intent data = result.getData();
        if (result.getResultCode() != Activity.RESULT_OK || data == null || data.getData() == null) {
            call.resolve(ret);
            return;
        }
        Uri tree = data.getData();
        try {
            ContentResolver cr = getContext().getContentResolver();
            Uri old = backupTree();
            cr.takePersistableUriPermission(tree,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            if (old != null && !old.equals(tree)) {
                try {
                    cr.releasePersistableUriPermission(old,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                } catch (Exception ignored) {}
            }
            prefs().edit().putString(KEY_TREE, tree.toString()).remove(KEY_FILES).apply();
            ret.put("folder", folderName(tree));
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("Lift wasn't given access to that folder. Pick a different one.", e);
        }
    }

    @PluginMethod
    public void clearBackupFolder(PluginCall call) {
        Uri old = backupTree();
        if (old != null) {
            try {
                getContext().getContentResolver().releasePersistableUriPermission(old,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (Exception ignored) {}
        }
        prefs().edit().remove(KEY_TREE).remove(KEY_FILES).apply();
        call.resolve();
    }

    /** Writes (or overwrites) one backup file in the chosen folder and keeps only the newest "keep" files Lift made. */
    @PluginMethod
    public void writeBackup(PluginCall call) {
        String name = call.getString("name");
        String text = call.getString("text");
        int keep = Math.max(1, call.getInt("keep", 10));
        Uri tree = backupTree();
        if (name == null || text == null) { call.reject("Nothing to back up."); return; }
        if (tree == null || !stillGranted(tree)) {
            prefs().edit().remove(KEY_TREE).remove(KEY_FILES).apply();
            call.reject("The backup folder is no longer available. Choose a folder again in Settings.");
            return;
        }
        ContentResolver cr = getContext().getContentResolver();
        try {
            JSONObject files;
            try { files = new JSONObject(prefs().getString(KEY_FILES, "{}")); } catch (Exception e) { files = new JSONObject(); }

            boolean written = false;
            String existing = files.optString(name, "");
            if (!existing.isEmpty()) {
                try { writeText(Uri.parse(existing), text); written = true; }
                catch (Exception e) { files.remove(name); }   // the file was moved or deleted: make a new one
            }
            if (!written) {
                Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
                Uri created = DocumentsContract.createDocument(cr, parent, "application/json", name);
                if (created == null) throw new Exception("The folder didn't accept a new file.");
                writeText(created, text);
                files.put(name, created.toString());
            }

            // Names are lift-backup-YYYY-MM-DD.json, so sorting by name is oldest first.
            List<String> names = new ArrayList<>();
            for (Iterator<String> it = files.keys(); it.hasNext();) names.add(it.next());
            Collections.sort(names);
            while (names.size() > keep) {
                String oldest = names.remove(0);
                try { DocumentsContract.deleteDocument(cr, Uri.parse(files.optString(oldest, ""))); } catch (Exception ignored) {}
                files.remove(oldest);
            }
            prefs().edit().putString(KEY_FILES, files.toString()).apply();

            JSObject ret = new JSObject();
            ret.put("folder", folderName(tree));
            ret.put("name", name);
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("Lift couldn't write to the backup folder. Choose the folder again in Settings.", e);
        }
    }

    // ---------- System bars, links, back button ----------

    @PluginMethod
    public void setSystemBars(PluginCall call) {
        final String color = call.getString("color", "#F3E6C8");
        final boolean dark = Boolean.TRUE.equals(call.getBoolean("dark", false));
        final boolean immersive = Boolean.TRUE.equals(call.getBoolean("immersive", false));
        final Activity activity = getActivity();
        if (activity == null) { call.resolve(); return; }
        activity.runOnUiThread(() -> {
            try {
                Window w = activity.getWindow();
                int c = Color.parseColor(color);
                w.getDecorView().setBackgroundColor(c);
                if (Build.VERSION.SDK_INT < 35) {
                    w.setStatusBarColor(c);
                    w.setNavigationBarColor(c);
                }
                WindowInsetsControllerCompat ic = WindowCompat.getInsetsController(w, w.getDecorView());
                ic.setAppearanceLightStatusBars(!dark);
                ic.setAppearanceLightNavigationBars(!dark);
                if (immersive) {
                    ic.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    ic.hide(WindowInsetsCompat.Type.systemBars());
                } else {
                    ic.show(WindowInsetsCompat.Type.systemBars());
                }
            } catch (Exception ignored) {}
            call.resolve();
        });
    }

    @PluginMethod
    public void openUrl(PluginCall call) {
        String url = call.getString("url", "");
        if (url == null || !url.startsWith("https://")) { call.reject("Not a web link."); return; }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(i);
            call.resolve();
        } catch (Exception e) {
            call.reject("No browser found to open the link.", e);
        }
    }

    /** Back on the front page: leave Lift running in the background instead of closing it. */
    @PluginMethod
    public void minimize(PluginCall call) {
        Activity activity = getActivity();
        if (activity != null) activity.moveTaskToBack(true);
        call.resolve();
    }
}
