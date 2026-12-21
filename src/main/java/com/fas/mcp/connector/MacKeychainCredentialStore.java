package com.company.fas.mcp.connector;

import com.company.fas.mcp.common.auth.SecretString;
import com.company.fas.mcp.common.util.SecretMasker;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * macOS Keychain adapter backed by the system {@code security} CLI.
 *
 * <p>Secrets are stored as generic passwords in the login keychain. The CLI is used instead of
 * a JNI binding so the desktop app stays simple; the trade-off is that the secret is passed as a
 * process argument during {@code add-generic-password}. Production hardening should move this to a
 * native Keychain binding or a small helper binary.
 */
final class MacKeychainCredentialStore implements CredentialStore {

    private static final String SERVICE = "com.company.fas.mcp.connector";
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    @Override
    public void save(String secretRef, SecretString secret) {
        if (secretRef == null || secretRef.isBlank() || secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("secretRef and secret must not be blank");
        }
        runOrThrow("add-generic-password", "-U", "-s", SERVICE, "-a", secretRef, "-w", secret.reveal());
        SecretMasker.register(secret.reveal());
    }

    @Override
    public Optional<SecretString> load(String secretRef) {
        if (secretRef == null || secretRef.isBlank()) {
            return Optional.empty();
        }
        ProcessResult result = run("find-generic-password", "-s", SERVICE, "-a", secretRef, "-w");
        if (result.exitCode() != 0) {
            return Optional.empty();
        }
        String value = stripTrailingNewlines(result.output());
        if (value.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(SecretString.of(value));
    }

    @Override
    public void delete(String secretRef) {
        if (secretRef == null || secretRef.isBlank()) {
            return;
        }
        run("delete-generic-password", "-s", SERVICE, "-a", secretRef);
    }

    private void runOrThrow(String... args) {
        ProcessResult result = run(args);
        if (result.exitCode() != 0) {
            throw new IllegalStateException("Не удалось сохранить секрет в macOS Keychain: " + result.output().trim());
        }
    }

    private ProcessResult run(String... args) {
        try {
            ProcessBuilder builder = new ProcessBuilder();
            builder.command().add("security");
            for (String arg : args) {
                builder.command().add(arg);
            }
            builder.redirectErrorStream(true);
            Process process = builder.start();
            process.getOutputStream().close();
            boolean finished = process.waitFor(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
            if (!finished) {
                process.destroyForcibly();
                process.waitFor(2, TimeUnit.SECONDS);
                throw new IllegalStateException("macOS Keychain command timed out");
            }
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            return new ProcessResult(process.exitValue(), output);
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new IllegalStateException("Не удалось обратиться к macOS Keychain", e);
        }
    }

    private static String stripTrailingNewlines(String value) {
        String result = value;
        while (result.endsWith("\n") || result.endsWith("\r")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    private record ProcessResult(int exitCode, String output) {
    }
}
