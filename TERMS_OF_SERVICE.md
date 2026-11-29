# Terms of Service — Quorix

**Effective Date:** November 29, 2026  
**Application:** Quorix – Desktop Password Manager (`v2.4.0`)

By installing, launching, or using **Quorix** ("the Software"), you agree to the following Terms of Service:

---

## 1. Local-First & Zero-Knowledge Operation

1. **Offline Execution**: Quorix operates exclusively as a local desktop application. Your credentials, notes, categories, and vault configuration are stored locally on your device in `quorix.db`.
2. **No Cloud Storage or Telemetry**: Quorix does not transmit, upload, sync, or back up your Master Password or vault contents to external servers.
3. **Unrecoverable Master Password**: Because Quorix employs zero-knowledge local encryption (`AES-256-GCM` + `PBKDF2-HMAC-SHA256`), **there is no password recovery backdoor**. If you forget or lose your Master Password and do not have a valid encrypted `.quorixvault` backup with its passphrase, your stored credentials cannot be decrypted or recovered.

---

## 2. User Responsibilities

- **Master Password Security**: You are solely responsible for choosing a strong Master Password and safeguarding it.
- **Offline Backups**: You are responsible for regularly exporting encrypted `.quorixvault` backups and storing them in secure offline locations before formatting, upgrading, or uninstalling your system.
- **Device & OS Security**: Encryption protects credentials at rest on disk. While the vault is unlocked, decrypted data resides in process memory; you are responsible for securing your operating system account, enabling auto-lock timeouts, and protecting against malware on your device.
- **Lawful Use**: You agree to use the Software solely for lawful personal or authorized organizational credential management.

---

## 3. Open-Source License & Warranty Disclaimer

Quorix is provided under the [MIT License](LICENSE).  

**THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED**, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE, AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES, OR OTHER LIABILITY—INCLUDING DATA LOSS RESULTING FROM FORGOTTEN MASTER PASSWORDS, CORRUPTED STORAGE MEDIA, OR SYSTEM FAILURES—ARISING FROM THE USE OF THE SOFTWARE.

---

## 4. Updates & Modifications

These Terms of Service may be updated alongside future releases of Quorix. Continued use of updated versions constitutes acceptance of the revised terms published in the repository.
