package com.fas.mcp.connector;

import com.fas.mcp.common.auth.SecretString;

import java.util.Optional;

/**
 * Storage for connector secrets. Implementations must never log secret values.
 */
public interface CredentialStore {

    void save(String secretRef, SecretString secret);

    Optional<SecretString> load(String secretRef);

    void delete(String secretRef);
}
