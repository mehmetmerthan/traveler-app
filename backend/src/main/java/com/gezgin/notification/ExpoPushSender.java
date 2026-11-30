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
 * {@code DeviceNotRegistered}; a 4xx or 5xx answer is {@code {"errors":[{"code","message"}]}}. Receipts: {@code POST /--/api/v2/push/getReceipts} with {@code {"ids":[...]}} (at most 1000)
 * answers {@code {"data":{"<id>":{"status":"ok"}|{"status":"error",...}}}}; an id without a receipt is omitted (not ready yet,
 * receipts live 24 hours).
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
                String id = ticket.path("id").asString("");
                outcomes.add(new PushOutcome(token, Status.SENT, id.isBlank() ? null : id));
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

    static final String RECEIPTS_PATH = "/--/api/v2/push/getReceipts";
    static final int MAX_RECEIPTS = 1000;

    @Override
    public Map<String, Status> receipts(List<String> receiptIds) {
        Map<String, Status> result = new LinkedHashMap<>();
        for (int from = 0; from < receiptIds.size(); from += MAX_RECEIPTS) {
            List<String> batch = receiptIds.subList(from, Math.min(from + MAX_RECEIPTS, receiptIds.size()));
            try {
                RestClient.RequestBodySpec request = client.post().uri(RECEIPTS_PATH)
                        .contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON);
                if (accessToken != null) {
                    request = request.headers(headers -> headers.setBearerAuth(accessToken));
                }
                String answer = request.body(JSON.writeValueAsString(Map.of("ids", batch))).retrieve().body(String.class);
                result.putAll(parseReceipts(answer));
            } catch (RuntimeException e) {
                // The ids stay pending and are asked again at the next run. Log the type only.
                LOG.warn("Expo receipts request failed ({})", e.getClass().getSimpleName());
            }
        }
        return result;
    }

    /** Maps the receipts of an answer by id; an entry without a known status is {@code FAILED}. */
    static Map<String, Status> parseReceipts(String answer) {
        JsonNode data = JSON.readTree(answer).path("data");
        Map<String, Status> result = new LinkedHashMap<>();
        if (!data.isObject()) {
            return result;
        }
        for (var entry : data.properties()) {
            JsonNode receipt = entry.getValue();
            String status = receipt.path("status").asString("");
            if ("ok".equals(status)) {
                result.put(entry.getKey(), Status.SENT);
            } else if ("DeviceNotRegistered".equals(receipt.path("details").path("error").asString(""))) {
                result.put(entry.getKey(), Status.DEVICE_NOT_REGISTERED);
            } else {
                LOG.warn("Expo push receipt error ({})", receipt.path("details").path("error").asString("unknown"));
                result.put(entry.getKey(), Status.FAILED);
            }
        }
        return result;
    }

    private static List<PushOutcome> failed(List<PushMessage> batch) {
        return batch.stream().map(m -> new PushOutcome(m.token(), Status.FAILED)).toList();
    }
}
