/*
 * Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0.
 */
package com.hmdm.rest.resource.support;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import com.hmdm.persistence.ApplicationDAO;
import com.hmdm.persistence.domain.Application;
import com.hmdm.persistence.domain.ApplicationVersion;
import com.hmdm.rest.json.APKFileDetails;
import com.hmdm.util.APKFileAnalyzer;
import com.hmdm.util.HostedFiles;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.inject.Named;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Deployment-wide approved APKs. The database owns the bytes, independently of the library. */
@Singleton
public class DigiPartsEnrollment {
    private static final long MAX_BYTES = 200L * 1024 * 1024;
    private final SqlSessionFactory sessions;
    private final ApplicationDAO applications;
    private final APKFileAnalyzer analyzer;
    private final HostedFiles hosted;

    @Inject
    public DigiPartsEnrollment(SqlSessionFactory sessions, ApplicationDAO applications, APKFileAnalyzer analyzer,
                               @Named("files.directory") String directory, @Named("base.url") String baseUrl) {
        this.sessions = sessions;
        this.applications = applications;
        this.analyzer = analyzer;
        this.hosted = new HostedFiles(directory, baseUrl);
    }

    /** Approve the bytes of a locally hosted library version, then switch to them transactionally. */
    public void approve(int libraryVersionId) throws Exception {
        ApplicationVersion version = applications.findApplicationVersionById(libraryVersionId);
        Application app = version == null ? null : applications.getApplicationById(version.getApplicationId());
        if (app == null || !DigiPartsApkVerifier.PACKAGE.equals(app.getPkg()) || version.isSplit()
                || version.getParts() != null || version.getVersionCode() <= 0) {
            throw new IllegalArgumentException("Select a standalone DigiParts agent library version with a version code");
        }
        File source = hosted.localFile(version.getUrl());
        if (source == null) throw new IllegalArgumentException("The library APK must be hosted on this server");
        Path copy = Files.createTempFile("mdmesh-enrollment-", ".apk");
        try {
            try (InputStream in = Files.newInputStream(source.toPath()); OutputStream out = Files.newOutputStream(copy)) {
                byte[] buffer = new byte[65536];
                long total = 0;
                int n;
                while ((n = in.read(buffer)) != -1) {
                    total += n;
                    if (total > MAX_BYTES) throw new IllegalArgumentException("APK exceeds the 200 MiB limit");
                    out.write(buffer, 0, n);
                }
            }
            APKFileDetails metadata = DigiPartsApkVerifier.verify(copy.toFile(), analyzer, version.getVersionCode());
            byte[] apk = Files.readAllBytes(copy);
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(apk);
            StringBuilder hash = new StringBuilder(64);
            for (byte b : digest) hash.append(String.format("%02x", b & 0xff));
            try (SqlSession session = sessions.openSession(false)) {
                Connection db = session.getConnection();
                int id;
                try (PreparedStatement q = db.prepareStatement("INSERT INTO digipartsEnrollmentApk "
                        + "(sha256, versionName, versionCode, apk, createdAt) VALUES (?, ?, ?, ?, ?) "
                        + "ON CONFLICT (sha256) DO UPDATE SET sha256 = EXCLUDED.sha256 RETURNING id")) {
                    q.setString(1, hash.toString()); q.setString(2, metadata.getVersion());
                    q.setInt(3, metadata.getVersionCode()); q.setBytes(4, apk);
                    q.setLong(5, System.currentTimeMillis());
                    try (ResultSet rs = q.executeQuery()) { rs.next(); id = rs.getInt(1); }
                }
                setActive(db, id);
                session.commit();
            }
        } finally {
            Files.deleteIfExists(copy);
        }
    }

    /** An approved copy remains available even when its library source has been removed. */
    public void activate(int id) throws Exception {
        try (SqlSession session = sessions.openSession(false)) {
            setActive(session.getConnection(), id);
            session.commit();
        }
    }

    private static void setActive(Connection db, int id) throws Exception {
        try (PreparedStatement q = db.prepareStatement("INSERT INTO digipartsEnrollmentActive (id, apkId) "
                + "VALUES (1, ?) ON CONFLICT (id) DO UPDATE SET apkId = EXCLUDED.apkId")) {
            q.setInt(1, id); q.executeUpdate();
        }
    }

    public byte[] activeBytes() throws Exception {
        try (SqlSession session = sessions.openSession();
             PreparedStatement q = session.getConnection().prepareStatement("SELECT a.apk FROM digipartsEnrollmentApk a "
                     + "JOIN digipartsEnrollmentActive s ON s.apkId = a.id WHERE s.id = 1");
             ResultSet rs = q.executeQuery()) {
            return rs.next() ? rs.getBytes(1) : null;
        }
    }

    public List<Map<String, Object>> list() throws Exception {
        List<Map<String, Object>> versions = new ArrayList<>();
        try (SqlSession session = sessions.openSession();
             PreparedStatement q = session.getConnection().prepareStatement("SELECT a.id, a.versionName, a.versionCode, "
                     + "a.sha256, a.createdAt, (s.apkId IS NOT NULL) AS active FROM digipartsEnrollmentApk a "
                     + "LEFT JOIN digipartsEnrollmentActive s ON s.apkId = a.id ORDER BY a.versionCode DESC");
             ResultSet rs = q.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", rs.getInt(1)); item.put("versionName", rs.getString(2));
                item.put("versionCode", rs.getInt(3)); item.put("sha256", rs.getString(4));
                item.put("createdAt", rs.getLong(5)); item.put("active", rs.getBoolean(6));
                versions.add(item);
            }
        }
        return versions;
    }
}
