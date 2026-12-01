package com.quorix.passwordmanager.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.LuminanceSource;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.NotFoundException;
import com.google.zxing.Result;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.quorix.passwordmanager.models.TotpEntry;
import com.quorix.passwordmanager.security.TotpService;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Imports 2FA / TOTP keys from Google Authenticator ({@code otpauth-migration://}),
 * standard {@code otpauth://totp/...} URI lists, Aegis JSON, 2FAS JSON, and generic CSV/JSON exports.
 */
public class TotpImportService {

    public record ParsedTotpKey(String issuer, String accountName, String secretOrUri) {
    }

    public record TotpImportPreview(String detectedSource, List<ParsedTotpKey> keys) {
    }

    private static final char[] BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".toCharArray();

    private final VaultService vaultService;
    private final ObjectMapper mapper = new ObjectMapper();

    public TotpImportService(VaultService vaultService) {
        this.vaultService = vaultService;
    }

    public TotpImportPreview parseFile(Path file) {
        if (file == null || !Files.exists(file)) {
            throw new IllegalArgumentException("Selected 2FA export file does not exist.");
        }
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg")
                || name.endsWith(".bmp") || name.endsWith(".gif")) {
            try {
                BufferedImage img = ImageIO.read(file.toFile());
                if (img == null) {
                    throw new IllegalArgumentException("Unable to read image file as a valid QR screenshot.");
                }
                return parseQrImage(img);
            } catch (IOException e) {
                throw new IllegalStateException("Unable to read QR image: " + e.getMessage(), e);
            }
        }
        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            return parseText(raw);
        } catch (IOException e) {
            throw new IllegalStateException("Unable to read 2FA file: " + e.getMessage(), e);
        }
    }

    public TotpImportPreview parseQrImage(BufferedImage image) {
        if (image == null) {
            throw new IllegalArgumentException("No QR code image provided.");
        }
        String decoded = decodeQrPayload(image);
        return parseText(decoded);
    }

    public static String decodeQrPayload(BufferedImage image) {
        Map<DecodeHintType, Object> hints = Map.of(
                DecodeHintType.TRY_HARDER, Boolean.TRUE,
                DecodeHintType.POSSIBLE_FORMATS, List.of(BarcodeFormat.QR_CODE)
        );
        MultiFormatReader reader = new MultiFormatReader();
        LuminanceSource source = new BufferedImageLuminanceSource(image);
        try {
            Result res = reader.decode(new BinaryBitmap(new HybridBinarizer(source)), hints);
            return res.getText();
        } catch (NotFoundException firstMiss) {
            try {
                Result inverted = reader.decode(new BinaryBitmap(new HybridBinarizer(source.invert())), hints);
                return inverted.getText();
            } catch (NotFoundException secondMiss) {
                throw new IllegalArgumentException(
                        "No QR code found in the image. Make sure the full QR code is clear and uncropped.");
            }
        }
    }

    public TotpImportPreview parseText(String rawInput) {
        if (rawInput == null || rawInput.isBlank()) {
            throw new IllegalArgumentException("Input is empty.");
        }
        String text = rawInput.startsWith("\uFEFF") ? rawInput.substring(1).trim() : rawInput.trim();

        if (text.startsWith("{") || text.startsWith("[")) {
            return parseJson(text);
        }
        if (hasOtpAuthUriLine(text)) {
            return parseUriLines(text);
        }
        if (text.contains(",") && text.contains("\n")) {
            return parseCsv(text);
        }
        // Single raw Base32 key fallback
        String normalized = TotpService.normalizeForStorage(text);
        return new TotpImportPreview("Manual Base32 Key", List.of(new ParsedTotpKey("2FA Account", "", normalized)));
    }

    private static boolean hasOtpAuthUriLine(String text) {
        for (String line : text.split("\\R+")) {
            String lower = line.trim().toLowerCase(Locale.ROOT);
            if (lower.startsWith("otpauth-migration://") || lower.startsWith("otpauth://")) {
                return true;
            }
        }
        return false;
    }

    public int importKeys(TotpImportPreview preview) {
        List<TotpEntry> existing = vaultService.listTotpEntries();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (TotpEntry e : existing) {
            seen.add(dedupKey(e.getIssuer(), e.getAccountName(), e.getSecret()));
        }
        int imported = 0;
        for (ParsedTotpKey key : preview.keys()) {
            String dk = dedupKey(key.issuer(), key.accountName(), key.secretOrUri());
            if (!seen.add(dk)) {
                continue;
            }
            vaultService.addTotpEntry(key.issuer(), key.accountName(), key.secretOrUri());
            imported++;
        }
        return imported;
    }

    private static String dedupKey(String issuer, String accountName, String secretOrUri) {
        String normIssuer = issuer == null ? "" : issuer.trim().toLowerCase(Locale.ROOT);
        String normAccount = accountName == null ? "" : accountName.trim().toLowerCase(Locale.ROOT);
        String normSecret;
        try {
            byte[] keyBytes = TotpService.parse(secretOrUri).keyBytes();
            normSecret = Base64.getEncoder().encodeToString(keyBytes);
        } catch (RuntimeException ex) {
            normSecret = secretOrUri == null ? "" : secretOrUri.trim().toUpperCase(Locale.ROOT);
        }
        return normIssuer + "\0" + normAccount + "\0" + normSecret;
    }

    private TotpImportPreview parseUriLines(String text) {
        List<ParsedTotpKey> keys = new ArrayList<>();
        String source = "otpauth:// URI Export";
        for (String line : text.split("\\R+")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String lower = trimmed.toLowerCase(Locale.ROOT);
            if (lower.startsWith("otpauth-migration://")) {
                source = "Google Authenticator Migration";
                keys.addAll(decodeGoogleMigrationUri(trimmed));
            } else if (lower.startsWith("otpauth://totp/")) {
                keys.add(parseOtpAuthUri(trimmed));
            }
        }
        if (keys.isEmpty()) {
            throw new IllegalArgumentException("No valid TOTP keys found in the provided URIs.");
        }
        return new TotpImportPreview(source, keys);
    }

    private ParsedTotpKey parseOtpAuthUri(String uriStr) {
        TotpService.parse(uriStr);
        URI uri = URI.create(uriStr);
        String rawPath = uri.getRawPath();
        String label = (rawPath != null && rawPath.startsWith("/")) ? rawPath.substring(1) : (rawPath != null ? rawPath : "");
        label = URLDecoder.decode(label.replace("+", "%2B"), StandardCharsets.UTF_8);

        String issuerFromLabel = "";
        String account = label;
        int colon = label.indexOf(':');
        if (colon >= 0) {
            issuerFromLabel = label.substring(0, colon).trim();
            account = label.substring(colon + 1).trim();
        }

        String issuerParam = "";
        String query = uri.getRawQuery();
        if (query != null) {
            for (String p : query.split("&")) {
                int eq = p.indexOf('=');
                if (eq > 0 && "issuer".equalsIgnoreCase(p.substring(0, eq))) {
                    issuerParam = URLDecoder.decode(p.substring(eq + 1), StandardCharsets.UTF_8).trim();
                }
            }
        }
        String issuer = !issuerParam.isEmpty() ? issuerParam : (!issuerFromLabel.isEmpty() ? issuerFromLabel : "2FA Account");
        return new ParsedTotpKey(issuer, account, uriStr);
    }

    private TotpImportPreview parseJson(String json) {
        try {
            JsonNode root = mapper.readTree(json);
            List<ParsedTotpKey> keys = new ArrayList<>();

            // Aegis Authenticator JSON: { "db": { "entries": [...] } }
            JsonNode aegisEntries = root.path("db").path("entries");
            if (aegisEntries.isArray()) {
                for (JsonNode e : aegisEntries) {
                    if (!"totp".equalsIgnoreCase(e.path("type").asText("totp"))) {
                        continue;
                    }
                    String issuer = e.path("issuer").asText("");
                    String name = e.path("name").asText("");
                    JsonNode info = e.path("info");
                    String secret = info.path("secret").asText("");
                    if (secret.isBlank()) {
                        continue;
                    }
                    String algo = info.path("algo").asText("SHA1");
                    int digits = info.path("digits").asInt(6);
                    int period = info.path("period").asInt(30);
                    String uri = buildOtpAuthUri(issuer.isBlank() ? name : issuer, name, secret, algo, digits, period);
                    if (!TotpService.isValid(uri)) {
                        continue;
                    }
                    keys.add(new ParsedTotpKey(issuer.isBlank() ? name : issuer, name, uri));
                }
                if (!keys.isEmpty()) {
                    return new TotpImportPreview("Aegis Authenticator JSON", keys);
                }
            }

            // 2FAS Auth JSON: { "services": [...] }
            JsonNode twoFas = root.path("services");
            if (twoFas.isArray()) {
                for (JsonNode s : twoFas) {
                    JsonNode otp = s.path("otp");
                    if (!"TOTP".equalsIgnoreCase(otp.path("tokenType").asText("TOTP"))) {
                        continue;
                    }
                    String issuer = s.path("name").asText("");
                    String account = otp.path("account").asText("");
                    String secret = otp.path("secret").asText("");
                    if (secret.isBlank()) {
                        continue;
                    }
                    String algo = otp.path("algorithm").asText("SHA1");
                    int digits = otp.path("digits").asInt(6);
                    int period = otp.path("period").asInt(30);
                    String uri = buildOtpAuthUri(issuer.isBlank() ? "2FA Account" : issuer, account, secret, algo, digits, period);
                    if (!TotpService.isValid(uri)) {
                        continue;
                    }
                    keys.add(new ParsedTotpKey(issuer.isBlank() ? "2FA Account" : issuer, account, uri));
                }
                if (!keys.isEmpty()) {
                    return new TotpImportPreview("2FAS Authenticator JSON", keys);
                }
            }

            // Generic JSON array or { "accounts" / "entries" / "items": [...] }
            JsonNode arr = root.isArray() ? root
                    : root.has("accounts") ? root.get("accounts")
                    : root.has("entries") ? root.get("entries")
                    : root.get("items");
            if (arr != null && arr.isArray()) {
                for (JsonNode item : arr) {
                    String secret = firstNonBlank(item, "secret", "totpSecret", "otpSecret", "key");
                    if (secret.isBlank() || !TotpService.isValid(secret)) {
                        continue;
                    }
                    String issuer = firstNonBlank(item, "issuer", "service", "name", "title");
                    String account = firstNonBlank(item, "account", "accountName", "username", "email", "label");
                    keys.add(new ParsedTotpKey(issuer.isBlank() ? "2FA Account" : issuer, account,
                            TotpService.normalizeForStorage(secret)));
                }
                if (!keys.isEmpty()) {
                    return new TotpImportPreview("Authenticator JSON", keys);
                }
            }

            throw new IllegalArgumentException("No valid TOTP secrets found in JSON export.");
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid JSON format: " + e.getMessage(), e);
        }
    }

    private TotpImportPreview parseCsv(String text) {
        List<List<String>> rows = CsvImportService.parseCsvRows(text);
        if (rows.size() < 2) {
            throw new IllegalArgumentException("CSV contains no 2FA entries.");
        }
        Map<String, Integer> col = new HashMap<>();
        List<String> headers = rows.get(0);
        for (int i = 0; i < headers.size(); i++) {
            col.put(headers.get(i).trim().toLowerCase(Locale.ROOT), i);
        }
        List<ParsedTotpKey> keys = new ArrayList<>();
        for (int r = 1; r < rows.size(); r++) {
            List<String> row = rows.get(r);
            String secret = getFirstCol(row, col, "secret", "totp", "otpauth", "key");
            if (secret.isBlank() || !TotpService.isValid(secret)) {
                continue;
            }
            String issuer = getFirstCol(row, col, "issuer", "service", "name", "title");
            String account = getFirstCol(row, col, "account", "username", "email", "label");
            keys.add(new ParsedTotpKey(issuer.isBlank() ? "2FA Account" : issuer, account,
                    TotpService.normalizeForStorage(secret)));
        }
        if (keys.isEmpty()) {
            throw new IllegalArgumentException("No valid TOTP keys found in CSV.");
        }
        return new TotpImportPreview("2FA CSV Export", keys);
    }

    /**
     * Decodes Google Authenticator's {@code otpauth-migration://offline?data=...} Protobuf payload
     * without requiring external protobuf dependencies.
     */
    public static List<ParsedTotpKey> decodeGoogleMigrationUri(String migrationUri) {
        URI uri = URI.create(migrationUri.trim());
        String query = uri.getRawQuery();
        if (query == null) {
            throw new IllegalArgumentException("Invalid Google Authenticator migration URI.");
        }
        String dataB64 = null;
        for (String param : query.split("&")) {
            int eq = param.indexOf('=');
            if (eq > 0 && "data".equalsIgnoreCase(param.substring(0, eq))) {
                dataB64 = URLDecoder.decode(param.substring(eq + 1), StandardCharsets.UTF_8);
                break;
            }
        }
        if (dataB64 == null || dataB64.isBlank()) {
            throw new IllegalArgumentException("Google Authenticator migration URI is missing 'data' parameter.");
        }
        String normalizedB64 = dataB64.trim().replace(' ', '+').replace('-', '+').replace('_', '/');
        byte[] payload = Base64.getDecoder().decode(normalizedB64);
        List<ParsedTotpKey> results = new ArrayList<>();

        int pos = 0;
        while (pos < payload.length) {
            long tag = readVarint(payload, pos);
            pos += varintSize(payload, pos);
            int fieldNum = (int) (tag >>> 3);
            int wireType = (int) (tag & 0x07);
            if (fieldNum == 1 && wireType == 2) {
                long rawLen = readVarint(payload, pos);
                pos += varintSize(payload, pos);
                if (rawLen < 0 || rawLen > payload.length - pos) {
                    throw new IllegalArgumentException("Truncated Google Authenticator payload.");
                }
                int len = (int) rawLen;
                ParsedTotpKey entry = parseGoogleOtpParams(payload, pos, pos + len);
                if (entry != null) {
                    results.add(entry);
                }
                pos += len;
            } else {
                pos = skipField(payload, pos, wireType);
            }
        }
        return results;
    }

    private static ParsedTotpKey parseGoogleOtpParams(byte[] buf, int start, int end) {
        byte[] secretBytes = null;
        String name = "";
        String issuer = "";
        int algCode = 1;
        int digitsCode = 1;
        int typeCode = 2;

        int pos = start;
        while (pos < end) {
            long tag = readVarint(buf, pos);
            pos += varintSize(buf, pos);
            int fieldNum = (int) (tag >>> 3);
            int wireType = (int) (tag & 0x07);
            switch (fieldNum) {
                case 1 -> {
                    int len = readLengthDelimitedSize(buf, pos, end, wireType, fieldNum);
                    pos += varintSize(buf, pos);
                    secretBytes = new byte[len];
                    System.arraycopy(buf, pos, secretBytes, 0, len);
                    pos += len;
                }
                case 2 -> {
                    int len = readLengthDelimitedSize(buf, pos, end, wireType, fieldNum);
                    pos += varintSize(buf, pos);
                    name = new String(buf, pos, len, StandardCharsets.UTF_8);
                    pos += len;
                }
                case 3 -> {
                    int len = readLengthDelimitedSize(buf, pos, end, wireType, fieldNum);
                    pos += varintSize(buf, pos);
                    issuer = new String(buf, pos, len, StandardCharsets.UTF_8);
                    pos += len;
                }
                case 4 -> {
                    requireWireType(wireType, 0, fieldNum);
                    algCode = (int) readVarint(buf, pos);
                    pos += varintSize(buf, pos);
                }
                case 5 -> {
                    requireWireType(wireType, 0, fieldNum);
                    digitsCode = (int) readVarint(buf, pos);
                    pos += varintSize(buf, pos);
                }
                case 6 -> {
                    requireWireType(wireType, 0, fieldNum);
                    typeCode = (int) readVarint(buf, pos);
                    pos += varintSize(buf, pos);
                }
                default -> {
                    pos = skipField(buf, pos, wireType);
                    if (pos > end) {
                        throw new IllegalArgumentException("Truncated Google Authenticator OTP entry.");
                    }
                }
            }
        }

        if (secretBytes == null || secretBytes.length == 0 || typeCode == 1) {
            return null;
        }
        String base32 = encodeBase32(secretBytes);
        String algo = switch (algCode) {
            case 2 -> "SHA256";
            case 3 -> "SHA512";
            default -> "SHA1";
        };
        int digits = (digitsCode == 2) ? 8 : 6;
        String cleanIssuer = !issuer.isBlank() ? issuer.trim() : extractIssuerFromName(name);
        String cleanAccount = extractAccountFromName(name);
        String uri = buildOtpAuthUri(cleanIssuer, cleanAccount, base32, algo, digits, 30);
        return new ParsedTotpKey(cleanIssuer, cleanAccount, uri);
    }

    private static String buildOtpAuthUri(String issuer, String account, String base32Secret,
                                          String algo, int digits, int period) {
        String safeIssuer = (issuer == null || issuer.isBlank()) ? "2FA Account" : issuer.trim();
        String label = (account == null || account.isBlank()) ? safeIssuer : safeIssuer + ":" + account.trim();
        return "otpauth://totp/" + urlEncode(label)
                + "?secret=" + base32Secret.replaceAll("[\\s-]+", "").toUpperCase(Locale.ROOT)
                + "&issuer=" + urlEncode(safeIssuer)
                + "&algorithm=" + algo.toUpperCase(Locale.ROOT)
                + "&digits=" + digits
                + "&period=" + period;
    }

    private static String urlEncode(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String extractIssuerFromName(String name) {
        int colon = name.indexOf(':');
        return colon > 0 ? name.substring(0, colon).trim() : (name.isBlank() ? "Google Authenticator" : name.trim());
    }

    private static String extractAccountFromName(String name) {
        int colon = name.indexOf(':');
        return colon >= 0 ? name.substring(colon + 1).trim() : name.trim();
    }

    private static long readVarint(byte[] buf, int pos) {
        long result = 0;
        int shift = 0;
        while (pos < buf.length) {
            int b = buf[pos++] & 0xFF;
            result |= (long) (b & 0x7F) << shift;
            if ((b & 0x80) == 0) {
                return result;
            }
            shift += 7;
        }
        throw new IllegalArgumentException("Malformed protobuf varint.");
    }

    private static void requireWireType(int actual, int expected, int fieldNum) {
        if (actual != expected) {
            throw new IllegalArgumentException("Invalid protobuf wire type " + actual + " for field " + fieldNum);
        }
    }

    private static int readLengthDelimitedSize(byte[] buf, int pos, int end, int wireType, int fieldNum) {
        requireWireType(wireType, 2, fieldNum);
        long rawLen = readVarint(buf, pos);
        int vsize = varintSize(buf, pos);
        if (rawLen < 0 || rawLen > end - (pos + vsize)) {
            throw new IllegalArgumentException("Truncated or invalid protobuf field length for field " + fieldNum);
        }
        return (int) rawLen;
    }

    private static int varintSize(byte[] buf, int pos) {
        int count = 0;
        while (pos + count < buf.length) {
            if ((buf[pos + count] & 0x80) == 0) {
                return count + 1;
            }
            count++;
        }
        throw new IllegalArgumentException("Malformed protobuf varint.");
    }

    private static int skipField(byte[] buf, int pos, int wireType) {
        return switch (wireType) {
            case 0 -> pos + varintSize(buf, pos);
            case 1 -> {
                if (pos + 8 > buf.length) {
                    throw new IllegalArgumentException("Truncated protobuf 64-bit field.");
                }
                yield pos + 8;
            }
            case 2 -> {
                long rawLen = readVarint(buf, pos);
                int vsize = varintSize(buf, pos);
                if (rawLen < 0 || rawLen > buf.length - (pos + vsize)) {
                    throw new IllegalArgumentException("Truncated or invalid protobuf length-delimited field.");
                }
                yield pos + vsize + (int) rawLen;
            }
            case 5 -> {
                if (pos + 4 > buf.length) {
                    throw new IllegalArgumentException("Truncated protobuf 32-bit field.");
                }
                yield pos + 4;
            }
            default -> throw new IllegalArgumentException("Unsupported protobuf wire type: " + wireType);
        };
    }

    static String encodeBase32(byte[] data) {
        StringBuilder out = new StringBuilder((data.length * 8 + 4) / 5);
        int buffer = 0;
        int bitsLeft = 0;
        for (byte b : data) {
            buffer = (buffer << 8) | (b & 0xFF);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                out.append(BASE32_ALPHABET[(buffer >> (bitsLeft - 5)) & 0x1F]);
                bitsLeft -= 5;
            }
        }
        if (bitsLeft > 0) {
            out.append(BASE32_ALPHABET[(buffer << (5 - bitsLeft)) & 0x1F]);
        }
        return out.toString();
    }

    private static String firstNonBlank(JsonNode node, String... keys) {
        for (String k : keys) {
            String v = node.path(k).asText("");
            if (!v.isBlank()) {
                return v.trim();
            }
        }
        return "";
    }

    private static String getFirstCol(List<String> row, Map<String, Integer> col, String... keys) {
        for (String k : keys) {
            Integer idx = col.get(k);
            if (idx != null && idx >= 0 && idx < row.size()) {
                String val = row.get(idx).trim();
                if (!val.isEmpty()) {
                    return val;
                }
            }
        }
        return "";
    }

    private static boolean safeEq(String a, String b) {
        return (a == null ? "" : a.trim()).equalsIgnoreCase(b == null ? "" : b.trim());
    }
}
