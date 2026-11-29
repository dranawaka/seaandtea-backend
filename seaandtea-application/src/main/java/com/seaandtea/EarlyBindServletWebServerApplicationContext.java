package com.seaandtea;

import org.springframework.boot.web.server.WebServer;
import org.springframework.boot.web.servlet.context.AnnotationConfigServletWebServerApplicationContext;

/**
 * Opens the HTTP port as soon as Tomcat is created, before Liquibase and Hibernate
 * initialize. Vercel only waits about 28 seconds for a TCP accept on {@code PORT}, and
 * those steps run after that in a normal Spring Boot startup.
 */
public class EarlyBindServletWebServerApplicationContext extends AnnotationConfigServletWebServerApplicationContext {

    @Override
    protected void onRefresh() {
        super.onRefresh();
        WebServer webServer = getWebServer();
        if (webServer != null) {
            webServer.start();
        }
    }
}
