package com.company.fas.mcp.common.http;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.io.IOException;
import java.io.InputStream;
import java.net.Authenticator;
import java.net.InetSocketAddress;
import java.net.PasswordAuthentication;
import java.net.ProxySelector;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.util.Collection;

/**
 * Builds the JDK {@link java.net.http.HttpClient} used for all Atlassian requests.
 * Supports HTTP proxy, corporate trust store and PEM CA certificates.
 */
public final class HttpClientFactory {

    private static final Logger log = LoggerFactory.getLogger(HttpClientFactory.class);
    private static final String DEFAULT_CACERTS_PASSWORD = "changeit";

    private HttpClientFactory() {
    }

    public static java.net.http.HttpClient create(HttpSettings settings) {
        return create(settings, true);
    }

    /**
     * @param verifySsl when {@code false} the client trusts any certificate (self-signed
     *                  corporate endpoints). Hostname and chain verification are both skipped
     *                  by the trust-all manager; enable only for connectors that need it.
     */
    public static java.net.http.HttpClient create(HttpSettings settings, boolean verifySsl) {
        java.net.http.HttpClient.Builder builder = java.net.http.HttpClient.newBuilder()
                .connectTimeout(settings.connectTimeout())
                .followRedirects(java.net.http.HttpClient.Redirect.NORMAL);

        ProxySettings proxy = settings.proxy();
        if (proxy != null && proxy.enabled()) {
            builder.proxy(ProxySelector.of(new InetSocketAddress(proxy.host(), proxy.port())));
            if (proxy.hasCredentials()) {
                builder.authenticator(new Authenticator() {
                    @Override
                    protected PasswordAuthentication getPasswordAuthentication() {
                        if (getRequestorType() == RequestorType.PROXY) {
                            return new PasswordAuthentication(proxy.username(),
                                    proxy.password() == null ? new char[0] : proxy.password().toCharArray());
                        }
                        return null;
                    }
                });
            }
            log.info("HTTP proxy enabled: {}:{}", proxy.host(), proxy.port());
        }

        if (!verifySsl) {
            log.warn("TLS certificate verification is DISABLED for this connector");
            builder.sslContext(trustAllContext());
        } else {
            SslSettings ssl = settings.ssl();
            if (ssl != null && ssl.isConfigured()) {
                builder.sslContext(buildSslContext(ssl));
            }
        }

        return builder.build();
    }

    private static SSLContext trustAllContext() {
        try {
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, new javax.net.ssl.TrustManager[]{new javax.net.ssl.X509TrustManager() {
                @Override
                public void checkClientTrusted(java.security.cert.X509Certificate[] chain, String authType) {
                }

                @Override
                public void checkServerTrusted(java.security.cert.X509Certificate[] chain, String authType) {
                }

                @Override
                public java.security.cert.X509Certificate[] getAcceptedIssuers() {
                    return new java.security.cert.X509Certificate[0];
                }
            }}, null);
            return context;
        } catch (Exception e) {
            throw new IllegalStateException("Не удалось настроить доверие к любым сертификатам", e);
        }
    }

    /**
     * Builds an SSL context that trusts the default JDK CAs plus the configured trust store
     * and/or PEM CA certificates. Hostname and certificate verification stay enabled.
     */
    static SSLContext buildSslContext(SslSettings ssl) {
        try {
            KeyStore keyStore = KeyStore.getInstance(KeyStore.getDefaultType());
            keyStore.load(null, null);
            int added = 0;

            added += copyDefaultTrustStore(keyStore, added);
            if (ssl.hasTrustStore()) {
                added += copyCustomTrustStore(keyStore, ssl, added);
            }
            if (ssl.hasCaCertificate()) {
                added += addPemCertificates(keyStore, ssl.caCertificate(), added);
            }

            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init(keyStore);

            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, tmf.getTrustManagers(), null);
            log.info("Custom TLS trust configured: {} certificate(s) loaded", added);
            return context;
        } catch (Exception e) {
            throw new IllegalStateException("Не удалось настроить SSL: " + e.getMessage(), e);
        }
    }

    private static int copyDefaultTrustStore(KeyStore target, int offset) {
        Path cacerts = Path.of(System.getProperty("java.home", ""), "lib", "security", "cacerts");
        if (!Files.isReadable(cacerts)) {
            return 0;
        }
        try (InputStream in = Files.newInputStream(cacerts)) {
            KeyStore defaults = KeyStore.getInstance(KeyStore.getDefaultType());
            defaults.load(in, DEFAULT_CACERTS_PASSWORD.toCharArray());
            int count = 0;
            var aliases = defaults.aliases();
            while (aliases.hasMoreElements()) {
                String alias = aliases.nextElement();
                if (defaults.isCertificateEntry(alias)) {
                    target.setCertificateEntry("jdk-" + (offset + count), defaults.getCertificate(alias));
                    count++;
                }
            }
            return count;
        } catch (Exception e) {
            log.debug("Default JDK trust store was not merged: {}", e.getMessage());
            return 0;
        }
    }

    private static int copyCustomTrustStore(KeyStore target, SslSettings ssl, int offset) throws Exception {
        Path path = Path.of(ssl.trustStore());
        if (!Files.isReadable(path)) {
            throw new IOException("Файл trust-store не найден или недоступен: " + path);
        }
        String type = trustStoreType(path);
        KeyStore store = KeyStore.getInstance(type);
        char[] password = ssl.trustStorePassword() == null ? new char[0] : ssl.trustStorePassword().toCharArray();
        try (InputStream in = Files.newInputStream(path)) {
            store.load(in, password);
        }
        int count = 0;
        var aliases = store.aliases();
        while (aliases.hasMoreElements()) {
            String alias = aliases.nextElement();
            if (store.isCertificateEntry(alias)) {
                target.setCertificateEntry("trust-" + (offset + count), store.getCertificate(alias));
                count++;
            }
        }
        return count;
    }

    private static int addPemCertificates(KeyStore target, String caCertificatePath, int offset) throws Exception {
        Path path = Path.of(caCertificatePath);
        if (!Files.isReadable(path)) {
            throw new IOException("Файл CA-сертификата не найден или недоступен: " + path);
        }
        CertificateFactory factory = CertificateFactory.getInstance("X.509");
        int count = 0;
        try (InputStream in = Files.newInputStream(path)) {
            Collection<? extends Certificate> certificates = factory.generateCertificates(in);
            for (Certificate certificate : certificates) {
                target.setCertificateEntry("ca-" + (offset + count), certificate);
                count++;
            }
        }
        return count;
    }

    private static String trustStoreType(Path path) {
        String name = path.getFileName().toString().toLowerCase();
        if (name.endsWith(".p12") || name.endsWith(".pfx") || name.endsWith(".pkcs12")) {
            return "PKCS12";
        }
        return KeyStore.getDefaultType();
    }
}
