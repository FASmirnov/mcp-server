package com.company.fas.mcp.connector;

import com.company.fas.mcp.common.auth.SecretString;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SystemCredentialStoreTest {

    @Test
    void delegatesAllOperationsToBackend() {
        FakeCredentialStore backend = new FakeCredentialStore();
        SystemCredentialStore store = new SystemCredentialStore(backend);

        store.save("ref-1", SecretString.of("secret-value"));
        Optional<SecretString> loaded = store.load("ref-1");
        store.delete("ref-1");

        assertTrue(backend.saved);
        assertEquals("secret-value", loaded.orElseThrow().reveal());
        assertTrue(backend.deleted);
        assertEquals("FakeCredentialStore", store.backendName());
    }

    private static final class FakeCredentialStore implements CredentialStore {
        private boolean saved;
        private boolean deleted;

        @Override
        public void save(String secretRef, SecretString secret) {
            saved = true;
        }

        @Override
        public Optional<SecretString> load(String secretRef) {
            return Optional.of(SecretString.of("secret-value"));
        }

        @Override
        public void delete(String secretRef) {
            deleted = true;
        }
    }
}
