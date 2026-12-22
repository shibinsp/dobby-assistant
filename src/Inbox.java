package app.uprex.dobby;

import android.app.Notification;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.Locale;

public class Inbox extends NotificationListenerService {
    /** The connected service, while Android allows notification access. */
    static volatile Inbox live;
    @Override public void onListenerConnected() {live=this;}
    @Override public void onListenerDisconnected() {live=null;}
    @Override public void onDestroy() {live=null;super.onDestroy();}
    @Override public void onNotificationPosted(StatusBarNotification item) {
        if(!"com.google.android.gm".equals(item.getPackageName())) return;
        Notification note=item.getNotification();
        if((note.flags & Notification.FLAG_GROUP_SUMMARY)!=0) return;
        String subject=String.valueOf(note.extras.getCharSequence(Notification.EXTRA_TEXT,"")).trim();
        if(subject.isEmpty() || subject.toLowerCase(Locale.ROOT).matches("(?s).*(verification code|otp|passcode|one.time password).*")) return;
        if(subject.length()>220) subject=subject.substring(0,220);
        Memory db=new Memory(this);
        if(!db.store.getBoolean("inbox",false)) return;
        db.add("Mail · "+subject,0,false);
    }
}
