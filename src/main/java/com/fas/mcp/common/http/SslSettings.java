package com.company.fas.mcp.common.http;

/**
 * TLS trust configuration.
 *
 * <p>Certificate verification is never disabled. A custom trust store (JKS/PKCS12) and/or
 * a PEM file with corporate CA certificates can be supplied; both are merged with the
 * default JDK trust store.
 */
public record SslSettings(String trustStore, String trustStorePassword, String caCertificate) {

    public static SslSettings none() {
        return new SslSettings("", "", "");
    }

    public boolean isConfigured() {
        return notBlank(trustStore) || notBlank(caCertificate);
    }

    public boolean hasTrustStore() {
        return notBlank(trustStore);
    }

    public boolean hasCaCertificate() {
        return notBlank(caCertificate);
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    @Override
    public String toString() {
        // Never expose the trust store password.
        return "SslSettings[trustStore=" + trustStore + ", trustStorePassword=****, caCertificate=" + caCertificate + "]";
    }
}
