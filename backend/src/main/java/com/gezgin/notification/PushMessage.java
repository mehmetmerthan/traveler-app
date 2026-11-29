package com.gezgin.notification;

import java.util.Map;

/**
 * One push message to one device.
 *
 * @param token the Expo push token of the device
 * @param title localized title
 * @param body localized body
 * @param data string data for the app (the contract: {@code notificationId} and {@code type})
 */
public record PushMessage(String token, String title, String body, Map<String, String> data) {

    @Override
    public String toString() {
        return "PushMessage[...]";
    }
}
