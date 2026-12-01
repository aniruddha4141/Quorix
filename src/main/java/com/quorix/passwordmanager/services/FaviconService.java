package com.quorix.passwordmanager.services;

import javafx.application.Platform;
import javafx.scene.image.Image;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Asynchronously fetches and caches website favicons/logos when an active internet connection
 * and valid domain are available, falling back cleanly to monogram initials when offline.
 */
public final class FaviconService {

    private static final Map<String, String> KNOWN_ISSUER_DOMAINS = Map.ofEntries(
            Map.entry("google", "google.com"),
            Map.entry("github", "github.com"),
            Map.entry("microsoft", "microsoft.com"),
            Map.entry("apple", "apple.com"),
            Map.entry("amazon", "amazon.com"),
            Map.entry("aws", "aws.amazon.com"),
            Map.entry("discord", "discord.com"),
            Map.entry("proton", "proton.me"),
            Map.entry("protonmail", "proton.me"),
            Map.entry("cloudflare", "cloudflare.com"),
            Map.entry("figma", "figma.com"),
            Map.entry("bitwarden", "bitwarden.com"),
            Map.entry("1password", "1password.com"),
            Map.entry("dropbox", "dropbox.com"),
            Map.entry("slack", "slack.com"),
            Map.entry("notion", "notion.so"),
            Map.entry("reddit", "reddit.com"),
            Map.entry("x", "x.com"),
            Map.entry("twitter", "x.com"),
            Map.entry("linkedin", "linkedin.com"),
            Map.entry("paypal", "paypal.com"),
            Map.entry("stripe", "stripe.com"),
            Map.entry("twitch", "twitch.tv"),
            Map.entry("steam", "steampowered.com"),
            Map.entry("spotify", "spotify.com"),
            Map.entry("netflix", "netflix.com"),
            Map.entry("gitlab", "gitlab.com"),
            Map.entry("digitalocean", "digitalocean.com")
    );

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static final ConcurrentHashMap<String, CompletableFuture<Optional<Image>>> CACHE = new ConcurrentHashMap<>();

    private FaviconService() {
    }

    /**
     * Resolves a clean domain (e.g. {@code boot.dev}) from a URL, host string, or known 2FA issuer name.
     */
    public static String resolveDomain(String urlOrIssuer) {
        if (urlOrIssuer == null || urlOrIssuer.isBlank()) {
            return "";
        }
        String trimmed = urlOrIssuer.trim();
        if (trimmed.contains("://") || trimmed.contains(".")) {
            try {
                String candidate = trimmed.contains("://") ? trimmed : "https://" + trimmed;
                String host = URI.create(candidate).getHost();
                if (host != null && host.contains(".")) {
                    String clean = host.toLowerCase(Locale.ROOT);
                    return clean.startsWith("www.") ? clean.substring(4) : clean;
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        String lower = trimmed.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        for (Map.Entry<String, String> entry : KNOWN_ISSUER_DOMAINS.entrySet()) {
            if (lower.equals(entry.getKey()) || lower.contains(entry.getKey())) {
                return entry.getValue();
            }
        }
        return "";
    }

    public static void loadLogoAsync(String urlOrIssuer, Consumer<Image> onLoadedOnFx) {
        String domain = resolveDomain(urlOrIssuer);
        if (domain.isEmpty()) {
            return;
        }
        CompletableFuture<Optional<Image>> future = CACHE.computeIfAbsent(domain, FaviconService::fetchDomainLogo);
        future.thenAccept(opt -> opt.ifPresent(img -> Platform.runLater(() -> onLoadedOnFx.accept(img))));
    }

    private static CompletableFuture<Optional<Image>> fetchDomainLogo(String domain) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                String encoded = URLEncoder.encode(domain, StandardCharsets.UTF_8);
                String url = "https://www.google.com/s2/favicons?domain=" + encoded + "&sz=64";
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofSeconds(4))
                        .header("User-Agent", "Quorix-Desktop")
                        .GET()
                        .build();
                HttpResponse<byte[]> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
                if (resp.statusCode() == 200 && resp.body() != null && resp.body().length > 100) {
                    Image img = new Image(new ByteArrayInputStream(resp.body()));
                    if (!img.isError() && img.getWidth() >= 16 && img.getHeight() >= 16) {
                        return Optional.of(img);
                    }
                }
            } catch (Exception ignored) {
                // Offline, DNS failure, or timeout — silently keep monogram badge
            }
            return Optional.empty();
        });
    }
}
