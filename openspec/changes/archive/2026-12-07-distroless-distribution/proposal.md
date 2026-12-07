# Proposal

## Why

The published image currently inherits a general-purpose Ubuntu runtime with a package manager and shell. A distroless runtime would reduce the software shipped to operators while keeping the Java service and its required native Git source cache working.

## What Changes

- Build the published Specmorrow image on a pinned Java 25 distroless base, with only the pinned Git runtime files needed by the application.
- Preserve the unprivileged user, writable Git cache volume, HTTPS Git access and existing startup behavior.
- Verify the final image by running Java, native Git and a container smoke test; document the image's lack of a shell for operators.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `service-distribution`: Require the published application image to run as an unprivileged distroless image while retaining native Git functionality.

## Impact

- `infra/backend-base/Dockerfile`, the Jib base-image build in `build.gradle`, `.github/workflows/publish.yml`, and production build instructions.
- Image build and smoke checks; no API, data, Compose service, or Java source change is intended.
- ADRs sp-022 (full image and Git version pinning), sp-029 (native Git and private cache), and sp-036 (one Jib-built image on `specmorrow-base`) remain applicable.
