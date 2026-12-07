/*
 * Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0.
 */
package com.hmdm.rest.resource;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import com.hmdm.rest.resource.support.DigiPartsEnrollment;
import com.hmdm.rest.filter.PublicIPFilter;
import com.hmdm.util.CryptoUtil;
import javax.inject.Named;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;

/** Only this exact public path serves the deployment's approved APK. */
@Singleton
public class DigiPartsEnrollmentServlet extends HttpServlet {
    private static final Logger log = LoggerFactory.getLogger(DigiPartsEnrollmentServlet.class);
    private final DigiPartsEnrollment enrollment;
    private final PublicIPFilter publicIPFilter;
    private final boolean secureEnrollment;
    private final String hashSecret;

    @Inject
    public DigiPartsEnrollmentServlet(DigiPartsEnrollment enrollment, PublicIPFilter publicIPFilter,
                                      @Named("secure.enrollment") boolean secureEnrollment,
                                      @Named("hash.secret") String hashSecret) {
        this.enrollment = enrollment; this.publicIPFilter = publicIPFilter;
        this.secureEnrollment = secureEnrollment; this.hashSecret = hashSecret;
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setHeader("Cache-Control", "no-store");
        try {
            if (!publicIPFilter.match(request) || (secureEnrollment && !validRequestSignature(
                    request.getHeader("X-Request-Signature"), hashSecret))) {
                response.sendError(HttpServletResponse.SC_FORBIDDEN);
                return;
            }
            byte[] apk = enrollment.activeBytes();
            if (apk == null) {
                String fallback = fallbackUrl(System.getenv("DIGIPARTS_APK_URL"));
                if (fallback == null) response.sendError(HttpServletResponse.SC_NOT_FOUND);
                else response.sendRedirect(fallback);
                return;
            }
            response.setContentType("application/vnd.android.package-archive");
            response.setHeader("Content-Disposition", "attachment; filename=\"digiparts-agent.apk\"");
            response.setContentLength(apk.length);
            response.getOutputStream().write(apk);
        } catch (Exception e) {
            log.error("Unable to serve the DigiParts enrollment APK", e);
            if (!response.isCommitted()) response.sendError(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        }
    }

    private static boolean validRequestSignature(String signature, String secret) throws Exception {
        return signature != null && signature.equalsIgnoreCase(CryptoUtil.getSHA1String(secret + "digiparts-agent.apk"));
    }

    static String fallbackUrl(String value) {
        try {
            URI u = new URI(value == null ? "" : value.trim());
            return "https".equalsIgnoreCase(u.getScheme()) && u.getHost() != null
                    && u.getUserInfo() == null && u.getFragment() == null ? u.toASCIIString() : null;
        } catch (Exception e) { return null; }
    }
}
