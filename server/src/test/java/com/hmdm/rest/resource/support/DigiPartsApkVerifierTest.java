/*
 * Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0.
 */
package com.hmdm.rest.resource.support;

import com.hmdm.rest.json.APKFileDetails;
import com.android.apksig.ApkVerifier;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileInputStream;
import java.nio.file.Files;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.util.Base64;

import static org.junit.Assert.*;

public class DigiPartsApkVerifierTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private APKFileDetails valid() {
        APKFileDetails d = new APKFileDetails();
        d.setPkg("com.mdmesh.agent"); d.setVersion("1.0"); d.setVersionCode(607);
        return d;
    }

    @Test public void metadataRequiresExpectedPackageVersionAndBaseApk() {
        APKFileDetails d = valid();
        DigiPartsApkVerifier.validateMetadata(d, 607);
        assertThrows(IllegalArgumentException.class, () -> DigiPartsApkVerifier.validateMetadata(d, 0));
        assertThrows(IllegalArgumentException.class, () -> DigiPartsApkVerifier.validateMetadata(d, 606));
        d.setPkg("com.example.other");
        assertThrows(IllegalArgumentException.class, () -> DigiPartsApkVerifier.validateMetadata(d, 607));
        APKFileDetails split = valid(); split.setBaseApk(false);
        assertThrows(IllegalArgumentException.class, () -> DigiPartsApkVerifier.validateMetadata(split, 607));
    }

    @Test public void arbitraryFileCannotBeApproved() throws Exception {
        File invalid = temp.newFile("invalid.apk");
        Files.write(invalid.toPath(), new byte[]{1, 2, 3});
        assertThrows(Exception.class, () -> DigiPartsApkVerifier.verify(invalid, null, 607));
    }

    @Test public void nonzeroVersionCodeMajorIsRejected() throws Exception {
        String start = "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" ";
        DigiPartsApkVerifier.checkVersionCodeMajor(start + "/>");
        DigiPartsApkVerifier.checkVersionCodeMajor(start + "android:versionCodeMajor=\"0\"/>");
        assertThrows(IllegalArgumentException.class, () -> DigiPartsApkVerifier.checkVersionCodeMajor(
                start + "android:versionCodeMajor=\"1\"/>"));
    }

    @Test public void aDifferentCertificateIsNotTrusted() throws Exception {
        KeyStore store = KeyStore.getInstance(KeyStore.getDefaultType());
        try (FileInputStream in = new FileInputStream(new File(System.getProperty("java.home"), "lib/security/cacerts"))) {
            store.load(in, "changeit".toCharArray());
        }
        X509Certificate cert = (X509Certificate) store.getCertificate(store.aliases().nextElement());
        assertFalse(DigiPartsApkVerifier.trusted(cert));
    }

    @Test public void correctlySignedApkWithAnotherCertificateIsRejected() throws Exception {
        byte[] encoded;
        try (java.io.InputStream in = getClass().getResourceAsStream("/digiparts/wrong-signer.apk.b64")) {
            assertNotNull(in);
            encoded = in.readAllBytes();
        }
        File apk = temp.newFile("signed.apk");
        Files.write(apk.toPath(), Base64.getMimeDecoder().decode(encoded));
        assertTrue(new ApkVerifier.Builder(apk).build().verify().isVerified());
        assertThrows(IllegalArgumentException.class, () -> DigiPartsApkVerifier.verify(apk, null, 607));
        byte[] bytes = Files.readAllBytes(apk.toPath());
        bytes[100] ^= 1;
        Files.write(apk.toPath(), bytes);
        assertThrows(Exception.class, () -> DigiPartsApkVerifier.verify(apk, null, 607));
    }
}
