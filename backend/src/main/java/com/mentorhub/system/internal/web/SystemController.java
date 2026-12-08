package com.mentorhub.system.internal.web;

import com.mentorhub.api.SystemApi;
import com.mentorhub.api.model.ClientConfig;
import com.mentorhub.api.model.SystemInfo;
import com.mentorhub.mail.MailDelivery;
import com.mentorhub.system.internal.center.CenterProperties;
import com.mentorhub.users.NoPermissionRequired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.info.BuildProperties;
import org.springframework.web.bind.annotation.RestController;

@RestController
class SystemController implements SystemApi {

    static final String SCOPE = "openid profile email";

    private final String name;
    private final String version;
    private final ClientProperties client;
    private final MailDelivery mail;
    private final CenterProperties center;

    SystemController(
            @Value("${spring.application.name}") String name,
            ObjectProvider<BuildProperties> buildProperties,
            ClientProperties client,
            MailDelivery mail,
            CenterProperties center) {
        this.name = name;
        // build-info.properties is produced by the Maven build; absent when running from an IDE
        BuildProperties build = buildProperties.getIfAvailable();
        String buildVersion = build != null ? build.getVersion() : null;
        this.version = buildVersion != null ? buildVersion : "dev";
        this.client = client;
        this.mail = mail;
        this.center = center;
    }

    @Override
    @NoPermissionRequired
    public SystemInfo getSystemInfo() {
        return new SystemInfo(name, version);
    }

    @Override
    @NoPermissionRequired
    public ClientConfig getClientConfig() {
        return new ClientConfig(
                client.issuerUri(),
                client.clientId(),
                SCOPE,
                mail.isEnabled(),
                center.timeZone().getId());
    }
}
