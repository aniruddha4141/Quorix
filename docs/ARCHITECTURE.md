# Quorix Architecture

## Layered Architecture

Quorix separates UI presentation, navigation, business logic, cryptography, and SQLite persistence:

```mermaid
flowchart TD
    UI["JavaFX FXML Views & Controllers (controllers/, views/)"] --> NAV["NavigationManager & AppShellController"]
    UI --> SVC["Services (VaultService, SecurityAuditService, BackupService, SettingsService, ClipboardService)"]
    SVC --> SEC["Security Layer (CryptoService, VaultSession, PasswordGeneratorService, PasswordStrengthAnalyzer)"]
    SVC --> REPO["JDBC Repositories (VaultConfigRepository, CredentialRepository, CategoryRepository, SettingsRepository)"]
    REPO --> DB["DatabaseManager (SQLite WAL: quorix.db)"]
    SEC --> REPO
```

---

## Package Responsibilities

| Package | Purpose |
| :--- | :--- |
| `com.quorix.passwordmanager` | `QuorixApplication` (JavaFX entry point, auto-lock monitor, font loading) and `QuorixLauncher` (shaded JAR entry point) |
| `configuration` | `AppContext` (dependency wiring), `AppPaths` (database path resolution), `AppSettings`, `AppTheme` |
| `security` | `CryptoService`, `CryptoException`, `VaultSession`, `PasswordGeneratorService`, `PasswordStrengthAnalyzer` |
| `models` | Domain entities & DTOs (`VaultConfig`, `Credential`, `Category`, `AuditReport`, `DashboardSummary`, `BackupPayload`) |
| `database` | `DatabaseManager` (SQLite connection setup, WAL mode, schema creation, default category/setting seeding) |
| `repositories` | Prepared-statement JDBC repositories with field-level encryption/decryption |
| `services` | Business workflows, audit scoring, encrypted `.quorixvault` export/import, clipboard auto-clear |
| `navigation` | `AppRoute` and `NavigationManager` (FXML loading, theme stylesheet swapping, modal/toast delegation) |
| `controllers` | `@FXML` view controllers for all 12 screens + `AppShellController` |
| `utilities` | `IconFactory` (`SVGPath` Material icons), `UiComponents`, `DateFormatter` |

---

## Cryptographic Key Hierarchy

```mermaid
flowchart LR
    MP["Master Password (char[])"] -->|PBKDF2-HMAC-SHA256\n310,000 iters + 16B Salt| KEK["KEK (256-bit AES)"]
    KEK -->|AES-256-GCM Wrap/Unwrap\nAAD: quorix:dek:v1| DEK["DEK (256-bit AES)"]
    DEK -->|AES-256-GCM + Fresh 12B Nonce\nAAD: cred:*| FIELDS["Encrypted Credential Fields in quorix.db"]
```

- **Why KEK wraps DEK**: Changing the Master Password only re-wraps the DEK with a newly derived KEK and fresh salt inside a single SQLite transaction, avoiding fragile multi-row re-encryption failure states while keeping every record protected by AES-256-GCM.
- **Backup Format**: `.quorixvault` files derive an independent archive key from the verifying Master Password and a fresh 16-byte salt, sealing the JSON `BackupPayload` with AES-256-GCM (`AAD: quorix:backup:v1`).

<table>
  <tr>
    <td align="center" width="50%">
      <img src="images/unlock-vault.png" alt="Vault Unlock Flow" width="100%" /><br/>
      <sub>Master Password KEK unwrap gate (<code>UnlockVault.fxml</code>)</sub>
    </td>
    <td align="center" width="50%">
      <img src="images/backup-restore.png" alt="Encrypted Backup Flow" width="100%" /><br/>
      <sub>Encrypted <code>.quorixvault</code> export &amp; verification (<code>BackupRestore.fxml</code>)</sub>
    </td>
  </tr>
</table>

---

## SQLite Schema (`quorix.db`)

- `schema_version`: Tracks database migration version (`1`).
- `vault_config`: Single-row (`id = 1`) vault owner email, optional hint, KDF parameters (`PBKDF2WithHmacSHA256`, iteration count, Base64 salt), and AES-GCM wrapped DEK.
- `categories`: Default folders (`Work`, `Banking`, `Email`, `Social Media`, `Shopping`, `Entertainment`, `Other`) and user-created custom folders.
- `credentials`: Stores `encrypted_website_name`, `encrypted_website_url`, `encrypted_username`, `encrypted_password`, and `encrypted_notes` alongside `category_id`, `is_favorite`, and timestamps.
- `app_settings`: Persists active `theme`, `auto_lock_minutes`, `clipboard_clear_seconds`, `lock_on_minimize`, and last backup metadata.
