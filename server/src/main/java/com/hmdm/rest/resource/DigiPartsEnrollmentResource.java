/*
 * Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0.
 */
package com.hmdm.rest.resource;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import com.hmdm.persistence.UnsecureDAO;
import com.hmdm.rest.json.Response;
import com.hmdm.rest.resource.support.DigiPartsEnrollment;
import com.hmdm.security.SecurityContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.PathParam;
import javax.ws.rs.Produces;
import javax.ws.rs.core.MediaType;

/** Deployment administrators approve a library APK or select a previously approved copy. */
@Singleton
@Path("/private/digiparts-enrollment")
@Produces(MediaType.APPLICATION_JSON)
public class DigiPartsEnrollmentResource {
    private static final Logger log = LoggerFactory.getLogger(DigiPartsEnrollmentResource.class);
    private final DigiPartsEnrollment enrollment;
    private final UnsecureDAO users;

    @Inject
    public DigiPartsEnrollmentResource(DigiPartsEnrollment enrollment, UnsecureDAO users) {
        this.enrollment = enrollment; this.users = users;
    }

    private boolean authorized() {
        SecurityContext context = SecurityContext.get();
        return context != null && users.mayManageDeployment(context.getCurrentUser().orElse(null));
    }

    @GET
    public Response list() {
        if (!authorized()) return Response.PERMISSION_DENIED();
        try { return Response.OK(enrollment.list()); }
        catch (Exception e) { log.error("Unable to list enrollment APKs", e); return Response.ERROR("Unable to list enrollment APKs"); }
    }

    @POST
    @Path("/approve/{versionId}")
    public Response approve(@PathParam("versionId") int versionId) {
        if (!authorized()) return Response.PERMISSION_DENIED();
        try { enrollment.approve(versionId); return Response.OK(); }
        catch (IllegalArgumentException e) { return Response.ERROR(e.getMessage()); }
        catch (Exception e) { log.error("Unable to approve enrollment APK", e); return Response.ERROR("Unable to approve enrollment APK"); }
    }

    @POST
    @Path("/activate/{id}")
    public Response activate(@PathParam("id") int id) {
        if (!authorized()) return Response.PERMISSION_DENIED();
        try { enrollment.activate(id); return Response.OK(); }
        catch (Exception e) { log.error("Unable to activate enrollment APK", e); return Response.ERROR("Unable to activate enrollment APK"); }
    }
}
