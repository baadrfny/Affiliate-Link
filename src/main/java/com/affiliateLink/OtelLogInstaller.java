package com.affiliateLink;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.instrumentation.logback.appender.v1_0.OpenTelemetryAppender;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Component;

@Component
class OtelLogInstaller implements InitializingBean {
    private final OpenTelemetry openTelemetry;
    OtelLogInstaller(OpenTelemetry openTelemetry) { this.openTelemetry = openTelemetry; }
    public void afterPropertiesSet() { OpenTelemetryAppender.install(openTelemetry); }
}