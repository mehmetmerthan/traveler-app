package com.gezgin.notification;

import com.gezgin.common.i18n.Language;

/**
 * The text of a push message in the recipient's language (BR-15.6, SET-1). The in-app list sends no text (BR-15.3); a push
 * has to carry some, because the operating system shows it. The text names the actor by first name and never quotes content
 * (a comment or a caption), because a lock screen is public.
 */
final class PushTexts {

    /** Title and body of one message. */
    record Text(String title, String body) {}

    private PushTexts() {}

    /** @param actorName the first name of the actor, or null for the types without an actor */
    static Text of(NotificationType type, Language language, String actorName) {
        boolean tr = language != Language.EN;
        String who = actorName == null || actorName.isBlank() ? (tr ? "Biri" : "Someone") : actorName.strip();
        return switch (type) {
            case NEW_FOLLOWER -> tr ? new Text("Yeni takipçi", who + " seni takip etmeye başladı")
                    : new Text("New follower", who + " started following you");
            case FOLLOW_REQUEST -> tr ? new Text("Takip isteği", who + " seni takip etmek istiyor")
                    : new Text("Follow request", who + " wants to follow you");
            case FOLLOW_REQUEST_ACCEPTED -> tr ? new Text("Takip isteğin kabul edildi", who + " takip isteğini kabul etti")
                    : new Text("Follow request accepted", who + " accepted your follow request");
            case CHECKIN_LIKED -> tr ? new Text("Yeni beğeni", who + " check-in'ini beğendi")
                    : new Text("New like", who + " liked your check-in");
            case CHECKIN_COMMENTED -> tr ? new Text("Yeni yorum", who + " check-in'ine yorum yaptı")
                    : new Text("New comment", who + " commented on your check-in");
            case BADGE_EARNED -> tr ? new Text("Yeni rozet", "Yeni bir rozet kazandın")
                    : new Text("New badge", "You earned a new badge");
            case CHALLENGE_COMPLETED -> tr ? new Text("Görev tamamlandı", "Bir görevi tamamladın")
                    : new Text("Challenge completed", "You completed a challenge");
            case MONTHLY_CHAMPION -> tr ? new Text("Ayın şampiyonu", "Geçen ayın şampiyonlarından birisin")
                    : new Text("Monthly champion", "You are one of last month's champions");
        };
    }
}
