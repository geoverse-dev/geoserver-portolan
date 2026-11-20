package io.multivers.geoserver.portolan.web;

import io.multivers.geoserver.portolan.PortolanRemoteAccessPolicy;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** Fetches small remote thumbnails as CSP-compatible data URIs. */
final class PortolanThumbnailFetcher {
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final Set<String> ALLOWED_TYPES = Set.of("image/png", "image/jpeg", "image/webp", "image/gif");
    private static final ConcurrentMap<URI, Optional<String>> CACHE = new ConcurrentHashMap<>();

    private PortolanThumbnailFetcher() {}

    static String fetch(URI source) {
        if (source == null) return null;
        return CACHE.computeIfAbsent(source, PortolanThumbnailFetcher::load).orElse(null);
    }

    private static Optional<String> load(URI source) {
        try {
            URI safe = new PortolanRemoteAccessPolicy(Boolean.getBoolean("GEOSERVER_PORTOLAN_ALLOW_PRIVATE_NETWORKS"))
                    .validate(source);
            HttpURLConnection connection = (HttpURLConnection) safe.toURL().openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout((int) Duration.ofSeconds(4).toMillis());
            connection.setReadTimeout((int) Duration.ofSeconds(8).toMillis());
            connection.setRequestProperty("Accept", "image/png,image/jpeg,image/webp,image/gif");
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) return Optional.empty();
            String type = mediaType(connection.getContentType());
            if (!ALLOWED_TYPES.contains(type)) return Optional.empty();
            long declaredLength = connection.getContentLengthLong();
            if (declaredLength > MAX_BYTES) return Optional.empty();
            try (InputStream input = connection.getInputStream()) {
                byte[] content = input.readNBytes(MAX_BYTES + 1);
                if (content.length > MAX_BYTES) return Optional.empty();
                return Optional.of(
                        "data:" + type + ";base64," + Base64.getEncoder().encodeToString(content));
            } finally {
                connection.disconnect();
            }
        } catch (IOException | IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    private static String mediaType(String contentType) {
        if (contentType == null) return "";
        int separator = contentType.indexOf(';');
        return (separator < 0 ? contentType : contentType.substring(0, separator))
                .trim()
                .toLowerCase();
    }
}
