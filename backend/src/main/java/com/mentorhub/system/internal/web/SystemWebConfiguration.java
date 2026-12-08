package com.mentorhub.system.internal.web;

import com.mentorhub.system.internal.center.CenterProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({ClientProperties.class, CenterProperties.class})
class SystemWebConfiguration {}
