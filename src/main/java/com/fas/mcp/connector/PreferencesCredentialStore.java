package com.company.fas.mcp.connector;

import com.company.fas.mcp.common.auth.SecretString;
import com.company.fas.mcp.common.util.SecretMasker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Base64;
import java.util.Optional;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/**
 * Prototype credential store backed by Java Preferences (OS-backed preference store).
 *
 * <p>This is convenient for a desktop MVP, but it is not a real secret vault. Production builds
 * should replace it with macOS Keychain / Windows Credential Manager / Secret Service adapters.
 * Secret values are masked in logs through {@link SecretMasker} when possible.
 */
public final class PreferencesCredentialStore implements CredentialStore {

    private static final Logger log = LoggerFactory.getLogger(PreferencesCredentialStore.class);
    private static final String NODE_PATH = "/com/company/fas/mcp/credentials";

    private final Preferences preferences;

    public PreferencesCredentialStore() {
        this(Preferences.userRoot().node(NODE_PATH));
    }

    PreferencesCredentialStore(Preferences preferences) {
        this.preferences = preferences;
    }

    @Override
    public void save(String secretRef, SecretString secret) {
        if (secretRef == null || secretRef.isBlank() || secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("secretRef and secret must not be blank");
        }
        preferences.put(key(secretRef), secret.reveal());
        SecretMasker.register(secret.reveal());
        flush();
    }

    @Override
    public Optional<SecretString> load(String secretRef) {
        if (secretRef == null || secretRef.isBlank()) {
            return Optional.empty();
        }
        String value = preferences.get(key(secretRef), null);
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(SecretString.of(value));
    }

    @Override
    public void delete(String secretRef) {
        if (secretRef == null || secretRef.isBlank()) {
            return;
        }
        preferences.remove(key(secretRef));
        flush();
    }

    private static String key(String secretRef) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(secretRef.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private void flush() {
        try {
            preferences.flush();
        } catch (BackingStoreException e) {
            log.warn("Не удалось сохранить credentials в системном хранилище: {}", e.getMessage());
        }
    }
}
