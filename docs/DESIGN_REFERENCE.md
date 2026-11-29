# Quorix – Stitch to JavaFX Design Reference

This document captures the screen inventory, JavaFX view/controller mappings, and CSS token specification derived from the Quorix design system.

## 1. Screen Inventory & Navigation Map

| # | Stitch Export | JavaFX View / Controller | Shell | Primary Role |
|---|---------------|--------------------------|-------|--------------|
| 1 | `welcome_setup/code.html` | `WelcomeSetupController` + `WelcomeSetup.fxml` | Standalone centered split card | First-run 3-step vault setup & master password creation |
| 2 | `unlock_lock_vault/code.html` | `UnlockVaultController` + `UnlockVault.fxml` | Standalone centered card | Vault unlock, hint dialog, reset option, exit |
| 3 | `dashboard/code.html` | `DashboardController` + `Dashboard.fxml` | `AppShell` (Sidebar + TopBar) | Real-time KPIs, security score banner, recent activity |
| 4 | `all_passwords/code.html` | `AllPasswordsController` + `AllPasswords.fxml` | `AppShell` | Search, category filter pills, sort, list/grid toggle, CRUD actions |
| 5 | `favorites/code.html` | `FavoritesController` + `Favorites.fxml` | `AppShell` | Pinned credentials card grid with one-click copy & unpin |
| 6 | `categories/code.html` | `CategoriesController` + `Categories.fxml` | `AppShell` | Default + custom folders, create/rename/delete/filter |
| 7 | `add_password/code.html` | `AddEditPasswordController` + `AddPassword.fxml` | `AppShell` (Contextual header) | Add or Edit credential with live strength & generator action |
| 8 | `password_details/code.html` | `PasswordDetailsController` + `PasswordDetails.fxml` | `AppShell` (Contextual header) | Masked/revealed password, copy, metadata, edit & delete modal |
| 9 | `password_generator/code.html` | `PasswordGeneratorController` + `PasswordGenerator.fxml` | `AppShell` | `SecureRandom` password generator (8–64 chars, toggles, entropy) |
| 10 | `security_audit/code.html` | `SecurityAuditController` + `SecurityAudit.fxml` | `AppShell` | Local analysis of weak, reused, duplicate credentials & fixes |
| 11 | `settings/code.html` | `SettingsController` + `Settings.fxml` | `AppShell` | 4-theme switcher, auto-lock, clipboard timer, change master password, app info |
| 12 | `backup_restore/code.html` | `BackupRestoreController` + `BackupRestore.fxml` | `AppShell` | Export/Import AES-256-GCM `.quorixvault` archives with validation |

## 2. Theme Token Mapping (4 Complete Themes)

All themes share `src/main/resources/css/base.css` for typography (`Inter`, `JetBrains Mono`), spacing (`4px`/`8px` rhythm, `28px` page margin, `260px` sidebar, `64px` top bar), radii (`6px`, `8px`, `12px`, `16px`, `24px`), and component structure, while swapping semantic CSS looked-up colors (`-pv-*`) via theme stylesheets:

1. **Quorix Dark (Default)** (`theme-dark.css`): `#0B0E17` bg, `#0F131E` surface, `#141926` low, `#1B1F2B` container, `#232836` high, `#2C3242` highest, `#CABEFF` primary, `#603CE2` primary-container, `#AEC6FF` secondary, `#066AE4` secondary-container, `#E6E9F5` text, `#A8AEC2` secondary text.
2. **Daylight Porcelain** (`theme-daylight-porcelain.css`): `#F8F9FF` bg, `#FFFFFF` surface/container, `#EFF4FF` low, `#E5EEFF` high, `#DCE9FF` highest, `#1E30B2` primary, `#3B4CCA` primary-container, `#006398` secondary, `#0B1C30` text, `#454654` secondary text.
3. **Emerald Cipher** (`theme-emerald-cipher.css`): `#0B1612` bg/surface, `#131E1A` low, `#17221E` container, `#212C28` high, `#2C3733` highest, `#68DBA9` primary, `#006C4A` primary-container, `#FFB77D` secondary, `#D9E5DF` text, `#BCCAC0` secondary text.
4. **Nordic Frost** (`theme-nordic-frost.css`): `#0E141C` bg/surface, `#161C25` low, `#1A2029` container, `#242A34` high, `#2F353F` highest, `#93CCFF` primary, `#006398` primary-container, `#7BD0FF` secondary, `#DDE2EF` text, `#BFC7D2` secondary text.

## 3. Component Mapping

- **Sidebar & Topbar**: `AppShellController` wraps a `BorderPane` (`260px` left `VBox`, `64px` top `HBox`, center `StackPane` hosting active views, modals, and toast overlay).
- **Icons**: Native JavaFX `SVGPath` vector icons via `IconFactory` (zero WebView, crisp at any Windows DPI scaling).
- **Modals & Toasts**: In-window themed modal scrim (`modal-scrim` + `modal-card`) and bottom-right toast overlay (`toast-card`) with `FadeTransition`.

## 4. Theme Gallery

<table>
  <tr>
    <td align="center" width="50%">
      <img src="images/dashboard-dark.png" alt="Quorix Dark" width="100%" /><br/>
      <sub><b>Quorix Dark (Default)</b></sub>
    </td>
    <td align="center" width="50%">
      <img src="images/theme-daylight-porcelain.png" alt="Daylight Porcelain" width="100%" /><br/>
      <sub><b>Daylight Porcelain</b></sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="images/theme-emerald-cipher.png" alt="Emerald Cipher" width="100%" /><br/>
      <sub><b>Emerald Cipher</b></sub>
    </td>
    <td align="center" width="50%">
      <img src="images/theme-nordic-frost.png" alt="Nordic Frost" width="100%" /><br/>
      <sub><b>Nordic Frost</b></sub>
    </td>
  </tr>
</table>

## 5. Key Screen Previews

<table>
  <tr>
    <td align="center" width="50%">
      <img src="images/unlock-vault.png" alt="Unlock Vault" width="100%" /><br/>
      <sub><b>Unlock / Lock Vault</b></sub>
    </td>
    <td align="center" width="50%">
      <img src="images/all-passwords.png" alt="All Passwords" width="100%" /><br/>
      <sub><b>All Passwords</b></sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="images/password-generator.png" alt="Password Generator" width="100%" /><br/>
      <sub><b>Password Generator</b></sub>
    </td>
    <td align="center" width="50%">
      <img src="images/security-audit.png" alt="Security Audit" width="100%" /><br/>
      <sub><b>Security Audit</b></sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="images/settings-themes.png" alt="Settings" width="100%" /><br/>
      <sub><b>Settings</b></sub>
    </td>
    <td align="center" width="50%">
      <img src="images/backup-restore.png" alt="Backup and Restore" width="100%" /><br/>
      <sub><b>Backup &amp; Restore</b></sub>
    </td>
  </tr>
</table>
