package com.nammakovai.security;

import jakarta.servlet.http.HttpServletRequest;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.HexFormat;

/**
 * The internet address a request comes from. In production Nginx stands in front of us and passes
 * the real address on; see "forward-headers-strategy" in application-prod.yaml.
 */
public final class ClientAddress {

    private ClientAddress() {
    }

    public static String of(HttpServletRequest request) {
        return shorten(request.getRemoteAddr());
    }

    /**
     * An IPv6 customer gets at least 18 quintillion addresses (a "/64"), and could use a new one
     * for every guess. The first half is the same for all of them, so we only look at that.
     */
    static String shorten(String address) {
        if (address == null || !address.contains(":")) {
            return String.valueOf(address);
        }
        try {
            // Never asks a name server: it does so for names only, and those have no colon.
            InetAddress parsed = InetAddress.getByName(address);
            return parsed instanceof Inet6Address
                    ? HexFormat.of().formatHex(Arrays.copyOf(parsed.getAddress(), 8))
                    : parsed.getHostAddress();
        } catch (UnknownHostException notAnAddress) {
            return address;
        }
    }
}
