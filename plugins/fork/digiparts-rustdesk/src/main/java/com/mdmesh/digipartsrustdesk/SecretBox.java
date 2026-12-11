/* Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0. */
package com.mdmesh.digipartsrustdesk;

import javax.inject.Singleton;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

@Singleton
public class SecretBox {
    private final SecureRandom random = new SecureRandom();
    // Lazy loading: an unconfigured install can still manage devices and revoke passwords.
    private byte[] key() throws Exception {
        String path = System.getenv("DIGIPARTS_RUSTDESK_KEY_FILE");
        if (path == null || path.isEmpty()) throw new IllegalStateException("Remote support key unavailable");
        byte[] key = Base64.getDecoder().decode(new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.US_ASCII).trim());
        if (key.length != 32) throw new IllegalStateException("Remote support key unavailable");
        return key;
    }
    public String seal(String password, String context) {
        byte[] key = null;
        try { key = key(); return seal(password, context, key); }
        catch (Exception e) { throw new IllegalStateException("Remote support key unavailable"); }
        finally { if (key != null) Arrays.fill(key, (byte) 0); }
    }
    public String open(String encrypted, String context) {
        byte[] key = null;
        try { key = key(); return open(encrypted, context, key); }
        catch (Exception e) { throw new IllegalStateException("Remote support key unavailable"); }
        finally { if (key != null) Arrays.fill(key, (byte) 0); }
    }
    String seal(String password, String context, byte[] key) throws Exception {
        byte[] nonce = new byte[12]; random.nextBytes(nonce);
        byte[] plain = password.getBytes(StandardCharsets.UTF_8);
        try {
            Cipher cipher = cipher(Cipher.ENCRYPT_MODE, key, nonce, context);
            byte[] encrypted = cipher.doFinal(plain);
            byte[] blob = Arrays.copyOf(nonce, nonce.length + encrypted.length);
            System.arraycopy(encrypted, 0, blob, nonce.length, encrypted.length);
            return Base64.getEncoder().encodeToString(blob);
        } finally { Arrays.fill(plain, (byte) 0); }
    }
    String open(String encrypted, String context, byte[] key) throws Exception {
        byte[] blob = Base64.getDecoder().decode(encrypted);
        Cipher cipher = cipher(Cipher.DECRYPT_MODE, key, Arrays.copyOf(blob, 12), context);
        byte[] plain = cipher.doFinal(blob, 12, blob.length - 12);
        try { return new String(plain, StandardCharsets.UTF_8); }
        finally { Arrays.fill(plain, (byte) 0); }
    }
    private Cipher cipher(int mode, byte[] key, byte[] nonce, String context) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
        return cipher;
    }
}
