package com.edupulse.personal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.Person;
import android.content.ComponentName;
import android.content.Context;
import android.database.Cursor;
import android.os.UserHandle;
import android.service.notification.StatusBarNotification;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

import java.net.InetAddress;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class NotificationPipelineTest {
    private Context context;
    private WhatsAppListener listener;
    private MessageStore store;

    @Before
    public void setup() {
        context = RuntimeEnvironment.getApplication();
        listener = Robolectric.buildService(WhatsAppListener.class).create().get();
        store = MessageStore.get(context);
        AppSettings.get(context).edit().putBoolean(AppSettings.ENABLED, true)
                .putLong(AppSettings.STARTED_AT, 100).commit();
    }

    @After
    public void cleanUp() {
        store.clear();
        store.close();
        ReflectionHelpers.setStaticField(MessageStore.class, "instance", null);
        AppSettings.get(context).edit().clear().commit();
    }

    @Test
    public void scoresOnlyTheMatchingGroupAndDeduplicatesNotificationUpdates() throws Exception {
        listener.onNotificationPosted(post("com.whatsapp", "group-a", "Class Parents", 1, "First message"), null);
        listener.onNotificationPosted(post("com.whatsapp", "group-b", "Class Parents", 2, "Other group"), null);
        listener.onNotificationPosted(post("com.whatsapp", "group-a", "Class Parents", 1, "First message"), null);
        listener.onNotificationPosted(post("com.whatsapp", "group-a", "Class Parents Updated", 1,
                "First message", "Second message"), null);
        listener.onNotificationPosted(post("com.whatsapp", null, "Same visible name", 3, "Unknown group"), null);
        listener.onNotificationPosted(post("com.whatsapp", null, "Another visible name", 4, "Another unknown"), null);

        try (Cursor pending = store.pending()) {
            assertTrue(pending.moveToFirst());
            assertEquals("com.whatsapp:group-a", pending.getString(1));
            store.saveResult(pending.getLong(0), new JSONObject()
                    .put("message_severity", 83).put("traffic_light", "RED"));
        }
        try (Cursor groups = store.conversations()) {
            assertEquals(3, groups.getCount());
            while (groups.moveToNext()) {
                switch (groups.getString(0)) {
                    case "com.whatsapp:group-a":
                        assertEquals("Class Parents Updated", groups.getString(1));
                        assertEquals(2, groups.getInt(4));
                        assertEquals(1, groups.getInt(5));
                        assertEquals(1, groups.getInt(6));
                        break;
                    case "com.whatsapp:group-b":
                        assertEquals(1, groups.getInt(4));
                        assertEquals(0, groups.getInt(6));
                        break;
                    case "unassigned":
                        assertEquals(2, groups.getInt(4));
                        assertEquals(0, groups.getInt(6));
                        break;
                    default:
                        throw new AssertionError("Unexpected conversation " + groups.getString(0));
                }
            }
        }
    }

    @Test
    public void skipsOtherApplicationsSummariesAndMessagesBeforeOptIn() {
        listener.onNotificationPosted(post("com.example.other", "group-a", "Class Parents", 1, "Ignore me"), null);
        StatusBarNotification summary = post("com.whatsapp", "group-a", "Class Parents", 1, "Grouped summary");
        summary.getNotification().flags |= Notification.FLAG_GROUP_SUMMARY;
        listener.onNotificationPosted(summary, null);
        AppSettings.get(context).edit().putLong(AppSettings.STARTED_AT, 500).commit();
        listener.onNotificationPosted(post("com.whatsapp", "group-a", "Class Parents", 1, "Old message"), null);
        try (Cursor pending = store.pending()) {
            assertFalse(pending.moveToFirst());
        }
    }

    @Test
    public void retriesQueuedTextAndAlertsOnlyForTheEnabledGroup() throws Exception {
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        shadowOf(notifications).setNotificationListenerAccessGranted(
                new ComponentName(context, WhatsAppListener.class), true);
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);

        try (MockWebServer server = new MockWebServer()) {
            server.start(InetAddress.getByName("127.0.0.1"), 0);
            server.enqueue(new MockResponse().setResponseCode(503));
            for (int message = 0; message < 2; message++) {
                server.enqueue(new MockResponse().setBody("{\"message_severity\":85,\"traffic_light\":\"RED\"}"));
            }
            AppSettings.get(context).edit().putString(AppSettings.URL,
                            "http://127.0.0.1:" + server.getPort())
                    .putString(AppSettings.TOKEN, "test-key").commit();
            listener.onNotificationPosted(post("com.whatsapp", "group-a", "Parents", 1, "First"), null);
            listener.onNotificationPosted(post("com.whatsapp", "group-b", "Staff", 2, "Second"), null);
            store.setAlerts("com.whatsapp:group-b", true);

            AnalysisJob job = Robolectric.buildService(AnalysisJob.class).create().get();
            assertTrue(CompletableFuture.supplyAsync(() -> job.process(null)).get(10, TimeUnit.SECONDS));
            try (Cursor pending = store.pending()) {
                assertTrue(pending.moveToFirst());
                assertEquals("com.whatsapp:group-a", pending.getString(1));
            }
            assertFalse(CompletableFuture.supplyAsync(() -> job.process(null)).get(10, TimeUnit.SECONDS));
            try (Cursor pending = store.pending()) {
                assertFalse(pending.moveToFirst());
            }
            assertEquals(3, server.getRequestCount());
            server.takeRequest();
            server.takeRequest();
            RecordedRequest last = server.takeRequest();
            assertEquals("/mobile/analyze-message", last.getPath());
            JSONObject payload = new JSONObject(last.getBody().readUtf8());
            assertEquals(1, payload.length());
            assertEquals("Second", payload.getString("message"));
            assertEquals(1, notifications.getActiveNotifications().length);
            assertEquals("com.whatsapp:group-b", notifications.getActiveNotifications()[0].getTag());
        }
    }

    private StatusBarNotification post(String source, String id, String title, int notificationId,
                                       String... texts) {
        Person self = new Person.Builder().setName("Me").setKey("local").build();
        Person sender = new Person.Builder().setName("Parent").setKey("parent").build();
        Notification.MessagingStyle messages = new Notification.MessagingStyle(self)
                .setConversationTitle(title).setGroupConversation(true);
        for (int index = 0; index < texts.length; index++) {
            messages.addMessage(texts[index], 200 + index, sender);
        }
        Notification.Builder notification = new Notification.Builder(context, "source")
                .setStyle(messages).setSmallIcon(android.R.drawable.ic_dialog_info);
        if (id != null) notification.setShortcutId(id);
        return new StatusBarNotification(source, source, notificationId, null, 123, 1, 0,
                notification.build(), UserHandle.getUserHandleForUid(123), 300);
    }
}
