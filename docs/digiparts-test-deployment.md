# DigiParts test stack

`docker-compose.digiparts.yml` is an override for `docker-compose.yml`, not a standalone stack. It builds the server
and web images from the directory containing the Compose files, with separate `mdmesh-digiparts-*` image tags. The
override requests a build instead of pulling those images and disables the supervisor's automatic and one-click updates.
It does not replace the supervisor's official `/files/agent.apk` mirror.

The build context must contain the actual DigiParts working tree, including uncommitted and untracked source files. A
Portainer Git deployment of the branch only sees the committed remote revision and cannot include these changes. Provide
the complete working tree to the build host by an approved method, or build the images from that tree and make them
available to the Portainer host. Do not copy secrets or the APK into the build context.

For the transition fallback, host the signed test APK separately at a stable, unauthenticated HTTPS URL reachable by the
device during provisioning; for example, an isolated static file or object-storage endpoint. The original test APK
must have SHA-256 `069fb5a93a43b2bd3d01372a5496799f2f35e64111fb91846090f3b74e401c06` and its signing certificate must
produce QR checksum `2DMef4peWI6_Ay2FJpouph-3rFlBSO21mluk5UKjiTw`. Verify the downloaded bytes and certificate again
after publishing; do not use a URL that requires a browser login or a redirect to HTTP.

For a separate test environment, use a distinct Compose project, isolated database and volumes, and a test hostname.
Provide the base stack's required settings (`DB_PASSWORD`, `HASH_SECRET`, `BASE_URL`, and hosting-mode settings) through
the deployment's secret management. Set `DIGIPARTS_APK_URL` to the test APK's HTTPS URL when using the fallback; without
it, approve an APK before using the stable URL. Set `DIGIPARTS_DEVICE_BASE_URL` to the device-reachable HTTPS origin of the test stack, so the QR cannot fall back
to the existing production hostname. The inherited override also expects an existing external Docker network named
`proxy`. Never commit credentials.

## Managed enrollment APK backend

The server provides `/files/digiparts-agent.apk`. Allow that exact path through the external proxy; do not make
`/files/` generally public. A deployment administrator can use the authenticated API:

- `POST /rest/private/digiparts-enrollment/approve/{libraryVersionId}` verifies and activates a locally hosted,
  standalone `com.mdmesh.agent` library APK. The manifest version code must match the library entry and the APK must
  verify with the DigiParts signing certificate. A version code already assigned to different bytes is rejected.
- `GET /rest/private/digiparts-enrollment` lists approved copies and their active state.
- `POST /rest/private/digiparts-enrollment/activate/{id}` activates an earlier approved copy.

Only a deployment administrator can use these endpoints. Approval stores a separate copy in PostgreSQL; later library
edits or deletion do not change it. Include the database in backups and account for the storage used by retained APKs.
After updating the server, a deployment administrator can check the management API by listing the approved copies.
The download is not cached, and respects the server's public IP and secure-enrollment checks. If no version has been
approved, the endpoint redirects to `DIGIPARTS_APK_URL` when it is a valid HTTPS URL; without one it returns 404.
The DigiParts console's QR codes use the stable path. Existing QR codes retain the URL they were created with.
Deployment administrators can approve a library version and select a previously verified copy on Enrollment.

Before a later deployment, validate the merged configuration with the actual deployment environment and build both
images explicitly. For example, from the working-tree root on a Docker host:

```sh
docker compose -p mdmesh-digiparts-test -f docker-compose.yml -f docker-compose.digiparts.yml config
docker compose -p mdmesh-digiparts-test -f docker-compose.yml -f docker-compose.digiparts.yml build server caddy
```

Inspect the resolved image names, build contexts, APK URL, project, volumes and hosting settings before using Portainer
to start anything. Add the appropriate domain/proxy overlay if required by the test environment. Keep the official image
tags and data separate for rollback; do not run the supervisor update workflow against the test images. A `config`
output can include deployment secrets, so handle it accordingly. These commands do not publish or deploy the APK.
