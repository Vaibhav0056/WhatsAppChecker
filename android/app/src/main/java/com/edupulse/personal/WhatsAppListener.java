package com.edupulse.personal;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.Person;
import android.content.SharedPreferences;
import android.content.pm.ShortcutInfo;
import android.os.Build;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class WhatsAppListener extends NotificationListenerService {
    @Override
    public void onNotificationPosted(StatusBarNotification posted, RankingMap rankings) {
        String source = posted.getPackageName();
        if (!source.equals("com.whatsapp") && !source.equals("com.whatsapp.w4b")) return;
        SharedPreferences settings = AppSettings.get(this);
        if (!settings.getBoolean(AppSettings.ENABLED, false)) return;
        Notification notification = posted.getNotification();
        if (notification.extras == null || (notification.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;

        Parcelable[] bundles = notification.extras.getParcelableArray(Notification.EXTRA_MESSAGES);
        if (bundles == null) return;
        List<Notification.MessagingStyle.Message> messages =
                Notification.MessagingStyle.Message.getMessagesFromBundleArray(bundles);
        if (messages.isEmpty()) return;

        String title = text(notification.extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE));
        boolean group = notification.extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION);
        if (title.isEmpty()) title = text(notification.extras.getCharSequence(Notification.EXTRA_TITLE));
        String shortcut = conversationId(notification, posted.getKey(), rankings);
        String conversation = shortcut.isEmpty() ? "unassigned" : source + ":" + shortcut;
        if (conversation.equals("unassigned")) title = "Unassigned";
        if (title.isEmpty()) title = "WhatsApp conversation";
        String kind = conversation.equals("unassigned") ? "Unassigned" : group ? "Group" : "Direct chat";
        long startedAt = settings.getLong(AppSettings.STARTED_AT, Long.MAX_VALUE);
        Person ownUser = notification.extras.getParcelable(Notification.EXTRA_MESSAGING_PERSON);
        Map<String, Integer> occurrences = new HashMap<>();
        MessageStore store = MessageStore.get(this);
        boolean inserted = false;
        for (Notification.MessagingStyle.Message message : messages) {
            String body = text(message.getText());
            Person person = message.getSenderPerson();
            String senderKey = personKey(person);
            if (person == null || senderKey.equals(personKey(ownUser)) || body.isEmpty()
                    || message.getDataUri() != null) continue;
            long timestamp = message.getTimestamp();
            if (timestamp > 0 && timestamp < startedAt) continue;
            long captured = posted.getPostTime();
            if (captured < startedAt) continue;
            String scope = conversation.equals("unassigned") ? posted.getKey() : conversation;
            String base = scope + "\u001f" + senderKey + "\u001f" + timestamp + "\u001f" + body;
            if (timestamp <= 0) base += "\u001f" + posted.getKey();
            int occurrence = occurrences.getOrDefault(base, 0) + 1;
            occurrences.put(base, occurrence);
            inserted |= store.capture(base + "\u001f" + occurrence, conversation, title,
                    kind, text(person.getName()), body, timestamp > 0 ? timestamp : captured, captured);
        }
        if (inserted) AnalysisJob.schedule(this);
    }

    @Override
    public void onListenerConnected() {
        AnalysisJob.schedule(this);
    }

    private static String conversationId(Notification notification, String key, RankingMap rankings) {
        Ranking ranking = new Ranking();
        if (rankings != null && rankings.getRanking(key, ranking)) {
            if (Build.VERSION.SDK_INT >= 31) {
                ShortcutInfo shortcut = ranking.getConversationShortcutInfo();
                if (shortcut != null) return shortcut.getId();
            }
            NotificationChannel channel = ranking.getChannel();
            if (channel != null && channel.getConversationId() != null) return channel.getConversationId();
        }
        return text(notification.getShortcutId());
    }

    private static String personKey(Person person) {
        if (person == null) return "";
        if (person.getKey() != null) return person.getKey();
        if (person.getUri() != null) return person.getUri();
        return text(person.getName());
    }

    private static String text(CharSequence value) {
        return value == null ? "" : value.toString().trim();
    }
}
