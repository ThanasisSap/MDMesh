/* Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0. */
package com.mdmesh.digipartsrustdesk;

import com.google.inject.Module;
import com.google.inject.servlet.ServletModule;
import com.hmdm.guice.module.AbstractLiquibaseModule;
import com.hmdm.guice.module.AbstractPersistenceModule;
import com.hmdm.plugin.PluginConfiguration;
import com.hmdm.plugin.PluginTaskModule;
import com.hmdm.plugin.rest.PluginAccessFilter;
import com.hmdm.rest.filter.AuthFilter;
import com.hmdm.rest.filter.PrivateIPFilter;
import com.hmdm.rest.filter.PublicIPFilter;
import com.hmdm.security.jwt.JWTFilter;
import javax.servlet.ServletContext;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

public class Configuration implements PluginConfiguration {
    public String getPluginId() { return "digiparts-rustdesk"; }
    public String getRootPackage() { return "com.mdmesh.digipartsrustdesk"; }
    public Optional<List<Class<? extends PluginTaskModule>>> getTaskModules(ServletContext context) {
        return Optional.empty();
    }
    public List<Module> getPluginModules(ServletContext context) {
        return Arrays.asList(new Schema(context), new Persistence(context), new Routes());
    }
    public static class Schema extends AbstractLiquibaseModule {
        public Schema(ServletContext context) { super(context); }
        protected String getChangeLogResourcePath() { return "liquibase/digiparts-rustdesk.changelog.xml"; }
    }
    public static class Persistence extends AbstractPersistenceModule {
        public Persistence(ServletContext context) { super(context); }
        protected String getMapperPackageName() { return "com.mdmesh.digipartsrustdesk.mapper"; }
        protected String getDomainObjectsPackageName() { return "com.mdmesh.digipartsrustdesk.domain"; }
    }
    public static class Routes extends ServletModule {
        protected void configureServlets() {
            String path = "/rest/plugins/digiparts-rustdesk/private/*";
            filter(path).through(JWTFilter.class);
            filter(path).through(AuthFilter.class);
            filter(path).through(PluginAccessFilter.class);
            filter(path).through(PrivateIPFilter.class);
            filter("/rest/plugins/digiparts-rustdesk/public/*").through(PublicIPFilter.class);
            bind(RemoteSupportResource.class);
        }
    }
}
