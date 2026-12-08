package com.mentorhub.system.internal.center;

import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The application's only source of the current date and time, in the center's time zone (decision 0008). */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(CenterProperties.class)
class CenterClockConfiguration {

    @Bean
    Clock centerClock(CenterProperties center) {
        return Clock.system(center.timeZone());
    }
}
