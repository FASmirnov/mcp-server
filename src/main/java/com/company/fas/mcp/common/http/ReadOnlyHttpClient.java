package com.company.fas.mcp.common.http;

import com.company.fas.mcp.common.auth.AuthProvider;
import com.company.fas.mcp.common.exception.FasMcpException;
import com.company.fas.mcp.common.exception.AtlassianService;
import com.company.fas.mcp.common.exception.ErrorCode;
import com.company.fas.mcp.common.exception.HttpErrorMapper;
import com.company.fas.mcp.common.exception.RetryAfterParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.channels.UnresolvedAddressException;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;

/**
 * The only HTTP client used to talk to Atlassian products.
 *
 * <p>READ ONLY by design: the class exposes {@code get(...)} methods only and additionally
 * verifies every outgoing request with {@link ReadOnlyGuard}. No code path can issue
 * POST / PUT / PATCH / DELETE requests.
 *
 * <p>Responsibilities: bearer authentication, timeouts, bounded response reading,
 * retry on 429 / 502 / 503, error mapping and structured logging (never logging secrets).
 */
public final class ReadOnlyHttpClient {

    private static final Logger log = LoggerFactory.getLogger(ReadOnlyHttpClient.class);
    private static final int MAX_ERROR_BODY_BYTES = 64 * 1024;
    private static final Duration DEFAULT_RETRY_DELAY = Duration.ofSeconds(1);

    private final HttpClient httpClient;
    private final URI baseUri;
    private final AuthProvider authProvider;
    private final AtlassianService service;
    private final HttpSettings settings;
    private final String userAgent;

    public ReadOnlyHttpClient(HttpClient httpClient, URI baseUri, AuthProvider authProvider,
                              AtlassianService service, HttpSettings settings, String userAgent) {
        this.httpClient = httpClient;
        this.baseUri = stripTrailingSlash(baseUri);
        this.authProvider = authProvider;
        this.service = service;
        this.settings = settings;
        this.userAgent = userAgent;
    }

    /**
     * Shuts down the underlying HTTP client. Called when a connector runtime is closed.
     */
    public void shutdown() {
        httpClient.shutdown();
    }

    public HttpResult get(String path) {
        return get(path, Map.of());
    }

    /**
     * Executes an HTTP GET request against {@code base-url + path + query}.
     *
     * @throws FasMcpException with a service-specific error code on any failure
     */
    public HttpResult get(String path, Map<String, String> query) {
        URI uri = buildUri(path, query);
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
                .GET()
                .timeout(settings.requestTimeout())
                .header("Accept", "application/json")
                .header("User-Agent", userAgent);
        authProvider.headers().forEach(builder::header);
        HttpRequest request = builder.build();
        ReadOnlyGuard.verifyMethod(request.method());
        return performRequest(request);
    }

    private HttpResult performRequest(HttpRequest request) {
        URI uri = request.uri();
        int maxAttempts = Math.max(1, settings.maxRetries() + 1);

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            long startedAt = System.nanoTime();
            HttpResult result;
            try {
                HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
                byte[] body = readBody(response);
                result = new HttpResult(response.statusCode(), response.headers(), body);
            } catch (HttpTimeoutException e) {
                long seconds = settings.requestTimeout().toSeconds();
                throw new FasMcpException(code("TIMEOUT"),
                        HttpErrorMapper.baseMessage(code("TIMEOUT")) + " Таймаут: " + seconds + " с.", e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new FasMcpException(code("NETWORK_ERROR"),
                        HttpErrorMapper.baseMessage(code("NETWORK_ERROR")), e);
            } catch (IOException e) {
                throw translateIoException(e);
            }

            long durationMs = (System.nanoTime() - startedAt) / 1_000_000;
            log.info("{} GET {} -> {} ({} ms)", service.displayName(), uri.getPath(), result.status(), durationMs);
            if (log.isDebugEnabled()) {
                log.debug("{} request URI: {}", service.displayName(), uri);
            }

            if (result.status() < 400) {
                return result;
            }

            if (attempt < maxAttempts) {
                Duration delay = retryDelay(result, attempt);
                if (delay != null) {
                    log.warn("{} GET {} -> {}, повтор через {} мс (попытка {}/{})",
                            service.displayName(), uri.getPath(), result.status(), delay.toMillis(), attempt, maxAttempts);
                    sleep(delay);
                    continue;
                }
            }

            throw HttpErrorMapper.mapHttpError(service, result.status(), result.bodyAsString(), result.header("Retry-After"));
        }

        // Unreachable: the loop always returns or throws.
        throw new FasMcpException(code("NETWORK_ERROR"), HttpErrorMapper.baseMessage(code("NETWORK_ERROR")));
    }

