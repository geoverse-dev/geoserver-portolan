package dev.geoverse.geoserver.portolan;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/** URI rules for values written into an exported catalog. */
final class PortolanExportUriPolicy {
    private static final Set<String> SENSITIVE_QUERY_NAMES = Set.of(
            "access_token",
            "api_key",
            "apikey",
            "credential",
            "key",
            "password",
            "secret",
            "signature",
            "token",
            "x-amz-credential",
            "x-amz-signature",
            "x-goog-credential",
            "x-goog-signature");

    private PortolanExportUriPolicy() {}

    static URI requirePublicBase(URI uri) {
        requireHttpsHost(uri, "The public GeoServer URL");
        if (uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalArgumentException(
                    "The public GeoServer URL must not contain credentials, a query, or a fragment.");
        }
        return uri;
    }

    static boolean isPublicSource(String value) {
        try {
            URI uri = URI.create(value);
            requireHttpsHost(uri, "The source URL");
            return uri.getRawUserInfo() == null && !privateHost(uri.getHost()) && !sensitiveQuery(uri.getRawQuery());
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private static void requireHttpsHost(URI uri, String label) {
        if (uri == null || !"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) {
            throw new IllegalArgumentException(label + " must use HTTPS and include a host.");
        }
    }

    private static boolean privateHost(String host) {
        String normalized = host.toLowerCase(Locale.ROOT);
        if (normalized.equals("localhost")
                || normalized.endsWith(".localhost")
                || normalized.endsWith(".local")
                || normalized.endsWith(".internal")) {
            return true;
        }
        if (!numericHost(normalized)) return false;
        try {
            InetAddress address = InetAddress.getByName(normalized);
            if (address.isAnyLocalAddress()
                    || address.isLoopbackAddress()
                    || address.isLinkLocalAddress()
                    || address.isSiteLocalAddress()
                    || address.isMulticastAddress()) {
                return true;
            }
            if (address instanceof Inet6Address) {
                byte first = address.getAddress()[0];
                return (first & 0xfe) == 0xfc;
            }
            return false;
        } catch (UnknownHostException exception) {
            return true;
        }
    }

    private static boolean numericHost(String host) {
        return host.indexOf(':') >= 0 || host.matches("[0-9.]+");
    }

    private static boolean sensitiveQuery(String query) {
        if (query == null || query.isBlank()) return false;
        for (String parameter : query.split("&")) {
            String name = URLDecoder.decode(parameter.split("=", 2)[0], StandardCharsets.UTF_8)
                    .toLowerCase(Locale.ROOT);
            if (SENSITIVE_QUERY_NAMES.contains(name)) return true;
        }
        return false;
    }
}
