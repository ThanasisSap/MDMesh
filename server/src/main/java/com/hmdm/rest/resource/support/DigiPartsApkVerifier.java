/*
 * Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0.
 */
package com.hmdm.rest.resource.support;

import com.android.apksig.ApkVerifier;
import com.hmdm.rest.json.APKFileDetails;
import com.hmdm.util.APKFileAnalyzer;
import net.dongliu.apk.parser.ApkFile;
import org.xml.sax.InputSource;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;

import java.io.File;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.List;

/** Verifies the actual APK bytes before they can be approved for provisioning. */
public final class DigiPartsApkVerifier {
    public static final String PACKAGE = "com.mdmesh.agent";
    public static final String CERTIFICATE = "2DMef4peWI6_Ay2FJpouph-3rFlBSO21mluk5UKjiTw";

    private DigiPartsApkVerifier() { }

    public static APKFileDetails verify(File apk, APKFileAnalyzer analyzer, int expectedCode) throws Exception {
        ApkVerifier.Result result = new ApkVerifier.Builder(apk).build().verify();
        List<X509Certificate> signers = result.getSignerCertificates();
        if (!result.isVerified() || signers.size() != 1 || !trusted(signers.get(0))) {
            throw new IllegalArgumentException("APK signature is invalid or does not match the DigiParts certificate");
        }
        try (ApkFile parsed = new ApkFile(apk)) {
            Long code = parsed.getApkMeta().getVersionCode();
            if (code == null || code <= 0 || code > Integer.MAX_VALUE || code.longValue() != expectedCode) {
                throw new IllegalArgumentException("APK version code does not match the library version");
            }
            checkVersionCodeMajor(parsed.getManifestXml());
        }
        APKFileDetails meta = analyzer.analyzeBundlePart(apk.getAbsolutePath());
        validateMetadata(meta, expectedCode);
        return meta;
    }

    /** The library stores a 32-bit code; refuse APKs whose Android long version code cannot fit it. */
    static void checkVersionCodeMajor(String manifest) throws Exception {
        DocumentBuilderFactory xml = DocumentBuilderFactory.newInstance();
        xml.setNamespaceAware(true);
        xml.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        xml.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        xml.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        xml.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        String major = xml.newDocumentBuilder().parse(new InputSource(new StringReader(manifest)))
                .getDocumentElement().getAttributeNS("http://schemas.android.com/apk/res/android", "versionCodeMajor");
        if (!major.isEmpty() && Long.decode(major) != 0) {
            throw new IllegalArgumentException("APK long version code is not supported by the library");
        }
    }

    static void validateMetadata(APKFileDetails meta, int expectedCode) {
        if (meta == null) throw new IllegalArgumentException("APK manifest is missing");
        if (!PACKAGE.equals(meta.getPkg()) || !meta.isBaseApk() || expectedCode <= 0
                || meta.getVersionCode() != expectedCode || meta.getVersion() == null
                || meta.getVersion().trim().isEmpty()) {
            throw new IllegalArgumentException("APK package, version code or manifest is invalid");
        }
    }

    static boolean trusted(X509Certificate certificate) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded());
        byte[] expected = Base64.getUrlDecoder().decode(CERTIFICATE);
        return MessageDigest.isEqual(digest, expected);
    }
}
