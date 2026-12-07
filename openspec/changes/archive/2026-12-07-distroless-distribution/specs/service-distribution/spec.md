# Spec Delta

## ADDED Requirements

### Requirement: The published application image uses a minimal runtime

The published Specmorrow application image SHALL run as an unprivileged user on a distroless Java runtime without a shell or package manager.

#### Scenario: An operator starts the published image

- **WHEN** an operator starts the published application image with the required configuration
- **THEN** the application starts as an unprivileged user and serves the app and API
- **AND** the runtime image contains no shell or package manager

### Requirement: The minimal runtime retains Git source access

The published application image SHALL provide native Git and HTTPS trust material so repository imports can use the private Git cache.

#### Scenario: An authorized repository is imported

- **WHEN** an authorized project imports a repository from GitHub using the published application image
- **THEN** the application fetches it over HTTPS into its writable private cache and reads the selected commit
