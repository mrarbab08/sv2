package com.simplify.service.security;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ClientIpResolverTest {

    private final ClientIpResolver resolver = new ClientIpResolver();

    private static HttpServletRequest request(String remoteAddr, String forwardedFor) {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getRemoteAddr()).thenReturn(remoteAddr);
        when(request.getHeader("X-Forwarded-For")).thenReturn(forwardedFor);
        return request;
    }

    @Test
    void noHeaderUsesRemoteAddress() {
        assertEquals("203.0.113.7", resolver.resolve(request("203.0.113.7", null)));
    }

    @Test
    void usesRightmostEntryAndIgnoresForgedLeftEntries() {
        // Attacker supplied "6.6.6.6"; Azure appended the real client address afterwards.
        assertEquals("198.51.100.4",
                resolver.resolve(request("127.0.0.1", "6.6.6.6, 198.51.100.4")));
    }

    @Test
    void stripsPortAddedByProxy() {
        assertEquals("198.51.100.4",
                resolver.resolve(request("127.0.0.1", "198.51.100.4:51234")));
        assertEquals("2001:db8::1",
                resolver.resolve(request("127.0.0.1", "[2001:db8::1]:443")));
    }

    @Test
    void bareIpv6IsKept() {
        assertEquals("2001:db8::2",
                resolver.resolve(request("127.0.0.1", "2001:db8::2")));
    }

    @Test
    void directPublicClientCannotChooseItsBucket() {
        assertEquals("203.0.113.7", resolver.resolve(request("203.0.113.7", "1.2.3.4")));
    }

    @Test
    void headerIsTrustedFromPrivateProxy() {
        assertEquals("1.2.3.4", resolver.resolve(request("10.20.30.40", "1.2.3.4")));
    }

    @Test
    void headerIsTrustedWhenContainerAlreadyRewroteRemoteAddress() {
        // server.forward-headers-strategy=native can expose the client as getRemoteAddr().
        assertEquals("1.2.3.4", resolver.resolve(request("1.2.3.4", "9.9.9.9, 1.2.3.4")));
    }

    @Test
    void malformedHeaderFallsBackToRemoteAddress() {
        assertEquals("203.0.113.7", resolver.resolve(request("203.0.113.7", " , ")));
    }

    @Test
    void trustedProxyDetection() {
        org.junit.jupiter.api.Assertions.assertTrue(ClientIpResolver.isTrustedProxy("127.0.0.1"));
        org.junit.jupiter.api.Assertions.assertTrue(ClientIpResolver.isTrustedProxy("10.1.2.3"));
        org.junit.jupiter.api.Assertions.assertTrue(ClientIpResolver.isTrustedProxy("172.20.1.1"));
        org.junit.jupiter.api.Assertions.assertTrue(ClientIpResolver.isTrustedProxy("192.168.1.10"));
        org.junit.jupiter.api.Assertions.assertTrue(ClientIpResolver.isTrustedProxy("169.254.1.1"));
        org.junit.jupiter.api.Assertions.assertTrue(ClientIpResolver.isTrustedProxy("fd00::1"));
        org.junit.jupiter.api.Assertions.assertFalse(ClientIpResolver.isTrustedProxy("203.0.113.7"));
        org.junit.jupiter.api.Assertions.assertFalse(ClientIpResolver.isTrustedProxy(""));
    }
}
