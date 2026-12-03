package dev.geoverse.geoserver.portolan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.URI;
import org.junit.jupiter.api.Test;

class PortolanRemoteAccessPolicyTest {
    @Test
    void rejectsNonHttpAndPrivateAddressesByDefault() {
        PortolanRemoteAccessPolicy policy = new PortolanRemoteAccessPolicy(false);

        assertThrows(IllegalArgumentException.class, () -> policy.validate(URI.create("file:///tmp/catalog.json")));
        assertThrows(
                IllegalArgumentException.class, () -> policy.validate(URI.create("http://127.0.0.1/catalog.json")));
        assertThrows(
                IllegalArgumentException.class, () -> policy.validate(URI.create("http://localhost/catalog.json")));
    }

    @Test
    void laboratoryModeAllowsPrivateHttpButStillRejectsOtherSchemes() {
        PortolanRemoteAccessPolicy policy = new PortolanRemoteAccessPolicy(true);

        URI local = URI.create("http://127.0.0.1/catalog.json");
        assertEquals(local, policy.validate(local));
        assertThrows(
                IllegalArgumentException.class, () -> policy.validate(URI.create("ftp://example.test/catalog.json")));
    }
}
