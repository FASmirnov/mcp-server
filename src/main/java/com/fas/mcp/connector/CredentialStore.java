package com.company.fas.mcp.connector;

import com.company.fas.mcp.common.auth.SecretString;

import java.util.Optional;

/**
 * Storage for connector secrets. Implementations must never log secret values.
 */
public interface CredentialStore {

    void save(String secretRef, SecretString secret);

    Optional<SecretString> load(String secretRef);

    void delete(String secretRef);
}
