package com.gezgin.notification;

import java.net.http.HttpClient;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Chooses the {@link PushSender} adapter by {@code gezgin.push.sender}: {@code log} (the default, and the only one dev and
 * tests use) or {@code expo}. Any other value stops the start-up, because a misspelled switch must not silently mean "off".
 */
@Configuration(proxyBeanMethods = false)
class PushConfig {

    @Bean
    PushExecutor pushExecutor(PushProperties properties) {
        Executor executor = properties.async() ? Executors.newVirtualThreadPerTaskExecutor() : Runnable::run;
        return executor::execute;
    }

    private static final Logger LOG = LoggerFactory.getLogger(PushConfig.class);

    @Bean
    PushSender pushSender(PushProperties properties) {
        switch (properties.sender().strip().toLowerCase(java.util.Locale.ROOT)) {
            case "log":
                return new LoggingPushSender();
            case "expo":
                LOG.info("Push sender: Expo push service");
                PushProperties.Expo expo = properties.expo();
                HttpClient http = HttpClient.newBuilder().connectTimeout(expo.connectTimeout()).build();
                JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
                factory.setReadTimeout(expo.readTimeout());
                RestClient client = RestClient.builder().baseUrl(expo.baseUrl()).requestFactory(factory).build();
                return new ExpoPushSender(client, expo.accessToken());
            default:
                throw new IllegalStateException("gezgin.push.sender must be 'log' or 'expo'");
        }
    }
}
