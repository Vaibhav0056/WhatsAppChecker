package com.edupulse.personal;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

final class MessageStore extends SQLiteOpenHelper {
    static final int TOPIC_MINIMUM = 12;
    private static MessageStore instance;
    private final AtomicLong revision = new AtomicLong();

    static synchronized MessageStore get(Context context) {
        if (instance == null) instance = new MessageStore(context.getApplicationContext());
        return instance;
    }

    private MessageStore(Context context) {
        super(context, "edupulse.db", null, 1);
        setWriteAheadLoggingEnabled(true);
    }

    long revision() {
        return revision.get();
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE conversations (id TEXT PRIMARY KEY, title TEXT NOT NULL, kind TEXT NOT NULL, "
                + "last_capture INTEGER NOT NULL, alerts INTEGER NOT NULL DEFAULT 0, "
                + "topics TEXT NOT NULL DEFAULT '[]', topic_count INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE messages (id INTEGER PRIMARY KEY AUTOINCREMENT, fingerprint TEXT UNIQUE NOT NULL, "
                + "conversation TEXT NOT NULL REFERENCES conversations(id) ON DELETE CASCADE, sender TEXT NOT NULL, "
                + "body TEXT NOT NULL, sent INTEGER NOT NULL, state TEXT NOT NULL DEFAULT 'pending', "
                + "severity INTEGER, risk TEXT, result TEXT)");
        db.execSQL("CREATE INDEX messages_by_conversation ON messages(conversation, sent)");
        db.execSQL("CREATE INDEX messages_by_state ON messages(state, id)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException("Missing database migration");
    }

    boolean capture(String fingerprint, String conversation, String title, String kind, String sender,
                    String message, long sent, long captured) {
        SQLiteDatabase db = getWritableDatabase();
        boolean inserted;
        db.beginTransaction();
        try {
            ContentValues group = new ContentValues();
            group.put("id", conversation);
            group.put("title", title);
            group.put("kind", kind);
            group.put("last_capture", captured);
            db.insertWithOnConflict("conversations", null, group, SQLiteDatabase.CONFLICT_IGNORE);

            ContentValues values = new ContentValues();
            values.put("fingerprint", hash(fingerprint));
            values.put("conversation", conversation);
            values.put("sender", sender);
            values.put("body", trim(message, 16384));
            values.put("sent", sent);
            inserted = db.insertWithOnConflict("messages", null, values, SQLiteDatabase.CONFLICT_IGNORE) != -1;
            if (inserted) {
                group.remove("id");
                db.update("conversations", group, "id=? AND last_capture<=?",
                        new String[]{conversation, Long.toString(captured)});
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        if (inserted) revision.incrementAndGet();
        return inserted;
    }

    static String trim(String text, int limit) {
        if (text.length() <= limit) return text;
        if (Character.isHighSurrogate(text.charAt(limit - 1))) limit--;
        return text.substring(0, limit);
    }

    private static String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return android.util.Base64.encodeToString(digest, android.util.Base64.NO_WRAP);
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    Cursor pending() {
        return getReadableDatabase().rawQuery("SELECT id, conversation, body FROM messages "
                + "WHERE state='pending' ORDER BY id LIMIT 1", null);
    }

    void saveResult(long id, JSONObject result) throws JSONException {
        ContentValues values = new ContentValues();
        values.put("state", "done");
        values.put("severity", result.getInt("message_severity"));
        values.put("risk", result.getString("traffic_light"));
        result.remove("message");
        values.put("result", result.toString());
        getWritableDatabase().update("messages", values, "id=?", new String[]{Long.toString(id)});
        revision.incrementAndGet();
    }

    void markFailed(long id) {
        ContentValues values = new ContentValues();
        values.put("state", "failed");
        getWritableDatabase().update("messages", values, "id=?", new String[]{Long.toString(id)});
        revision.incrementAndGet();
    }

    Cursor conversations() {
        return getReadableDatabase().rawQuery("SELECT c.id, c.title, c.kind, c.last_capture, "
                + "COUNT(m.id), COUNT(m.severity), COALESCE(SUM(m.risk='RED'),0), "
                + "COALESCE(SUM(m.risk='YELLOW'),0), COALESCE(SUM(m.state='failed'),0) "
                + "FROM conversations c LEFT JOIN messages m ON c.id=m.conversation "
                + "GROUP BY c.id ORDER BY c.last_capture DESC", null);
    }

    Cursor details(String id) {
        return getReadableDatabase().rawQuery("SELECT title, kind, last_capture, alerts, topics "
                + "FROM conversations WHERE id=?", new String[]{id});
    }

    Cursor stats(String id) {
        return getReadableDatabase().rawQuery("SELECT result, sent, severity, risk FROM messages "
                + "WHERE conversation=? AND state='done' ORDER BY sent DESC", new String[]{id});
    }

    Cursor recent(String id, boolean flaggedOnly) {
        String filter = flaggedOnly ? " AND risk IN ('RED','YELLOW')" : "";
        return getReadableDatabase().rawQuery("SELECT sender, body, sent, state, result, risk FROM messages "
                + "WHERE conversation=?" + filter + " ORDER BY sent DESC, id DESC LIMIT 50",
                new String[]{id});
    }

    void setAlerts(String id, boolean enabled) {
        ContentValues values = new ContentValues();
        values.put("alerts", enabled);
        getWritableDatabase().update("conversations", values, "id=?", new String[]{id});
    }

    String alertTitle(String id) {
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT title FROM conversations WHERE id=? AND alerts=1", new String[]{id})) {
            return cursor.moveToFirst() ? cursor.getString(0) : null;
        }
    }

    Cursor topicWork() {
        return getReadableDatabase().rawQuery("SELECT c.id, COUNT(m.id) AS analyzed "
                + "FROM conversations c JOIN messages m ON c.id=m.conversation AND m.state='done' "
                + "AND length(trim(m.body))>3 AND c.kind <> 'Unassigned' GROUP BY c.id "
                + "HAVING analyzed>=? AND analyzed-c.topic_count>=? "
                + "ORDER BY c.topic_count, c.last_capture DESC LIMIT 1",
                new String[]{Integer.toString(TOPIC_MINIMUM), Integer.toString(TOPIC_MINIMUM)});
    }

    JSONArray topicMessages(String id) {
        List<String> texts = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT body FROM messages WHERE conversation=? AND state='done' AND length(trim(body))>3 "
                + "ORDER BY sent DESC LIMIT 100", new String[]{id})) {
            while (cursor.moveToNext()) texts.add(trim(cursor.getString(0), 2048));
        }
        return new JSONArray(texts);
    }

    void saveTopics(String id, int count, JSONArray topics) {
        ContentValues values = new ContentValues();
        values.put("topic_count", count);
        values.put("topics", topics.toString());
        getWritableDatabase().update("conversations", values, "id=?", new String[]{id});
        revision.incrementAndGet();
    }

    void clear() {
        getWritableDatabase().delete("conversations", null, null);
        revision.incrementAndGet();
    }
}
