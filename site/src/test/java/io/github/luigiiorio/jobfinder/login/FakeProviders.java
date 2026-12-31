package io.github.luigiiorio.jobfinder.login;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.json.JsonMapper;

/**
 * A Google and a GitHub that live only in the tests. They speak like the real ones, so the whole login runs for real:
 * only the addresses change. The person is chosen on a page, or directly with their name as the code.
 */
public class FakeProviders implements AutoCloseable {

    /** @param gitHubEmail the main one, null if this person has no GitHub */
    public record Person(String id, String name, String googleEmail, boolean googleVerified, String gitHubEmail, boolean gitHubVerified) {
    }

    public static final Person ANNA = new Person("101", "Anna Test", "anna@example.com", true, "Anna@Example.com", true);
    public static final Person MARCO = new Person("202", "Marco Test", "marco@example.com", true, "marco@work.example.com", true);
    public static final Person NOT_VERIFIED = new Person("303", "Nora NotVerified", "nora@example.com", false, "nora@example.com", false);
    /** With a character that PostgreSQL refuses. */
    public static final Person STRANGE = new Person("404", "An\u0000na Strange", "strange@example.com", true, "strange@example.com", true);
    private static final List<Person> PEOPLE = List.of(ANNA, MARCO, NOT_VERIFIED, STRANGE);

    private final HttpServer server;
    private final RSAKey key;
    private final JsonMapper json = new JsonMapper();
    private volatile boolean keysExpired;
    private final Map<String, String> nonces = new ConcurrentHashMap<>(); // of the logins that are not finished yet

    /** @param port 0 for any free one */
    public FakeProviders(int port) {
        try {
            key = new RSAKeyGenerator(2048).keyID("fake").generate();
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        } catch (IOException | JOSEException e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/choose", this::choose);
        server.createContext("/token", this::token);
        server.createContext("/keys", exchange -> send(exchange, "application/json", new JWKSet(key.toPublicJWK()).toString()));
        server.createContext("/user", this::gitHubUser);
        server.start();
    }

    public LoginProviders registrations() {
        String address = "http://localhost:" + server.getAddress().getPort();
        return new LoginProviders(
                LoginProviders.google("google-id", "google-secret").issuerUri(address)
                        .authorizationUri(address + "/choose?who=Google").tokenUri(address + "/token").jwkSetUri(address + "/keys").build(),
                LoginProviders.gitHub("github-id", "github-secret")
                        .authorizationUri(address + "/choose?who=GitHub").tokenUri(address + "/token").userInfoUri(address + "/user").build());
    }

    /** What the browser would do after choosing a person: with it the tests skip the page. */
    public String codeOf(Person person, String nonce) {
        if (nonce != null) {
            nonces.put(person.id(), nonce);
        }
        return person.id();
    }

    /** From now on they refuse the keys of the site, or take them again. */
    public void keysExpired(boolean expired) {
        keysExpired = expired;
    }

    private void choose(HttpExchange exchange) throws IOException {
        Map<String, String> asked = parameters(exchange.getRequestURI().getRawQuery());
        String back = asked.get("redirect_uri") + "?state=" + URLEncoder.encode(asked.get("state"), StandardCharsets.UTF_8);
        if (asked.containsKey("nonce")) {
            PEOPLE.forEach(person -> nonces.put(person.id(), asked.get("nonce")));
        }
        String people = PEOPLE.stream().map(person -> "<p><a href=\"%s&code=%s\">%s</a></p>".formatted(back, person.id(), person.name()))
                .collect(Collectors.joining());
        send(exchange, "text/html", "<h1>Fake %s, only for the tests</h1><p>Who are you?</p>%s<p><a href=\"%s&error=access_denied\">Cancel</a></p>"
                .formatted(asked.get("who"), people, back));
    }

    private void token(HttpExchange exchange) throws IOException {
        Map<String, String> sent = parameters(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        if (keysExpired) { // as GitHub says it. Google answers 401, and for the site it is the same
            send(exchange, "application/json", json.writeValueAsString(Map.of("error", "incorrect_client_credentials")));
            return;
        }
        Person person = person(sent.get("code"));
        Map<String, Object> answer = new ConcurrentHashMap<>(Map.of("access_token", person.id(), "token_type", "bearer", "expires_in", 60));
        if (nonces.containsKey(person.id())) {
            answer.put("id_token", idToken(person, nonces.get(person.id())));
        }
        send(exchange, "application/json", json.writeValueAsString(answer));
    }

    private String idToken(Person person, String nonce) {
        Instant now = Instant.now();
        SignedJWT token = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("fake").build(), new JWTClaimsSet.Builder()
                .issuer("http://localhost:" + server.getAddress().getPort()).subject(person.id()).audience("google-id")
                .issueTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(60))).claim("nonce", nonce)
                .claim("email", person.googleEmail()).claim("email_verified", person.googleVerified()).claim("name", person.name()).build());
        try {
            token.sign(new RSASSASigner(key));
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
        return token.serialize();
    }

    /** /user and /user/emails. The first email is not the main one, like for many real people. */
    private void gitHubUser(HttpExchange exchange) throws IOException {
        Person person = person(exchange.getRequestHeaders().getFirst("Authorization").substring("Bearer ".length()));
        Object answer = exchange.getRequestURI().getPath().endsWith("/emails")
                ? List.of(Map.of("email", "old-" + person.gitHubEmail(), "primary", false, "verified", true),
                        Map.of("email", person.gitHubEmail(), "primary", true, "verified", person.gitHubVerified()))
                : Map.of("id", Integer.parseInt(person.id()), "login", person.name().toLowerCase().replace(' ', '-'));
        send(exchange, "application/json", json.writeValueAsString(answer));
    }

    private static Person person(String id) {
        return PEOPLE.stream().filter(person -> person.id().equals(id)).findFirst().orElseThrow();
    }

    static Map<String, String> parameters(String query) {
        return Arrays.stream(query.split("&")).map(pair -> pair.split("=", 2))
                .collect(Collectors.toMap(pair -> pair[0], pair -> URLDecoder.decode(pair[1], StandardCharsets.UTF_8), (first, second) -> second));
    }

    static Map<String, String> parametersOf(String address) {
        return parameters(URI.create(address).getRawQuery());
    }

    private static void send(HttpExchange exchange, String type, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", type + ";charset=UTF-8");
        exchange.sendResponseHeaders(200, bytes.length);
        try (var body = exchange.getResponseBody()) {
            body.write(bytes);
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
