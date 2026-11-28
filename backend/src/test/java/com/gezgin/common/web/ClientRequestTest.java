package com.gezgin.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Rate-limit keys derived from client addresses: IPv6 clients are grouped by their /64 network. */
class ClientRequestTest {

    @Test
    void ipv4StaysTheFullAddress() {
        assertThat(ClientRequest.limiterKey("203.0.113.7")).isEqualTo("203.0.113.7");
        assertThat(ClientRequest.limiterKey("127.0.0.1")).isEqualTo("127.0.0.1");
    }

    @Test
    void ipv6AddressesOfOneSlash64ShareAKey() {
        String a = ClientRequest.limiterKey("2001:db8:1:2:aaaa:bbbb:cccc:dddd");
        String b = ClientRequest.limiterKey("2001:0db8:0001:0002:1111:2222:3333:4444");

        assertThat(a).isEqualTo(b).isEqualTo("2001:0db8:0001:0002::/64");
        assertThat(ClientRequest.limiterKey("2001:db8:1:3::1")).isNotEqualTo(a);
        assertThat(ClientRequest.limiterKey("::1")).isEqualTo("0000:0000:0000:0000::/64");
    }

    @Test
    void ipv4MappedIpv6IsTheIpv4Address() {
        assertThat(ClientRequest.limiterKey("::ffff:203.0.113.7")).isEqualTo("203.0.113.7");
    }

    @Test
    void invalidInputIsNeverResolvedAndIsBounded() {
        assertThat(ClientRequest.limiterKey("not an ip")).isEqualTo("not an ip");
        assertThat(ClientRequest.limiterKey("example.com")).isEqualTo("example.com");
        assertThat(ClientRequest.limiterKey("x".repeat(500))).hasSize(64);
        assertThat(ClientRequest.limiterKey(null)).isEqualTo("unknown");
        assertThat(ClientRequest.limiterKey("")).isEmpty();
    }
}
