# Security Policy

## Supported Versions

| Version | Supported |
| :--- | :--- |
| `2.4.x` | Yes |
| `< 2.4.0` | No |

---

## Cryptographic Design

Quorix is built around a local, zero-knowledge security model:

- **Authenticated Encryption**: `AES/GCM/NoPadding` with 256-bit keys, 128-bit GCM authentication tags, fresh 12-byte `SecureRandom` nonces on every encryption call, and Associated Authenticated Data (AAD) binding (`quorix:dek:v1`, `cred:*`, `quorix:backup:v1`).
- **Key Derivation & Key Wrapping**: `PBKDF2WithHmacSHA256` (310,000 iterations, 16-byte random salt) derives a Key Encryption Key (KEK) from the Master Password to wrap a random 256-bit Data Encryption Key (DEK).
- **Encrypted Storage**: All credential fields (`website_name`, `website_url`, `username`, `password`, `notes`) are encrypted before being written to SQLite (`quorix.db`) using versioned ciphertext (`v1:<base64-nonce>:<base64-ciphertext-with-tag>`).
- **Zero-Knowledge Guarantee**: Master passwords are never stored, logged, or transmitted. There is no recovery backdoor.
- **Encrypted Backups**: `.quorixvault` archives are sealed with AES-256-GCM + PBKDF2-HMAC-SHA256; plaintext credential exports are disabled.
- **Clipboard & Session Protection**: Copied secrets are automatically cleared from the system clipboard after the configured timeout (if unchanged), and the session DEK is cleared on lock, auto-lock timeout, minimize (if enabled), or application exit.

### Known Java Memory-Management Limitations

- Raw `char[]` passphrases, `PBEKeySpec` buffers, and temporary `byte[]` key material are explicitly zeroed via `Arrays.fill(...)` immediately after cryptographic use, and `VaultSession.lock()` clears references to the active `SecretKey`.
- Because `java.lang.String` instances used by JavaFX UI controls (`TextField`, `Label`) are immutable, decrypted text bound to UI controls remains on the JVM heap until reclaimed by the garbage collector.

---

## Reporting a Vulnerability

**Do not open public GitHub issues for security vulnerabilities.**

If you discover a cryptographic flaw, authentication bypass, plaintext exposure, or packaging issue:

1. Use GitHub **Private Vulnerability Reporting** (Security Advisories) if enabled on the repository, or contact the maintainer directly.
2. Include:
   - Affected class/file and Quorix version
   - Steps to reproduce or proof of concept
   - Potential security impact
3. Allow reasonable time for diagnosis and a coordinated fix before public disclosure.
