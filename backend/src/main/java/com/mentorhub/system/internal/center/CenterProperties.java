package com.mentorhub.system.internal.center;

import jakarta.validation.constraints.NotNull;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param timeZone the center's time zone, an IANA id (decision 0008). Required: startup fails without a valid one
 */
@ConfigurationProperties("mentorhub.center")
@Validated
public record CenterProperties(@NotNull ZoneId timeZone) {}
