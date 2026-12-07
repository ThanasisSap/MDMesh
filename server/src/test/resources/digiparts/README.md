`wrong-signer.apk.b64` is a minimal test APK with package `com.mdmesh.agent`, version code 607, and a
throwaway test certificate. It is intentionally not signed by DigiParts. The verifier test decodes it,
checks that its signature is valid, and verifies that the certificate is rejected; it also corrupts the APK.
