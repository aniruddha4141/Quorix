package com.quorix.passwordmanager.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quorix.passwordmanager.configuration.AppPaths;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Checks the public GitHub Releases API for newer Quorix versions without sending any telemetry.
 */
public class UpdateCheckService {

    public static final String LATEST_RELEASE_API =
            "https://api.github.com/repos/aniruddha4141/Quorix/releases/latest";
    public static final String RELEASES_PAGE_URL =
            "https://github.com/aniruddha4141/Quorix/releases/latest";

    public record UpdateInfo(String latestVersion, String releaseTitle, String releaseUrl) {
    }

    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(4))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private final ObjectMapper mapper = new ObjectMapper();

    private volatile UpdateInfo availableUpdate;

    public Optional<UpdateInfo> getAvailableUpdate() {
        return Optional.ofNullable(availableUpdate);
    }

    public CompletableFuture<Optional<UpdateInfo>> checkForUpdatesAsync() {
        return CompletableFuture.supplyAsync(this::checkNowSilent);
    }

    public Optional<UpdateInfo> checkNowSilent() {
        try {
            return checkNow();
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }

    public Optional<UpdateInfo> checkNow() throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(LATEST_RELEASE_API))
                .timeout(Duration.ofSeconds(5))
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Quorix-Desktop/" + AppPaths.APP_VERSION)
                .GET()
                .build();

        HttpResponse<String> resp = HTTP_CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() != 200) {
            return Optional.empty();
        }

        JsonNode root = mapper.readTree(resp.body());
        String tag = root.path("tag_name").asText("");
        String htmlUrl = root.path("html_url").asText(RELEASES_PAGE_URL);
        String name = root.path("name").asText(tag);
        if (tag.isBlank()) {
            return Optional.empty();
        }

        Optional<UpdateInfo> parsed = evaluateRelease(AppPaths.APP_VERSION, tag, name, htmlUrl);
        this.availableUpdate = parsed.orElse(null);
        return parsed;
    }

    public static Optional<UpdateInfo> evaluateRelease(String currentVersion, String latestTag,
                                                       String releaseTitle, String releaseUrl) {
        if (latestTag == null || latestTag.isBlank()) {
            return Optional.empty();
        }
        String cleanLatest = stripPrefix(latestTag);
        String cleanCurrent = stripPrefix(currentVersion);
        if (compareSemver(cleanLatest, cleanCurrent) > 0) {
            String url = (releaseUrl == null || releaseUrl.isBlank()) ? RELEASES_PAGE_URL : releaseUrl;
            String title = (releaseTitle == null || releaseTitle.isBlank()) ? "Quorix v" + cleanLatest : releaseTitle;
            return Optional.of(new UpdateInfo(cleanLatest, title, url));
        }
        return Optional.empty();
    }

    static int compareSemver(String left, String right) {
        String lNoMeta = stripBuildMetadata(left);
        String rNoMeta = stripBuildMetadata(right);

        int lDash = lNoMeta.indexOf('-');
        int rDash = rNoMeta.indexOf('-');
        String lCore = lDash >= 0 ? lNoMeta.substring(0, lDash) : lNoMeta;
        String rCore = rDash >= 0 ? rNoMeta.substring(0, rDash) : rNoMeta;

        String[] a = lCore.split("\\.");
        String[] b = rCore.split("\\.");
        int len = Math.max(a.length, b.length);
        for (int i = 0; i < len; i++) {
            int av = i < a.length ? parsePart(a[i]) : 0;
            int bv = i < b.length ? parsePart(b[i]) : 0;
            if (av != bv) {
                return Integer.compare(av, bv);
            }
        }

        String lPre = lDash >= 0 ? lNoMeta.substring(lDash + 1) : "";
        String rPre = rDash >= 0 ? rNoMeta.substring(rDash + 1) : "";
        if (lPre.isEmpty() && rPre.isEmpty()) {
            return 0;
        }
        if (lPre.isEmpty()) {
            return 1; // stable > pre-release
        }
        if (rPre.isEmpty()) {
            return -1; // pre-release < stable
        }
        return comparePreRelease(lPre.split("\\."), rPre.split("\\."));
    }

    private static int comparePreRelease(String[] a, String[] b) {
        int len = Math.min(a.length, b.length);
        for (int i = 0; i < len; i++) {
            String left = a[i];
            String right = b[i];
            boolean lNum = isNumeric(left);
            boolean rNum = isNumeric(right);
            if (lNum && rNum) {
                int cmp = new java.math.BigInteger(left).compareTo(new java.math.BigInteger(right));
                if (cmp != 0) {
                    return cmp;
                }
            } else if (lNum) {
                return -1; // numeric < non-numeric per SemVer 2.0.0
            } else if (rNum) {
                return 1;
            } else {
                int cmp = left.compareTo(right);
                if (cmp != 0) {
                    return cmp;
                }
            }
        }
        return Integer.compare(a.length, b.length);
    }

    private static boolean isNumeric(String s) {
        if (s.isEmpty()) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static String stripPrefix(String v) {
        String trimmed = v == null ? "" : v.trim();
        return (trimmed.startsWith("v") || trimmed.startsWith("V")) ? trimmed.substring(1) : trimmed;
    }

    private static String stripBuildMetadata(String v) {
        if (v == null) {
            return "";
        }
        int plus = v.indexOf('+');
        return plus >= 0 ? v.substring(0, plus) : v;
    }

    private static int parsePart(String part) {
        try {
            return Integer.parseInt(part.replaceAll("[^0-9]", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
