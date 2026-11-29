# Contributing to Quorix

Thank you for your interest in contributing to **Quorix**!

---

## Development Setup

1. **Install Prerequisites**:
   - Java 21 JDK
   - Apache Maven 3.9+
2. **Clone and Build**:
   ```bash
   git clone <repository-url>
   cd quorix
   mvn test
   ```
3. **Run Locally**:
   ```bash
   mvn javafx:run
   ```

---

## Project Conventions

- **Java Only**: Quorix is a pure Java 21 + JavaFX desktop application. Web frontends (React, Electron, Node.js, WebView UI) are not used.
- **Design Fidelity**: All UI updates must adhere to the design specification in [`docs/DESIGN_REFERENCE.md`](docs/DESIGN_REFERENCE.md) and update all four CSS themes consistently (`theme-dark.css`, `theme-daylight-porcelain.css`, `theme-emerald-cipher.css`, `theme-nordic-frost.css`).
- **FXML Syntax**: Separate multiple JavaFX CSS classes in FXML with commas (e.g., `styleClass="body-md, text-muted"`), and use `.getStyleClass().addAll(...)` in Java code.
- **UTF-8 Without BOM**: Save all `.java` and `.fxml` files as UTF-8 without BOM.
- **Zero Plaintext Persistence**: Never store or log master passwords, keys, or decrypted credentials. Always use prepared SQL statements and transactions for multi-step database updates.

---

## Submitting a Pull Request

1. Create a feature branch from `main` (e.g., `feat/export-audit-summary` or `fix/category-rename-validation`).
2. Add or update JUnit 5 tests under `src/test/java/com/quorix/passwordmanager/`.
3. Verify the full test suite and shaded build pass:
   ```bash
   mvn clean package
   ```
4. Complete the checklist in [`.github/PULL_REQUEST_TEMPLATE.md`](.github/PULL_REQUEST_TEMPLATE.md).
