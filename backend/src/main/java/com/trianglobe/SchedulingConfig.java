package com.trianglobe;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Switches on Spring's scheduler for @Scheduled methods: a timer thread inside
 * the running app, no extra process (spec 003, sample puzzle top-up).
 */
@Configuration
@EnableScheduling
class SchedulingConfig {
}
