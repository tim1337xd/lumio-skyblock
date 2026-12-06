package dev.tim1337.lumio.skyblock.data;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Redirects of the add-on's requests, followed only over HTTPS to the hosts a request may reach (its approved address, and for the item
 * repository GitHub's archive host), each place checked before it is opened; the JDK's own following would go to any HTTPS host. Plain logic
 * behind {@link Opener}, so it is tested without a network.
 */
final class HostRedirects {
	/** One request without following its redirect: the answer, or the redirect's place. */
	record Hop<T>(T answer, String location) {
	}

	/** Opens one request at a place that was checked. */
	interface Opener<T> {
		Hop<T> open(URI at) throws IOException;
	}

	static final int MOST_REDIRECTS = 4;
	private static final String HTTPS = "https";
	private static final int HTTPS_PORT = 443;
	private static final int NOT_MODIFIED = 304;

	private HostRedirects() {
	}

	/** @return whether a request may go to a place: HTTPS on its usual port, one of these hosts, no user part */
	static boolean allowed(URI at, Set<String> hosts) {
		return at != null && HTTPS.equals(at.getScheme()) && at.getHost() != null && at.getUserInfo() == null
			&& (at.getPort() == -1 || at.getPort() == HTTPS_PORT) && hosts.contains(at.getHost().toLowerCase(Locale.ROOT));
	}

	/** @return the answer at the end of at most {@link #MOST_REDIRECTS} redirects, each to an allowed place */
	static <T> T follow(URI start, Set<String> hosts, Opener<T> opener) throws IOException {
		URI at = start;
		for (int hop = 0; hop <= MOST_REDIRECTS; hop++) {
			if (!allowed(at, hosts)) {
				throw new IOException("Not allowed: " + (at == null ? "no address" : at.getHost()));
			}
			Hop<T> answer = opener.open(at);
			if (answer.location() == null) {
				return answer.answer();
			}
			try {
				at = at.resolve(answer.location());
			} catch (IllegalArgumentException e) {
				throw new IOException("A redirect to no address", e);
			}
		}
		throw new IOException("Too many redirects");
	}

	/**
	 * @param setUp sets a connection's timeouts and headers before it connects
	 * @return the connection of the answer, redirects followed only to these hosts; the caller reads and disconnects it
	 */
	static HttpURLConnection get(URI start, Set<String> hosts, Consumer<HttpURLConnection> setUp) throws IOException {
		return follow(start, hosts, at -> {
			HttpURLConnection connection = (HttpURLConnection) at.toURL().openConnection();
			connection.setInstanceFollowRedirects(false);
			setUp.accept(connection);
			int status = connection.getResponseCode();
			String location = connection.getHeaderField("Location");
			if (status >= 300 && status < 400 && status != NOT_MODIFIED && location != null) {
				connection.disconnect();
				return new Hop<>(null, location);
			}
			return new Hop<>(connection, null);
		});
	}
}
