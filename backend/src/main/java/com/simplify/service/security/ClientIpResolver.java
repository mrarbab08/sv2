package com.simplify.service.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;

/**
 * Resolves the client address used to key the auth rate limiter.
 *
 * <p>Behind Azure App Service the TCP peer is the App Service front end, not the
 * user. Azure <b>appends</b> the client address to {@code X-Forwarded-For}, so the
 * <b>rightmost</b> entry is the only one written by the trusted hop. Entries to its
 * left are supplied by the caller and are never used. The rightmost entry is also
 * stripped of the port some Azure front ends add ({@code 1.2.3.4:5678},
 * {@code [2001:db8::1]:443}).</p>
 *
 * <p>Spoofing guard: the header is honoured only when the direct peer is a trusted
 * proxy address (loopback, RFC1918, link-local, IPv6 ULA/loopback) or when the
 * container already rewrote {@code getRemoteAddr()} to the same rightmost value
 * ({@code server.forward-headers-strategy=native}). A direct public client that
 * forges the header therefore keeps its real address as the bucket key. Even in
 * the worst case the forged header can only rotate the secondary per-IP bucket:
 * the per-account bucket is keyed by the submitted email and is unaffected.</p>
 */
@Component
public class ClientIpResolver {

    private static final String FORWARDED_FOR = "X-Forwarded-For";

    /** The IP the limiter should use for this request. */
    public String resolve(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        String header = request.getHeader(FORWARDED_FOR);
        if (header == null || header.isBlank()) {
            return remote;
        }
        String candidate = rightmostAddress(header);
        if (candidate == null) {
            return remote;
        }
        if (isTrustedProxy(remote) || candidate.equals(remote)) {
            return candidate;
        }
        return remote;
    }

    /** Rightmost non-empty X-Forwarded-For entry, port stripped. */
    static String rightmostAddress(String header) {
        String rightmost = null;
        for (String part : header.split(",")) {
            if (!part.isBlank()) {
                rightmost = part.trim();
            }
        }
        return stripPort(rightmost);
    }

    /** Strips an Azure-added port from an IPv4 or bracketed IPv6 literal. */
    static String stripPort(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String v = value.trim();
        if (v.startsWith("[")) {
            int end = v.indexOf(']');
            return end > 0 ? v.substring(1, end) : null;
        }
        int firstColon = v.indexOf(':');
        if (firstColon > 0 && v.indexOf(':', firstColon + 1) < 0) {
            String host = v.substring(0, firstColon);
            String port = v.substring(firstColon + 1);
            if (isIpv4(host) && port.matches("\\d{1,5}")) {
                return host;
            }
        }
        return v;
    }

    /**
     * Whether an address may be the platform proxy in front of this app.
     * Mirrors Tomcat's default {@code internalProxies} idea: only non-public peers.
     */
    static boolean isTrustedProxy(String address) {
        if (address == null || address.isBlank()) {
            return false;
        }
        try {
            InetAddress ip = InetAddress.getByName(address.trim());
            if (ip.isLoopbackAddress() || ip.isSiteLocalAddress() || ip.isLinkLocalAddress()) {
                return true;
            }
            if (ip instanceof Inet6Address) {
                byte[] bytes = ip.getAddress();
                // fc00::/7 unique-local
                return (bytes[0] & 0xfe) == 0xfc;
            }
            return false;
        } catch (UnknownHostException e) {
            return false;
        }
    }

    private static boolean isIpv4(String value) {
        return value != null && value.matches("\\d{1,3}(\\.\\d{1,3}){3}");
    }
}
