package dev.tim1337.lumio.skyblock.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** The add-on's requests follow a redirect only over HTTPS to the hosts they may reach; another place is never opened. */
class HostRedirectsTest {
	private static final Set<String> HOSTS = Set.of("api.example", "files.example");
	private final List<URI> opened = new ArrayList<>();

	private HostRedirects.Opener<String> redirecting(String location) {
		return at -> {
			opened.add(at);
			return opened.size() == 1 ? new HostRedirects.Hop<>(null, location) : new HostRedirects.Hop<>("answer from " + at.getHost(), null);
		};
	}

	@Test
	void onlyTheAllowedHostsOverHttps() {
		assertTrue(HostRedirects.allowed(URI.create("https://api.example/x"), HOSTS));
		assertTrue(HostRedirects.allowed(URI.create("https://API.example:443/x"), HOSTS));
		assertFalse(HostRedirects.allowed(URI.create("http://api.example/x"), HOSTS), "HTTPS only");
		assertFalse(HostRedirects.allowed(URI.create("https://other.example/x"), HOSTS));
		assertFalse(HostRedirects.allowed(URI.create("https://api.example.other.example/x"), HOSTS));
		assertFalse(HostRedirects.allowed(URI.create("https://user@api.example/x"), HOSTS));
		assertFalse(HostRedirects.allowed(URI.create("https://api.example:8443/x"), HOSTS));
		assertFalse(HostRedirects.allowed(URI.create("file:///x"), HOSTS));
		assertFalse(HostRedirects.allowed(null, HOSTS));
	}

	@Test
	void aRedirectToAnAllowedHostIsFollowed() throws IOException {
		assertEquals("answer from files.example", HostRedirects.follow(URI.create("https://api.example/x"), HOSTS, redirecting("https://files.example/y")));
		opened.clear();
		assertEquals("answer from api.example", HostRedirects.follow(URI.create("https://api.example/x"), HOSTS, redirecting("/elsewhere")), "a place on the same host");
	}

	@Test
	void aRedirectElsewhereIsNeverOpened() {
		for (String location : List.of("https://other.example/y", "http://api.example/y", "//other.example/y", "https://api.example:8443/y", "file:///y",
			"https://user@api.example/y", "not an address")) {
			opened.clear();
			assertThrows(IOException.class, () -> HostRedirects.follow(URI.create("https://api.example/x"), HOSTS, redirecting(location)), location);
			assertEquals(1, opened.size(), location);
		}
		opened.clear();
		assertThrows(IOException.class, () -> HostRedirects.follow(URI.create("https://other.example/x"), HOSTS, redirecting("/y")), "not even the first place");
		assertEquals(List.of(), opened);
	}

	@Test
	void atMostAFewRedirects() {
		HostRedirects.Opener<String> loop = at -> new HostRedirects.Hop<>(null, at.toString());
		assertThrows(IOException.class, () -> HostRedirects.follow(URI.create("https://api.example/x"), HOSTS, loop));
	}
}
