/*
 * Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0.
 */
package com.hmdm.rest.resource;

import com.hmdm.rest.json.Response;
import com.hmdm.security.SecurityContext;
import com.hmdm.persistence.UnsecureDAO;
import com.hmdm.persistence.domain.User;
import com.hmdm.persistence.domain.UserRole;
import com.hmdm.persistence.mapper.CustomerMapper;
import com.hmdm.rest.resource.support.DigiPartsEnrollment;
import com.hmdm.testsupport.Fakes;
import com.hmdm.rest.filter.PublicIPFilter;
import javax.servlet.ServletOutputStream;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Proxy;
import org.junit.After;
import org.junit.Test;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public class DigiPartsEnrollmentResourceTest {
    @After public void cleanup() { SecurityContext.release(); }

    @Test public void anonymousRequestsCannotReadOrChangeSelection() {
        SecurityContext.release();
        DigiPartsEnrollmentResource resource = new DigiPartsEnrollmentResource(null, null);
        assertEquals(Response.PERMISSION_DENIED().getStatus(), resource.list().getStatus());
        assertEquals(Response.PERMISSION_DENIED().getStatus(), resource.approve(1).getStatus());
        assertEquals(Response.PERMISSION_DENIED().getStatus(), resource.activate(1).getStatus());
    }

    @Test public void onlyDeploymentAdministratorsCanUseTheManagementApi() {
        Fakes.FakeMapper<CustomerMapper> customers = new Fakes.FakeMapper<>(CustomerMapper.class);
        customers.answer("isMultiTenant", a -> true);
        UnsecureDAO users = new UnsecureDAO(null, null, null, null, null, null, null, null, null, null,
                null, null, customers.mapper, null, ".", 2, "com.hmdm.launcher");
        DigiPartsEnrollment service = new DigiPartsEnrollment(null, null, null, ".", "https://example.com") {
            @Override public List<Map<String, Object>> list() { return Collections.emptyList(); }
        };
        DigiPartsEnrollmentResource resource = new DigiPartsEnrollmentResource(service, users);
        UserRole role = new UserRole(); role.setId(2); role.setSuperAdmin(false);
        User user = new User(); user.setCustomerId(1); user.setUserRole(role);
        SecurityContext.init(user);
        assertEquals(Response.PERMISSION_DENIED().getStatus(), resource.list().getStatus());
        assertEquals(Response.PERMISSION_DENIED().getStatus(), resource.approve(1).getStatus());
        assertEquals(Response.PERMISSION_DENIED().getStatus(), resource.activate(1).getStatus());
        customers.answer("isMultiTenant", a -> false);
        assertEquals(Response.OK().getStatus(), resource.list().getStatus());
        role.setSuperAdmin(true);
        customers.answer("isMultiTenant", a -> true);
        assertEquals(Response.OK().getStatus(), resource.list().getStatus());
    }

    @Test public void fallbackMustBeAnHttpsUrlWithoutCredentials() {
        assertEquals("https://example.com/agent.apk", DigiPartsEnrollmentServlet.fallbackUrl("https://example.com/agent.apk"));
        assertNull(DigiPartsEnrollmentServlet.fallbackUrl("http://example.com/agent.apk"));
        assertNull(DigiPartsEnrollmentServlet.fallbackUrl("https://user:pass@example.com/agent.apk"));
        assertNull(DigiPartsEnrollmentServlet.fallbackUrl("/files/agent.apk"));
        assertNull(DigiPartsEnrollmentServlet.fallbackUrl(null));
    }

    @Test public void downloadHonorsThePublicIpFilterAndServesOnlyTheActiveCopy() throws Exception {
        DigiPartsEnrollment service = new DigiPartsEnrollment(null, null, null, ".", "https://example.com") {
            @Override public byte[] activeBytes() { return new byte[]{1, 2, 3}; }
        };
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        int[] status = {0};
        ServletOutputStream output = new ServletOutputStream() {
            @Override public void write(int b) { body.write(b); }
        };
        HttpServletRequest request = (HttpServletRequest) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{HttpServletRequest.class}, (p, m, a) -> null);
        HttpServletResponse response = (HttpServletResponse) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{HttpServletResponse.class}, (p, m, a) -> {
                    if (m.getName().equals("getOutputStream")) return output;
                    if (m.getName().equals("sendError")) status[0] = (Integer) a[0];
                    if (m.getName().equals("isCommitted")) return false;
                    return null;
                });
        PublicIPFilter allowed = new PublicIPFilter();
        new DigiPartsEnrollmentServlet(service, allowed, false, "").doGet(request, response);
        assertArrayEquals(new byte[]{1, 2, 3}, body.toByteArray());
        PublicIPFilter denied = new PublicIPFilter() {
            @Override public boolean match(javax.servlet.ServletRequest req) { return false; }
        };
        body.reset();
        new DigiPartsEnrollmentServlet(service, denied, false, "").doGet(request, response);
        assertEquals(403, status[0]);
        assertEquals(0, body.size());
    }
}