    /**
     * Computes the delay before the next attempt or {@code null} if the request must not be retried.
     */
    private Duration retryDelay(HttpResult result, int attempt) {
        int status = result.status();
        Duration delay;
        if (status == 429) {
            // The server told us how long to wait. If that is longer than the budget we are
            // willing to spend inside a synchronous tool call, give up instead of sleeping.
            Long retryAfter = RetryAfterParser.parseSeconds(result.header("Retry-After"));
            delay = retryAfter != null ? Duration.ofSeconds(retryAfter) : DEFAULT_RETRY_DELAY;
            if (delay.compareTo(settings.maxRetryWait()) > 0) {
                return null;
            }
        } else if (status == 502 || status == 503) {
            // Transient infrastructure error: retry with a bounded local back-off.
            delay = DEFAULT_RETRY_DELAY.multipliedBy(attempt);
            if (delay.compareTo(settings.maxRetryWait()) > 0) {
                delay = settings.maxRetryWait();
            }
            if (delay.isZero()) {
                delay = Duration.ofMillis(50);
            }
        } else {
            return null;
        }
        return delay;
    }

    private byte[] readBody(HttpResponse<InputStream> response) throws IOException {
        int status = response.statusCode();
        int limit = status >= 400 ? Math.min(settings.maxResponseBytes(), MAX_ERROR_BODY_BYTES) : settings.maxResponseBytes();
        try (InputStream in = response.body()) {
            byte[] data = readUpTo(in, limit);
            if (data.length >= limit && status < 400) {
                if (in.read() != -1) {
                    throw new FasMcpException(code("INVALID_RESPONSE"),
                            "Ответ " + service.displayName() + " превышает допустимый размер (" + settings.maxResponseBytes()
                                    + " байт). Уменьшите объём запроса (max_results / limit) или увеличьте лимит в конфигурации.");
                }
            }
            return data;
        }
    }

    private static byte[] readUpTo(InputStream in, int limit) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(Math.max(limit, 256), 64 * 1024));
        byte[] buffer = new byte[8192];
        int total = 0;
        while (total < limit) {
            int toRead = Math.min(buffer.length, limit - total);
            int read = in.read(buffer, 0, toRead);
            if (read == -1) {
                break;
            }
            out.write(buffer, 0, read);
            total += read;
        }
        return out.toByteArray();
    }

    /**
     * Maps JDK HTTP client failures onto service specific error codes.
     *
     * <p>The JDK HttpClient hides the original reason behind a {@link ConnectException} with a
     * {@code null} message, so the whole cause chain is inspected.
     */
    private FasMcpException translateIoException(IOException e) {
        if (hasCause(e, SSLException.class, SSLHandshakeException.class)) {
            return new FasMcpException(code("SSL_ERROR"), HttpErrorMapper.baseMessage(code("SSL_ERROR")), e);
        }
        if (hasCause(e, UnknownHostException.class, UnresolvedAddressException.class)) {
            return new FasMcpException(code("DNS_ERROR"), HttpErrorMapper.baseMessage(code("DNS_ERROR")), e);
        }
        if (hasCause(e, ConnectException.class, NoRouteToHostException.class, SocketTimeoutException.class)
                || mentionsRefused(e)) {
            return new FasMcpException(code("CONNECTION_FAILED"), HttpErrorMapper.baseMessage(code("CONNECTION_FAILED")), e);
        }
        ErrorCode code = code("NETWORK_ERROR");
        return new FasMcpException(code, HttpErrorMapper.baseMessage(code), e);
    }

    private static boolean mentionsRefused(Throwable throwable) {
        for (Throwable current = throwable; current != null; current = current.getCause()) {
            if (current.getMessage() != null && current.getMessage().toLowerCase(Locale.ROOT).contains("refused")) {
                return true;
            }
            if (current.getCause() == current) {
                break;
            }
        }
        return false;
    }

    private static boolean hasCause(Throwable throwable, Class<?>... types) {
        for (Throwable current = throwable; current != null; current = current.getCause()) {
            for (Class<?> type : types) {
                if (type.isInstance(current)) {
                    return true;
                }
            }
            if (current.getCause() == current) {
                break;
            }
        }
        return false;
    }

    private ErrorCode code(String suffix) {
        return ErrorCode.valueOf(service.codePrefix() + "_" + suffix);
    }

    private URI buildUri(String path, Map<String, String> query) {
        String normalizedPath = path.startsWith("/") ? path : "/" + path;
        StringBuilder url = new StringBuilder(baseUri.toString()).append(normalizedPath);
        if (query != null && !query.isEmpty()) {
            boolean first = true;
            for (Map.Entry<String, String> entry : query.entrySet()) {
                if (entry.getValue() == null) {
                    continue;
                }
                url.append(first ? '?' : '&');
                first = false;
                url.append(encode(entry.getKey())).append('=').append(encode(entry.getValue()));
            }
        }
        return URI.create(url.toString());
    }

    /**
     * Percent-encodes a query parameter value (spaces become {@code +}, which is valid in a query string).
     */
    public static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /**
     * Percent-encodes a single URI path segment (spaces become {@code %20}).
     */
    public static String encodePathSegment(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static URI stripTrailingSlash(URI uri) {
        String text = uri.toString();
        while (text.endsWith("/")) {
            text = text.substring(0, text.length() - 1);
        }
        return URI.create(text);
    }

    private static void sleep(Duration duration) {
        if (duration.isZero() || duration.isNegative()) {
            return;
        }
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
