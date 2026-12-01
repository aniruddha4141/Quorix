# Windows Packaging Guide (`jpackage`)

This guide explains how to package **Quorix** into a standalone Windows application directory (`app-image`) or Windows installer (`.exe` / `.msi`) with an embedded Java 21 runtime.

---

## Prerequisites

- **Java 21 JDK** (includes `jpackage`)
- **Apache Maven 3.9+**
- *(Optional, for `.exe` / `.msi` installers)* **WiX Toolset 3.x+** on `PATH`

---

## 1. Build the Shaded JAR

From the repository root:

```powershell
mvn clean package
```

This produces `target\quorix-2.5.2.jar` containing all application classes, resources, JavaFX Windows native libraries, SQLite JDBC, and Jackson dependencies.

---

## 2. Stage Input Directory

`jpackage` packages everything inside `--input`, so place only the shaded JAR in a clean staging folder:

```powershell
New-Item -ItemType Directory -Force -Path dist-input | Out-Null
Copy-Item target\quorix-2.5.2.jar dist-input\ -Force
```

---

## 3. Create Portable Windows App Image

Generates `dist\Quorix\Quorix.exe` with an embedded runtime (no WiX required):

```powershell
jpackage `
  --type app-image `
  --name "Quorix" `
  --app-version "2.5.2" `
  --vendor "Quorix" `
  --description "Quorix – Desktop Password Manager" `
  --input dist-input `
  --main-jar quorix-2.5.2.jar `
  --main-class com.quorix.passwordmanager.QuorixLauncher `
  --dest dist
```

---

## 4. Create Windows Installer (`.exe` or `.msi`)

Requires WiX Toolset installed:

```powershell
jpackage `
  --type exe `
  --name "Quorix" `
  --app-version "2.5.2" `
  --vendor "Quorix" `
  --description "Quorix – Desktop Password Manager" `
  --input dist-input `
  --main-jar quorix-2.5.2.jar `
  --main-class com.quorix.passwordmanager.QuorixLauncher `
  --win-dir-chooser `
  --win-menu `
  --win-shortcut `
  --dest installer
```

---

## Vault Data Location

Installed builds store encrypted vault data in `%USERPROFILE%\.quorix\quorix.db` so user data remains writable outside `C:\Program Files\Quorix`.

---

## 5. Quorix-Themed Windows Setup Wizard (`Setup.exe`)

Quorix also includes a native `.NET 4.8` WPF installer (`installer\QuorixSetup\SetupProgram.cs`) styled with the **Quorix Dark** palette. It embeds the `jpackage` portable archive (`Quorix-2.5.2-windows-x64.zip`), presents the Terms of Service & MIT License, configures Desktop/Start Menu shortcuts, and registers Windows Installed Apps uninstall support.

<div align="center">
  <img src="images/setup-installer.png" alt="Quorix Windows Installer Wizard" width="760" />
</div>

To rebuild `Release\Setup.exe` after creating `Release\Quorix-2.5.2-windows-x64.zip`:

```powershell
powershell -ExecutionPolicy Bypass -File .\installer\QuorixSetup\build-setup.ps1
```
