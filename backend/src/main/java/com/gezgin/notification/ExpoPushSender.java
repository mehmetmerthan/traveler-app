package com.gezgin.notification;

import com.gezgin.notification.PushOutcome.Status;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The Expo push service adapter (D-014). Shapes of the current documentation (docs.expo.dev, "Send notifications with the
 * Expo Push Service"): {@code POST /--/api/v2/push/send} with a JSON array of at most 100 messages
 * ({@code to}, {@code title}, {@code body}, {@code data}, {@code sound}, {@code priority}); the optional access token of
 * enhanced push security is a bearer token; a 200 answer is {@code {"data": [ticket, ...]}} in message order, a ticket being
 * {@code {"status":"ok","id":...}} or an error ticket with {@code message} and {@code details.error} such as
 * {@code DeviceNotRegistered}; a 4xx or 5xx answer is {@code {"errors":[{"code","message"}]}}. Receipts (the later delivery
 * check) are not polled.
 *
 * <p>Nothing here throws for a remote problem: a failed batch gives {@code FAILED} for each of its messages. Logs carry
 * counts and error codes, never a token, a text or the access token.
 */
class ExpoPushSender implements PushSender {

    static final String SEND_PATH = "/--/api/v2/push/send";
    static final int MAX_BATCH = 100;

    private static final Logger LOG = LoggerFactory.getLogger(ExpoPushSender.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final RestClient client;
    private final String accessToken;

    /** @param client a client whose base URL is the Expo origin; {@code accessToken} may be null or blank */
    ExpoPushSender(RestClient client, String accessToken) {
        this.client = client;
        this.accessToken = accessToken == null || accessToken.isBlank() ? null : accessToken;
    }

    @Override
    public List<PushOutcome> send(List<PushMessage> messages) {
        List<PushOutcome> outcomes = new ArrayList<>();
        for (int from = 0; from < messages.size(); from += MAX_BATCH) {
            List<PushMessage> batch = messages.subList(from, Math.min(from + MAX_BATCH, messages.size()));
            outcomes.addAll(sendBatch(batch));
        }
        return outcomes;
    }

    private List<PushOutcome> sendBatch(List<PushMessage> batch) {
        try {
            RestClient.RequestBodySpec request = client.post().uri(SEND_PATH)
                    .contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON);
            if (accessToken != null) {
                request = request.headers(headers -> headers.setBearerAuth(accessToken));
            }
            String answer = request.body(JSON.writeValueAsString(body(batch))).retrieve().body(String.class);
            return parse(batch, answer);
        } catch (RuntimeException e) {
            // HTTP errors, timeouts and unreadable answers. The text of the exception may echo the request: log the type only.
            LOG.warn("Expo push request failed ({})", e.getClass().getSimpleName());
            return failed(batch);
        }
    }

    static List<Map<String, Object>> body(List<PushMessage> batch) {
        List<Map<String, Object>> body = new ArrayList<>();
        for (PushMessage message : batch) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("to", message.token());
            entry.put("title", message.title());
            entry.put("body", message.body());
            entry.put("data", message.data());
            entry.put("sound", "default");
            entry.put("priority", "high");
            body.add(entry);
        }
        return body;
    }

    /** Maps the tickets of an answer to outcomes; a missing or malformed ticket is {@code FAILED}. */
    static List<PushOutcome> parse(List<PushMessage> batch, String answer) {
        JsonNode tickets = JSON.readTree(answer).path("data");
        if (!tickets.isArray()) {
            LOG.warn("Expo push answer has no tickets");
            return failed(batch);
        }
        List<PushOutcome> outcomes = new ArrayList<>();
        for (int i = 0; i < batch.size(); i++) {
            String token = batch.get(i).token();
            JsonNode ticket = tickets.path(i);
            String status = ticket.path("status").asString("");
            if ("ok".equals(status)) {
                outcomes.add(new PushOutcome(token, Status.SENT));
            } else if ("error".equals(status)) {
                String error = ticket.path("details").path("error").asString("");
                if ("DeviceNotRegistered".equals(error)) {
                    outcomes.add(new PushOutcome(token, Status.DEVICE_NOT_REGISTERED));
                } else {
                    LOG.warn("Expo push ticket error ({})", error.isEmpty() ? "unknown" : error);
                    outcomes.add(new PushOutcome(token, Status.FAILED));
                }
            } else {
                outcomes.add(new PushOutcome(token, Status.FAILED));
            }
        }
        return outcomes;
    }

    private static List<PushOutcome> failed(List<PushMessage> batch) {
        return batch.stream().map(m -> new PushOutcome(m.token(), Status.FAILED)).toList();
    }
}
