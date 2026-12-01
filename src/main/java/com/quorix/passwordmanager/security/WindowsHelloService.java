package com.quorix.passwordmanager.security;

import javax.crypto.SecretKey;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Wraps and unwraps the vault DEK using Windows DPAPI (CurrentUser scope) and gates
 * quick unlock behind Windows Hello {@code UserConsentVerifier} when enrolled.
 */
public class WindowsHelloService {

    public interface DpapiBridge {
        String protect(byte[] rawDek);
        byte[] unprotectWithVerification(String protectedBlob);
    }

    private final DpapiBridge bridge;

    public WindowsHelloService() {
        this(new PowerShellWindowsBridge());
    }

    public WindowsHelloService(DpapiBridge bridge) {
        this.bridge = bridge;
    }

    public boolean isSupportedPlatform() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("windows");
    }

    public String protectDek(SecretKey dek) {
        if (!isSupportedPlatform()) {
            throw new IllegalStateException("Windows Hello / DPAPI quick unlock is only supported on Windows.");
        }
        Objects.requireNonNull(dek, "DEK must not be null.");
        byte[] raw = dek.getEncoded();
        try {
            if (raw == null || raw.length != CryptoService.KEY_LENGTH_BYTES) {
                throw new CryptoException("Invalid DEK key material.");
            }
            return bridge.protect(raw);
        } finally {
            if (raw != null) {
                Arrays.fill(raw, (byte) 0);
            }
        }
    }

    public SecretKey verifyAndUnprotectDek(String protectedBlob) {
        if (!isSupportedPlatform()) {
            throw new IllegalStateException("Windows Hello / DPAPI quick unlock is only supported on Windows.");
        }
        if (protectedBlob == null || protectedBlob.isBlank()) {
            throw new CryptoException("Quick unlock key is not configured.");
        }
        byte[] raw = bridge.unprotectWithVerification(protectedBlob);
        try {
            if (raw == null || raw.length != CryptoService.KEY_LENGTH_BYTES) {
                throw new CryptoException("Unwrapped Quick Unlock key has invalid length.");
            }
            return CryptoService.createAesKey(raw);
        } finally {
            if (raw != null) {
                Arrays.fill(raw, (byte) 0);
            }
        }
    }

    private static final class PowerShellWindowsBridge implements DpapiBridge {

        private static final String ENTROPY_LITERAL = "Quorix-QuickUnlock-v1";

        @Override
        public String protect(byte[] rawDek) {
            String b64 = Base64.getEncoder().encodeToString(rawDek);
            String script = """
                    $ErrorActionPreference = 'Stop'
                    Add-Type -AssemblyName System.Security
                    $rawB64 = [Console]::In.ReadLine().Trim()
                    $bytes = [Convert]::FromBase64String($rawB64)
                    $entropy = [Text.Encoding]::UTF8.GetBytes('%s')
                    $enc = [System.Security.Cryptography.ProtectedData]::Protect(
                        $bytes, $entropy, [System.Security.Cryptography.DataProtectionScope]::CurrentUser)
                    [Array]::Clear($bytes, 0, $bytes.Length)
                    [Console]::Out.WriteLine([Convert]::ToBase64String($enc))
                    """.formatted(ENTROPY_LITERAL);
            return runPowerShell(script, b64, 15);
        }

        @Override
        public byte[] unprotectWithVerification(String protectedBlob) {
            String script = """
                    $ErrorActionPreference = 'Stop'
                    Add-Type -AssemblyName System.Security
                    Add-Type -AssemblyName System.Runtime.WindowsRuntime
                    $blobB64 = [Console]::In.ReadLine().Trim()
                    try {
                        $null = [Windows.Security.Credentials.UI.UserConsentVerifier, Windows.Security.Credentials.UI, ContentType=WindowsRuntime]
                        $asTaskMethod = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
                            $_.Name -eq 'AsTask' -and $_.IsGenericMethod -and $_.GetParameters().Count -eq 1
                        })[0]
                        $availOp = [Windows.Security.Credentials.UI.UserConsentVerifier]::CheckAvailabilityAsync()
                        $availTask = $asTaskMethod.MakeGenericMethod([Windows.Security.Credentials.UI.UserConsentVerifierAvailability]).Invoke($null, @($availOp))
                        $avail = $availTask.GetAwaiter().GetResult().ToString()
                        if ($avail -ne 'Available') {
                            [Console]::Error.WriteLine('HELLO_UNAVAILABLE:' + $avail)
                            exit 3
                        }
                        $verOp = [Windows.Security.Credentials.UI.UserConsentVerifier]::RequestVerificationAsync('Unlock Quorix Vault')
                        $verTask = $asTaskMethod.MakeGenericMethod([Windows.Security.Credentials.UI.UserConsentVerificationResult]).Invoke($null, @($verOp))
                        $ver = $verTask.GetAwaiter().GetResult().ToString()
                        if ($ver -ne 'Verified') {
                            [Console]::Error.WriteLine('HELLO_CANCELLED:' + $ver)
                            exit 2
                        }
                    } catch {
                        [Console]::Error.WriteLine('HELLO_UNAVAILABLE:' + $_.Exception.Message)
                        exit 3
                    }
                    $enc = [Convert]::FromBase64String($blobB64)
                    $entropy = [Text.Encoding]::UTF8.GetBytes('%s')
                    $dec = [System.Security.Cryptography.ProtectedData]::Unprotect(
                        $enc, $entropy, [System.Security.Cryptography.DataProtectionScope]::CurrentUser)
                    $outB64 = [Convert]::ToBase64String($dec)
                    [Array]::Clear($dec, 0, $dec.Length)
                    [Console]::Out.WriteLine($outB64)
                    """.formatted(ENTROPY_LITERAL);
            String outB64 = runPowerShell(script, protectedBlob.trim(), 60);
            return Base64.getDecoder().decode(outB64);
        }

        private static String runPowerShell(String script, String stdinLine, int timeoutSeconds) {
            try {
                String encodedScript = Base64.getEncoder()
                        .encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
                ProcessBuilder pb = new ProcessBuilder(
                        "powershell.exe", "-NoProfile", "-NonInteractive", "-EncodedCommand", encodedScript);
                Process proc = pb.start();
                try (BufferedWriter writer = new BufferedWriter(
                        new OutputStreamWriter(proc.getOutputStream(), StandardCharsets.UTF_8))) {
                    writer.write(stdinLine);
                    writer.newLine();
                    writer.flush();
                }

                AtomicReference<String> stdoutRef = new AtomicReference<>();
                AtomicReference<String> stderrRef = new AtomicReference<>("");
                AtomicReference<IOException> ioErrorRef = new AtomicReference<>();

                Thread stdoutThread = new Thread(() -> {
                    try (BufferedReader reader = new BufferedReader(
                            new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                        stdoutRef.set(reader.readLine());
                    } catch (IOException e) {
                        ioErrorRef.compareAndSet(null, e);
                    }
                }, "quorix-ps-stdout");
                stdoutThread.setDaemon(true);

                Thread stderrThread = new Thread(() -> {
                    try {
                        stderrRef.set(new String(proc.getErrorStream().readAllBytes(), StandardCharsets.UTF_8).trim());
                    } catch (IOException e) {
                        ioErrorRef.compareAndSet(null, e);
                    }
                }, "quorix-ps-stderr");
                stderrThread.setDaemon(true);

                stdoutThread.start();
                stderrThread.start();

                if (!proc.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                    proc.destroyForcibly();
                    stdoutThread.join(1000);
                    stderrThread.join(1000);
                    throw new CryptoException("Windows Hello verification timed out.");
                }
                stdoutThread.join(5000);
                stderrThread.join(5000);

                String stdout = stdoutRef.get();
                String stderr = stderrRef.get();
                if (ioErrorRef.get() != null) {
                    throw ioErrorRef.get();
                }

                int code = proc.exitValue();
                if (code == 2 || stderr.contains("HELLO_CANCELLED")) {
                    throw new CryptoException("Windows Hello verification was cancelled.");
                }
                if (code == 3 || stderr.contains("HELLO_UNAVAILABLE")) {
                    throw new CryptoException("Windows Hello verification is unavailable.");
                }
                if (code != 0 || stdout == null || stdout.isBlank()) {
                    throw new CryptoException("Windows DPAPI / Hello operation failed"
                            + (stderr.isEmpty() ? "." : ": " + stderr));
                }
                return stdout.trim();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new CryptoException("Windows Hello verification was interrupted.", e);
            } catch (CryptoException ce) {
                throw ce;
            } catch (Exception e) {
                throw new CryptoException("Unable to invoke Windows Hello / DPAPI: " + e.getMessage(), e);
            }
        }
    }
}
