/* Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0. */
package com.mdmesh.digipartsrustdesk;

import com.hmdm.util.SecureTransport;
import javax.ws.rs.container.*;
import javax.ws.rs.ext.Provider;
import javax.ws.rs.core.Context;
import javax.servlet.ServletContext;
import javax.ws.rs.WebApplicationException;
import java.io.*;

/** Scope every global provider explicitly to this plugin. The trusted proxy terminates TLS. */
@Provider
public class TransportBoundary implements ContainerRequestFilter, ContainerResponseFilter {
    @Context private ServletContext servlet;
    public void filter(ContainerRequestContext request) throws IOException {
        if (!ours(request)) return;
        if (!SecureTransport.isHttps(servlet)) {
            request.abortWith(javax.ws.rs.core.Response.status(503).entity("HTTPS configuration required").build());
            return;
        }
        // Bound streamed bodies too. Never pass parser diagnostics containing input back to clients.
        if (request.hasEntity()) {
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            byte[] buffer = new byte[1024];
            int n;
            while ((n = request.getEntityStream().read(buffer)) != -1) {
                if (body.size() + n > 16 * 1024) throw new WebApplicationException(413);
                body.write(buffer, 0, n);
            }
            request.setEntityStream(new ByteArrayInputStream(body.toByteArray()));
        }
    }
    public void filter(ContainerRequestContext request, ContainerResponseContext response) {
        if (ours(request)) {
            response.getHeaders().putSingle("Cache-Control", "no-store");
            // Jersey's default JSON parse errors may contain source text. Refuse with a constant error.
            if (response.getStatus() >= 400) response.setEntity("Remote support request refused");
        }
    }
    private boolean ours(ContainerRequestContext request) {
        return request.getUriInfo().getPath().startsWith("plugins/digiparts-rustdesk/");
    }
}
