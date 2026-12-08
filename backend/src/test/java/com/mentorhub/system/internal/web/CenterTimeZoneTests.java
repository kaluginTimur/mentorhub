package com.mentorhub.system.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.mentorhub.MentorHubApplication;
import com.mentorhub.TestcontainersConfiguration;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Starts the whole application with every other required setting present, so that the center's time zone is the only
 * thing that can stop it. The test configuration file is left out, as it sets the time zone for every other test.
 */
@ExtendWith(OutputCaptureExtension.class)
class CenterTimeZoneTests {

    private static final List<String> OTHER_REQUIRED_SETTINGS = List.of(
            "--spring.config.location=optional:classpath:/application.yaml",
            "--server.port=0",
            "--spring.docker.compose.enabled=false",
            "--mentorhub.app-url=https://app.test",
            "--mentorhub.security.trusted-issuers[0].issuer-uri=https://issuer.test/realms/mentorhub",
            "--mentorhub.security.trusted-issuers[0].audience=mentorhub-api",
            "--mentorhub.security.trusted-issuers[0].jwk-set-uri=http://127.0.0.1:9/jwks",
            "--mentorhub.security.client.issuer-uri=https://issuer.test/realms/mentorhub",
            "--mentorhub.security.client.client-id=mentorhub-web");

    @Test
    @DisplayName("PLT-5.2 A missing or invalid time zone of the center stops the application")
    void aMissingOrInvalidTimeZoneStopsTheApplication(CapturedOutput output) {
        assertThat(start()).as("the application starts without a time zone").isNotNull();
        assertThat(output.getOut()).contains("APPLICATION FAILED TO START");
        assertThat(output.getOut()).containsAnyOf("mentorhub.center.time-zone", "mentorhub.center.timeZone");
    }

    @Test
    @DisplayName("PLT-5.2 An invalid time zone of the center stops the application")
    void anInvalidTimeZoneStopsTheApplication(CapturedOutput output) {
        assertThat(start("--mentorhub.center.time-zone=Mars/Olympus"))
                .as("the application starts with an invalid time zone")
                .isNotNull();
        assertThat(output.getOut()).contains("APPLICATION FAILED TO START");
        assertThat(output.getOut()).containsAnyOf("mentorhub.center.time-zone", "mentorhub.center.timeZone");
    }

    /** The failure of the start, or {@code null} when the application started, which is closed again. */
    private static @Nullable RuntimeException start(String... settings) {
        List<String> args = new ArrayList<>(OTHER_REQUIRED_SETTINGS);
        args.addAll(List.of(settings));
        SpringApplication.Running running = null;
        try {
            running = SpringApplication.from(MentorHubApplication::main)
                    .with(TestcontainersConfiguration.class)
                    .run(args.toArray(String[]::new));
            return null;
        } catch (RuntimeException e) {
            return e;
        } finally {
            if (running != null) {
                ((ConfigurableApplicationContext) running.getApplicationContext()).close();
            }
        }
    }
}
