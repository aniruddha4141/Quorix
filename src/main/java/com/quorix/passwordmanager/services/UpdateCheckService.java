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

    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(4))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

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

        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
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
        String[] a = stripSuffix(left).split("\\.");
        String[] b = stripSuffix(right).split("\\.");
        int len = Math.max(a.length, b.length);
        for (int i = 0; i < len; i++) {
            int av = i < a.length ? parsePart(a[i]) : 0;
            int bv = i < b.length ? parsePart(b[i]) : 0;
            if (av != bv) {
                return Integer.compare(av, bv);
            }
        }
        return 0;
    }

    private static String stripPrefix(String v) {
        String trimmed = v == null ? "" : v.trim();
        return (trimmed.startsWith("v") || trimmed.startsWith("V")) ? trimmed.substring(1) : trimmed;
    }

    private static String stripSuffix(String v) {
        int dash = v.indexOf('-');
        return dash > 0 ? v.substring(0, dash) : v;
    }

    private static int parsePart(String part) {
        try {
            return Integer.parseInt(part.replaceAll("[^0-9]", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
