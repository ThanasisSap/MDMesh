/*
 * Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0.
 */
package com.hmdm.rest.resource.support;

import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.UUID;
import static org.junit.Assert.*;

/** Uses the same opt-in PostgreSQL service as the other server integration tests. */
public class DigiPartsEnrollmentPgTest {
    private final String url = System.getenv("MDMESH_TEST_PG_URL");
    private String schema;
    private DigiPartsEnrollment service;

    private String user() { return System.getenv("MDMESH_TEST_PG_USER") == null ? "postgres" : System.getenv("MDMESH_TEST_PG_USER"); }
    private String password() { return System.getenv("MDMESH_TEST_PG_PASSWORD") == null ? "" : System.getenv("MDMESH_TEST_PG_PASSWORD"); }

    @Before public void setup() throws Exception {
        if ((url == null || url.isEmpty()) && "true".equals(System.getenv("MDMESH_TEST_PG_REQUIRED"))) {
            fail("MDMESH_TEST_PG_URL is required");
        }
        Assume.assumeTrue("set MDMESH_TEST_PG_URL for PostgreSQL integration", url != null && !url.isEmpty());
        schema = "digiparts_it_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection db = DriverManager.getConnection(url, user(), password()); Statement s = db.createStatement()) {
            s.execute("CREATE SCHEMA " + schema);
        }
        String schemaUrl = url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema;
        try (Connection db = DriverManager.getConnection(schemaUrl, user(), password()); Statement s = db.createStatement()) {
            s.execute("CREATE TABLE digipartsEnrollmentApk (id SERIAL PRIMARY KEY, sha256 VARCHAR(64) UNIQUE NOT NULL, "
                    + "versionName TEXT NOT NULL, versionCode INTEGER UNIQUE NOT NULL, apk BYTEA NOT NULL, createdAt BIGINT NOT NULL)");
            s.execute("CREATE TABLE digipartsEnrollmentActive (id INTEGER PRIMARY KEY, apkId INTEGER NOT NULL REFERENCES digipartsEnrollmentApk(id))");
            s.execute("INSERT INTO digipartsEnrollmentApk (sha256,versionName,versionCode,apk,createdAt) "
                    + "VALUES ('a','old',1,decode('0102','hex'),1),('b','new',2,decode('0304','hex'),2)");
        }
        Configuration config = new Configuration(new Environment("test", new JdbcTransactionFactory(),
                new UnpooledDataSource("org.postgresql.Driver", schemaUrl, user(), password())));
        service = new DigiPartsEnrollment(new SqlSessionFactoryBuilder().build(config), null, null, ".", "https://example.com");
    }

    @After public void cleanup() throws Exception {
        if (schema != null) try (Connection db = DriverManager.getConnection(url, user(), password()); Statement s = db.createStatement()) {
            s.execute("DROP SCHEMA " + schema + " CASCADE");
        }
    }

    @Test public void activeSelectionSurvivesFailuresAndCanRollBack() throws Exception {
        assertNull(service.activeBytes());
        service.activate(1);
        assertArrayEquals(new byte[]{1, 2}, service.activeBytes());
        service.activate(2);
        assertArrayEquals(new byte[]{3, 4}, service.activeBytes());
        assertThrows(Exception.class, () -> service.activate(999));
        assertArrayEquals(new byte[]{3, 4}, service.activeBytes());
        service.activate(1);
        assertArrayEquals(new byte[]{1, 2}, service.activeBytes());
        assertEquals(2, service.list().size());
        assertEquals(true, service.list().get(1).get("active"));
    }
}
