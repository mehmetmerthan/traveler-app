package com.gezgin.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables {@code @Scheduled} jobs (the media cleanup of BR-17.3; later the challenge and leaderboard jobs). */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class SchedulingConfig {}
