package com.company.fas.mcp.connector;

import com.company.fas.mcp.common.auth.SecretString;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory credential store used by tests and temporary sessions.
 */
public final class InMemoryCredentialStore implements CredentialStore {

    private final Map<String, SecretString> secrets = new ConcurrentHashMap<>();

    @Override
    public void save(String secretRef, SecretString secret) {
        secrets.put(secretRef, secret);
    }

    @Override
    public Optional<SecretString> load(String secretRef) {
        return Optional.ofNullable(secrets.get(secretRef));
    }

    @Override
    public void delete(String secretRef) {
        secrets.remove(secretRef);
    }
}
