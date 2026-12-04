# Migration notes

- Source: user-uploaded `SecurePayCore.zip`
- SHA-256: `dade2e61d058463b4299c3f800f66110e5ec7429025e56f3000271622279f776`
- Local archive checkout HEAD: `9a8ad6ebe42e42fa0798b7ca2d2b55091777e711`
- Imported working-tree files only; `.git`, Maven `target/`, and temporary C++ files excluded.
- Original `payment-gateway` starter files are preserved under `legacy-payment-gateway/`.
- Four service modules are retained as independent Spring Boot Maven projects.
- `root-pom.xml` is an aggregator for the four services; rename it to `pom.xml` at the repository root during integration.

## Review before merge

1. The archive has local working-tree modifications relative to its own `HEAD`; the working-tree snapshot is the intended source.
2. `docker-compose.yml` contains development credentials and a static internal secret. Replace these with externally supplied secrets before any public deployment.
3. Each service config currently sets `server.port: 8080`; this is valid when each runs in its own container, but local multi-process runs need distinct ports.
4. Service build/test status has not been validated by this packaging step.
5. Do not merge into `main` until the migration branch has been built, reviewed, and tested.
