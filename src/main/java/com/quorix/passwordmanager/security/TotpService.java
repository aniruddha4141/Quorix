package com.quorix.passwordmanager.security;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;

/**
 * RFC 6238 Time-based One-Time Password (TOTP) generator supporting raw Base32 secrets
 * and standard {@code otpauth://totp/...} URIs.
 */
public final class TotpService {

    public static final int DEFAULT_PERIOD_SECONDS = 30;
    public static final int DEFAULT_DIGITS = 6;

    public record TotpSpec(byte[] keyBytes, String algorithm, int digits, int periodSeconds) {
    }

    public record TotpSnapshot(String code, int periodSeconds, int remainingSeconds, double progressFraction) {
        public String formattedCode() {
            if (code.length() == 6) {
                return code.substring(0, 3) + " " + code.substring(3);
            }
            return code;
        }
    }

    private TotpService() {
    }

    /**
     * Parses and validates either a raw Base32 secret or an {@code otpauth://totp/...} URI.
     */
    public static TotpSpec parse(String secretOrUri) {
        if (secretOrUri == null || secretOrUri.isBlank()) {
            throw new IllegalArgumentException("TOTP secret cannot be empty.");
        }
        String trimmed = secretOrUri.trim();
        String algorithm = "HmacSHA1";
        int digits = DEFAULT_DIGITS;
        int period = DEFAULT_PERIOD_SECONDS;
        String base32Secret = trimmed;

        if (trimmed.toLowerCase(Locale.ROOT).startsWith("otpauth://")) {
            URI uri = URI.create(trimmed);
            if (!"totp".equalsIgnoreCase(uri.getHost())) {
                throw new IllegalArgumentException("Only otpauth://totp/ URIs are supported.");
            }
            String query = uri.getRawQuery();
            if (query == null || query.isBlank()) {
                throw new IllegalArgumentException("otpauth URI is missing query parameters.");
            }
            base32Secret = null;
            for (String param : query.split("&")) {
                int eq = param.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String k = URLDecoder.decode(param.substring(0, eq), StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
                String v = URLDecoder.decode(param.substring(eq + 1), StandardCharsets.UTF_8);
                switch (k) {
                    case "secret" -> base32Secret = v;
                    case "algorithm" -> algorithm = mapAlgorithm(v);
                    case "digits" -> {
                        int parsedDigits = Integer.parseInt(v);
                        if (parsedDigits != 6 && parsedDigits != 8) {
                            throw new IllegalArgumentException("TOTP digits must be 6 or 8.");
                        }
                        digits = parsedDigits;
                    }
                    case "period" -> {
                        int parsedPeriod = Integer.parseInt(v);
                        if (parsedPeriod <= 0 || parsedPeriod > 300) {
                            throw new IllegalArgumentException("TOTP period must be between 1 and 300 seconds.");
                        }
                        period = parsedPeriod;
                    }
                    default -> {
                    }
                }
            }
            if (base32Secret == null || base32Secret.isBlank()) {
                throw new IllegalArgumentException("otpauth URI is missing the secret parameter.");
            }
        }

        byte[] key = decodeBase32(base32Secret);
        if (key.length == 0) {
            throw new IllegalArgumentException("TOTP secret decoded to an empty key.");
        }
        return new TotpSpec(key, algorithm, digits, period);
    }

    public static boolean isValid(String secretOrUri) {
        if (secretOrUri == null || secretOrUri.isBlank()) {
            return false;
        }
        try {
            TotpSpec spec = parse(secretOrUri);
            Arrays.fill(spec.keyBytes(), (byte) 0);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static String normalizeForStorage(String secretOrUri) {
        if (secretOrUri == null || secretOrUri.isBlank()) {
            return "";
        }
        String trimmed = secretOrUri.trim();
        TotpSpec spec = parse(trimmed);
        Arrays.fill(spec.keyBytes(), (byte) 0);
        if (trimmed.toLowerCase(Locale.ROOT).startsWith("otpauth://")) {
            return trimmed;
        }
        return trimmed.replaceAll("[\\s-]+", "").toUpperCase(Locale.ROOT);
    }

    public static TotpSnapshot generate(String secretOrUri, Instant now) {
        TotpSpec spec = parse(secretOrUri);
        try {
            long epochSeconds = (now != null ? now : Instant.now()).getEpochSecond();
            long counter = Math.floorDiv(epochSeconds, spec.periodSeconds());
            int elapsed = (int) Math.floorMod(epochSeconds, spec.periodSeconds());
            int remaining = spec.periodSeconds() - elapsed;
            double fraction = remaining / (double) spec.periodSeconds();
            String code = computeHotp(spec.keyBytes(), counter, spec.algorithm(), spec.digits());
            return new TotpSnapshot(code, spec.periodSeconds(), remaining, fraction);
        } finally {
            Arrays.fill(spec.keyBytes(), (byte) 0);
        }
    }

    private static String computeHotp(byte[] key, long counter, String algorithm, int digits) {
        try {
            byte[] counterBytes = ByteBuffer.allocate(8).putLong(counter).array();
            Mac mac = Mac.getInstance(algorithm);
            mac.init(new SecretKeySpec(key, algorithm));
            byte[] hmac = mac.doFinal(counterBytes);

            int offset = hmac[hmac.length - 1] & 0x0F;
            int binary = ((hmac[offset] & 0x7F) << 24)
                    | ((hmac[offset + 1] & 0xFF) << 16)
                    | ((hmac[offset + 2] & 0xFF) << 8)
                    | (hmac[offset + 3] & 0xFF);
            int mod = (int) Math.pow(10, digits);
            int otp = binary % mod;
            return String.format(Locale.ROOT, "%0" + digits + "d", otp);
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Failed to compute TOTP code.", e);
        }
    }

    private static String mapAlgorithm(String alg) {
        return switch (alg.trim().toUpperCase(Locale.ROOT)) {
            case "SHA1", "HMACSHA1" -> "HmacSHA1";
            case "SHA256", "HMACSHA256" -> "HmacSHA256";
            case "SHA512", "HMACSHA512" -> "HmacSHA512";
            default -> throw new IllegalArgumentException("Unsupported TOTP algorithm: " + alg);
        };
    }

    static byte[] decodeBase32(String input) {
        String clean = input.replaceAll("[\\s-]+", "").replaceAll("=+$", "").toUpperCase(Locale.ROOT);
        if (clean.isEmpty()) {
            throw new IllegalArgumentException("TOTP secret cannot be empty.");
        }
        int outLen = (clean.length() * 5) / 8;
        byte[] out = new byte[outLen];
        int buffer = 0;
        int bitsLeft = 0;
        int idx = 0;

        for (int i = 0; i < clean.length(); i++) {
            char c = clean.charAt(i);
            int val;
            if (c >= 'A' && c <= 'Z') {
                val = c - 'A';
            } else if (c >= '2' && c <= '7') {
                val = 26 + (c - '2');
            } else {
                throw new IllegalArgumentException("Invalid Base32 character in TOTP secret: '" + c + "'");
            }
            buffer = (buffer << 5) | val;
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                out[idx++] = (byte) ((buffer >> (bitsLeft - 8)) & 0xFF);
                bitsLeft -= 8;
            }
        }
        return out;
    }
}
