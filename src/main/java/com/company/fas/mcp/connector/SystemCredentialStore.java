package com.company.fas.mcp.connector;

import com.company.fas.mcp.common.auth.SecretString;

import java.util.Locale;
import java.util.Optional;

/**
 * Selects the best available OS-backed credential store for the current platform.
 *
 * <p>macOS uses the login Keychain through {@link MacKeychainCredentialStore}. Other platforms
 * currently fall back to {@link PreferencesCredentialStore}; Windows Credential Manager and
 * Linux Secret Service adapters should replace the fallback in production.
 */
public final class SystemCredentialStore implements CredentialStore {

    private final CredentialStore delegate;
    private final String backendName;

    public SystemCredentialStore() {
        this(defaultDelegate());
    }

    SystemCredentialStore(CredentialStore delegate) {
        this.delegate = delegate;
        this.backendName = delegate.getClass().getSimpleName();
    }

    private static CredentialStore defaultDelegate() {
        return isMac() ? new MacKeychainCredentialStore() : new PreferencesCredentialStore();
    }

    static boolean isMac() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");
    }

    public String backendName() {
        return backendName;
    }

    @Override
    public void save(String secretRef, SecretString secret) {
        delegate.save(secretRef, secret);
    }

    @Override
    public Optional<SecretString> load(String secretRef) {
        return delegate.load(secretRef);
    }

    @Override
    public void delete(String secretRef) {
        delegate.delete(secretRef);
    }
}
