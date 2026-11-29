## Summary
<!-- Describe what this PR changes and why. -->

## Type of change
- [ ] Bug fix
- [ ] New feature
- [ ] Security / cryptographic improvement
- [ ] UI / theme update
- [ ] Documentation

## Verification checklist
- [ ] `mvn test` passes locally (`CryptoServiceTest`, `VaultAndDatabaseIntegrationTest`, `SecurityAuditAndBackupTest`, `JavaFxViewsAndThemesTest`, etc.)
- [ ] No plaintext secrets are logged, stored in `quorix.db`, or exported by default
- [ ] All 4 themes (`Quorix Dark`, `Daylight Porcelain`, `Emerald Cipher`, `Nordic Frost`) render cleanly if UI was modified
- [ ] Documentation updated where applicable
