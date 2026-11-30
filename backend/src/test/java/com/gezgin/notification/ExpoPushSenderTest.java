package com.gezgin.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.gezgin.notification.PushOutcome.Status;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * The Expo adapter against the documented request and response shapes (docs.expo.dev, "Send notifications with the Expo
 * Push Service"). No network: a mock server stands in for exp.host.
 */
class ExpoPushSenderTest {

    private static final String URL = "https://exp.example.test/--/api/v2/push/send";
    private static final String OK_ONE = "{\"data\":[{\"status\":\"ok\",\"id\":\"1\"}]}";

    private final RestClient.Builder builder = RestClient.builder().baseUrl("https://exp.example.test");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

    private static PushMessage message(String token) {
        return new PushMessage(token, "Title", "Body", Map.of("notificationId", "n-1", "type", "NEW_FOLLOWER"));
    }

    private ExpoPushSender sender(String accessToken) {
        return new ExpoPushSender(builder.build(), accessToken);
    }

    @Test
    void sendsOneJsonArrayWithTheDocumentedFieldsAndReadsAnOkTicket() {
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.POST))
                .andExpect(header("Content-Type", MediaType.APPLICATION_JSON_VALUE))
                .andExpect(header("Accept", MediaType.APPLICATION_JSON_VALUE))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].to").value("ExponentPushToken[a]"))
                .andExpect(jsonPath("$[0].title").value("Title"))
                .andExpect(jsonPath("$[0].body").value("Body"))
                .andExpect(jsonPath("$[0].data.notificationId").value("n-1"))
                .andExpect(jsonPath("$[0].data.type").value("NEW_FOLLOWER"))
                .andExpect(jsonPath("$[0].sound").value("default"))
                .andExpect(jsonPath("$[0].priority").value("high"))
                .andRespond(withSuccess("{\"data\":[{\"status\":\"ok\",\"id\":\"receipt-1\"}]}", MediaType.APPLICATION_JSON));

        List<PushOutcome> outcomes = sender(null).send(List.of(message("ExponentPushToken[a]")));

        assertThat(outcomes).containsExactly(new PushOutcome("ExponentPushToken[a]", Status.SENT, "receipt-1"));
        server.verify();
    }

    @Test
    void sendsNoAuthorizationHeaderWithoutAnAccessTokenAndABearerHeaderWithOne() {
        server.expect(requestTo(URL)).andExpect(request -> assertThat(request.getHeaders().get("Authorization")).isNull())
                .andRespond(withSuccess(OK_ONE, MediaType.APPLICATION_JSON));
        sender("  ").send(List.of(message("ExponentPushToken[a]")));
        server.verify();

        server.reset();
        server.expect(requestTo(URL)).andExpect(header("Authorization", "Bearer secret-access-token"))
                .andRespond(withSuccess(OK_ONE, MediaType.APPLICATION_JSON));
        sender("secret-access-token").send(List.of(message("ExponentPushToken[a]")));
        server.verify();
    }

    @Test
    void aTicketErrorIsAFailureAndDeviceNotRegisteredIsReportedAsGone() {
        String answer = """
                {"data":[
                  {"status":"ok","id":"r1"},
                  {"status":"error","message":"The device is gone","details":{"error":"DeviceNotRegistered"}},
                  {"status":"error","message":"Too big","details":{"error":"MessageTooBig"}},
                  {"status":"error","message":"No details"}]}""";
        server.expect(requestTo(URL)).andRespond(withSuccess(answer, MediaType.APPLICATION_JSON));

        List<PushOutcome> outcomes = sender(null).send(List.of(message("ExponentPushToken[1]"),
                message("ExponentPushToken[2]"), message("ExponentPushToken[3]"), message("ExponentPushToken[4]")));

        assertThat(outcomes).containsExactly(
                new PushOutcome("ExponentPushToken[1]", Status.SENT, "r1"),
                new PushOutcome("ExponentPushToken[2]", Status.DEVICE_NOT_REGISTERED),
                new PushOutcome("ExponentPushToken[3]", Status.FAILED),
                new PushOutcome("ExponentPushToken[4]", Status.FAILED));
    }

    @Test
    void anHttpErrorFailsTheWholeBatchWithoutThrowing() {
        server.expect(requestTo(URL)).andRespond(withServerError());

        List<PushOutcome> outcomes = sender(null).send(List.of(message("ExponentPushToken[1]"), message("ExponentPushToken[2]")));

        assertThat(outcomes).extracting(PushOutcome::status).containsExactly(Status.FAILED, Status.FAILED);
    }

    @Test
    void aRequestLevelErrorBodyFailsTheBatch() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).contentType(MediaType.APPLICATION_JSON)
                .body("{\"errors\":[{\"code\":\"TOO_MANY_REQUESTS\",\"message\":\"slow down\"}]}"));

        List<PushOutcome> outcomes = sender(null).send(List.of(message("ExponentPushToken[1]")));

        assertThat(outcomes).extracting(PushOutcome::status).containsExactly(Status.FAILED);
    }

    @Test
    void anUnreadableOrIncompleteAnswerFailsTheMessages() {
        server.expect(requestTo(URL)).andRespond(withSuccess("not json", MediaType.APPLICATION_JSON));
        assertThat(sender(null).send(List.of(message("ExponentPushToken[1]"))))
                .extracting(PushOutcome::status).containsExactly(Status.FAILED);

        server.reset();
        server.expect(requestTo(URL)).andRespond(withSuccess(OK_ONE, MediaType.APPLICATION_JSON));
        // Two messages, one ticket: the missing ticket is a failure, never a silent success.
        assertThat(sender(null).send(List.of(message("ExponentPushToken[1]"), message("ExponentPushToken[2]"))))
                .extracting(PushOutcome::status).containsExactly(Status.SENT, Status.FAILED);

        server.reset();
        server.expect(requestTo(URL)).andRespond(withSuccess("{\"errors\":[]}", MediaType.APPLICATION_JSON));
        assertThat(sender(null).send(List.of(message("ExponentPushToken[1]"))))
                .extracting(PushOutcome::status).containsExactly(Status.FAILED);
    }

    @Test
    void messagesAreSentInBatchesOfAtMost100AndOneFailedBatchDoesNotStopTheOthers() {
        List<PushMessage> messages = new ArrayList<>();
        for (int i = 0; i < 250; i++) {
            messages.add(message("ExponentPushToken[" + i + "]"));
        }
        server.expect(requestTo(URL)).andExpect(jsonPath("$.length()").value(100))
                .andRespond(withSuccess(tickets(100), MediaType.APPLICATION_JSON));
        server.expect(requestTo(URL)).andExpect(jsonPath("$.length()").value(100)).andRespond(withServerError());
        server.expect(requestTo(URL)).andExpect(jsonPath("$.length()").value(50))
                .andRespond(withSuccess(tickets(50), MediaType.APPLICATION_JSON));

        List<PushOutcome> outcomes = sender(null).send(messages);

        assertThat(outcomes).hasSize(250);
        assertThat(outcomes.subList(0, 100)).extracting(PushOutcome::status).containsOnly(Status.SENT);
        assertThat(outcomes.subList(100, 200)).extracting(PushOutcome::status).containsOnly(Status.FAILED);
        assertThat(outcomes.subList(200, 250)).extracting(PushOutcome::status).containsOnly(Status.SENT);
        assertThat(outcomes.get(249).token()).isEqualTo("ExponentPushToken[249]");
        server.verify();
    }

    @Test
    void theSecretsAndTextsStayOutOfToString() {
        PushProperties.Expo expo = new PushProperties.Expo("https://exp.host", "secret-access-token",
                Duration.ofSeconds(1), Duration.ofSeconds(1));

        assertThat(expo.toString()).doesNotContain("secret-access-token");
        assertThat(message("ExponentPushToken[a]").toString()).doesNotContain("ExponentPushToken").doesNotContain("Title");
    }

    private static final String RECEIPTS_URL = "https://exp.example.test/--/api/v2/push/getReceipts";

    @Test
    void receiptsAreAskedByIdAndMappedToStatuses_missingIdsAreNotReady() {
        server.expect(requestTo(RECEIPTS_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.ids.length()").value(4))
                .andExpect(jsonPath("$.ids[0]").value("a"))
                .andRespond(withSuccess("""
                        {"data":{
                          "a":{"status":"ok"},
                          "b":{"status":"error","message":"gone","details":{"error":"DeviceNotRegistered"}},
                          "c":{"status":"error","message":"x","details":{"error":"MessageRateExceeded"}}}}""",
                        MediaType.APPLICATION_JSON));

        assertThat(sender(null).receipts(List.of("a", "b", "c", "d"))).containsOnly(
                Map.entry("a", Status.SENT), Map.entry("b", Status.DEVICE_NOT_REGISTERED), Map.entry("c", Status.FAILED));
        server.verify();
    }

    @Test
    void receiptsCarryTheAccessTokenAndAFailedRequestIsEmptyWithoutThrowing() {
        server.expect(requestTo(RECEIPTS_URL)).andExpect(header("Authorization", "Bearer tkn"))
                .andRespond(withServerError());

        assertThat(sender("tkn").receipts(List.of("a"))).isEmpty();
        server.verify();
    }

    @Test
    void receiptsAreRequestedInBatchesOfAtMost1000() {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 1500; i++) {
            ids.add("id" + i);
        }
        server.expect(requestTo(RECEIPTS_URL)).andExpect(jsonPath("$.ids.length()").value(1000))
                .andRespond(withSuccess("{\"data\":{}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(RECEIPTS_URL)).andExpect(jsonPath("$.ids.length()").value(500))
                .andRespond(withSuccess("{\"data\":{}}", MediaType.APPLICATION_JSON));

        assertThat(sender(null).receipts(ids)).isEmpty();
        server.verify();
    }

    private static String tickets(int count) {
        StringBuilder json = new StringBuilder("{\"data\":[");
        for (int i = 0; i < count; i++) {
            json.append(i == 0 ? "" : ",").append("{\"status\":\"ok\",\"id\":\"r").append(i).append("\"}");
        }
        return json.append("]}").toString();
    }
}
