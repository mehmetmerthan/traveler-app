package com.gezgin.common.dev;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.IntegrationTestBase;
import com.gezgin.support.MutableClock;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.RequestMappingInfoHandlerMapping;

/**
 * Outside the {@code dev} profile (the {@code test} profile here, which has no {@code dev} configuration) the clock control does not
 * exist: no bean, no mapping, and the path answers exactly like any other unknown path, even for an administrator.
 */
class DevClockAbsentIT extends IntegrationTestBase {

    @Autowired
    ApplicationContext context;

    private int status(String method, String path, String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl() + path))
                .header("Content-Type", "application/json");
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        request.method(method, HttpRequest.BodyPublishers.ofString("{\"reset\":true}", StandardCharsets.UTF_8));
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    @Test
    void noDevelopmentBeanExists() {
        assertThat(context.getBeanNamesForType(DevClock.class)).isEmpty();
        assertThat(context.getBeanNamesForType(DevClockController.class)).isEmpty();
        assertThat(context.getBeansOfType(Clock.class).values()).noneMatch(DevClock.class::isInstance);
        assertThat(context.getBean(Clock.class)).isInstanceOf(MutableClock.class);
        assertThat(context.getBeanDefinitionNames()).noneMatch(name -> name.toLowerCase().contains("devjobs"));
    }

    @Test
    void noRequestMappingStartsWithDev() {
        for (var mapping : context.getBeansOfType(RequestMappingInfoHandlerMapping.class).values()) {
            for (Object key : mapping.getHandlerMethods().keySet()) {
                if (key instanceof RequestMappingInfo info && info.getPathPatternsCondition() != null) {
                    assertThat(info.getPathPatternsCondition().getPatternValues()).noneMatch(p -> p.startsWith("/dev"));
                }
            }
        }
    }

    @Test
    void theDevelopmentPathsAnswerLikeAnyUnknownPathEvenForAnAdministrator() throws Exception {
        String admin = createSignedInUser("ADMIN").accessToken();
        for (String path : new String[] {"/dev/clock", "/dev/jobs/run"}) {
            for (String method : new String[] {"GET", "POST"}) {
                int unknown = status(method, "/dev/not-a-path", admin);
                assertThat(status(method, path, admin)).as(method + " " + path + " as an administrator").isEqualTo(unknown);
                assertThat(status(method, path, null)).as(method + " " + path + " anonymous")
                        .isEqualTo(status(method, "/dev/not-a-path", null));
            }
        }
        assertThat(status("GET", "/dev/clock", admin)).isIn(401, 403, 404);
    }
}
