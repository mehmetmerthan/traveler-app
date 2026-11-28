package com.gezgin.media;

import java.nio.file.Path;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Selects the storage adapter. Only the local-disk adapter exists until the owner supplies a bucket (HUMAN_TODO). */
@Configuration(proxyBeanMethods = false)
class MediaStorageConfig {

    @Bean
    MediaStorage mediaStorage(MediaProperties properties) {
        return new LocalDiskMediaStorage(Path.of(properties.storage().directory()));
    }
}
