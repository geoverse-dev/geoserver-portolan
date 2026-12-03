package dev.geoverse.geoserver.portolan;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;

/** Basic SSRF boundary for administrator-configured remote catalog documents. */
public final class PortolanRemoteAccessPolicy {
    private final boolean allowPrivateNetworks;

    public PortolanRemoteAccessPolicy(boolean allowPrivateNetworks) {
        this.allowPrivateNetworks = allowPrivateNetworks;
    }

    public URI validate(URI uri) {
        if (uri == null
                || uri.getHost() == null
                || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))) {
            throw new IllegalArgumentException("Portolan document URL must use HTTP or HTTPS");
        }
        if (!allowPrivateNetworks) {
            try {
                for (InetAddress address : InetAddress.getAllByName(uri.getHost())) {
                    if (address.isAnyLocalAddress()
                            || address.isLoopbackAddress()
                            || address.isLinkLocalAddress()
                            || address.isSiteLocalAddress()
                            || address.isMulticastAddress()) {
                        throw new IllegalArgumentException("Portolan document URL resolves to a private network");
                    }
                }
            } catch (UnknownHostException e) {
                throw new IllegalArgumentException("Cannot resolve Portolan document host", e);
            }
        }
        return uri;
    }
}
