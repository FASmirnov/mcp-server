package com.company.fas.mcp.connector;

import com.company.fas.mcp.bitbucket.connector.BitbucketConnectorFactory;
import com.company.fas.mcp.common.auth.SecretString;
import com.company.fas.mcp.gitlab.connector.GitlabConnectorFactory;
import com.company.fas.mcp.jira.connector.JiraConnectorFactory;
import com.company.fas.mcp.common.http.HttpSettings;
import com.company.fas.mcp.common.http.ProxySettings;
import com.company.fas.mcp.common.http.SslSettings;
import com.company.fas.mcp.config.ConfigException;
import com.company.fas.mcp.config.Limits;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Smoke tests for the Bitbucket and GitLab connector factories: validation rules and
 * runtime/tool creation (no network access happens in {@code create}).
 */
class NewConnectorFactoriesTest {

    private static final HttpSettings HTTP = new HttpSettings(Duration.ofSeconds(1), Duration.ofSeconds(1),
            1024 * 1024, 0, Duration.ofSeconds(1), ProxySettings.disabled(), SslSettings.none());
    private static final Limits LIMITS = new Limits(10, 50, 1024 * 1024, 100_000, 1, 10, 0, Duration.ofSeconds(1));

    @Test
    void bitbucketFactoryCreatesSixTools() {
        BitbucketConnectorFactory factory = new BitbucketConnectorFactory();
        ConnectorInstance instance = instance("bitbucket", AuthMethod.PAT, "datacenter", "1.0");
        factory.validate(instance);
        ConnectorRuntime runtime = factory.create(instance, CredentialMaterial.pat(SecretString.of("tok")),
                HTTP, LIMITS, "test");
        assertEquals(6, runtime.tools().size());
        runtime.close();
    }

    @Test
    void gitlabFactoryCreatesSixTools() {
        GitlabConnectorFactory factory = new GitlabConnectorFactory();
        ConnectorInstance instance = instance("gitlab", AuthMethod.PAT, "gitlab.com", "v4");
        factory.validate(instance);
        ConnectorRuntime runtime = factory.create(instance, CredentialMaterial.pat(SecretString.of("tok")),
                HTTP, LIMITS, "test");
        assertEquals(6, runtime.tools().size());
        runtime.close();
    }

    @Test
    void gitlabRejectsBasicAuth() {
        GitlabConnectorFactory factory = new GitlabConnectorFactory();
        ConnectorInstance base = instance("gitlab", AuthMethod.USERNAME_PASSWORD, "self-hosted", "v4");
        ConnectorInstance instance = new ConnectorInstance(base.id(), base.type(), base.displayName(), base.enabled(),
                base.baseUrl(), base.deployment(), base.apiVersion(), base.timeout(),
                base.authMethod(), "user", base.secretRef(), base.sslVerify(), base.readOnly());
        assertThrows(ConfigException.class, () -> factory.validate(instance));
    }

    @Test
    void gitlabRejectsUnknownDeployment() {
        GitlabConnectorFactory factory = new GitlabConnectorFactory();
        ConnectorInstance instance = instance("gitlab", AuthMethod.PAT, "kubernetes", "v4");
        assertThrows(ConfigException.class, () -> factory.validate(instance));
    }

    @Test
    void jiraCloudRejectsPatAuth() {
        JiraConnectorFactory factory = new JiraConnectorFactory();
        ConnectorInstance instance = instance("jira", AuthMethod.PAT, "cloud", "auto");
        assertThrows(ConfigException.class, () -> factory.validate(instance));
    }

    @Test
    void jiraCloudAcceptsBasicAuth() {
        JiraConnectorFactory factory = new JiraConnectorFactory();
        ConnectorInstance base = instance("jira", AuthMethod.USERNAME_PASSWORD, "cloud", "auto");
        ConnectorInstance instance = withUsername(base, "user@example.com");
        factory.validate(instance);
    }

    @Test
    void jiraDatacenterStillAcceptsPat() {
        JiraConnectorFactory factory = new JiraConnectorFactory();
        factory.validate(instance("jira", AuthMethod.PAT, "datacenter", "auto"));
    }

    @Test
    void descriptorExposesCloudAuthRestriction() {
        ConnectorDescriptor jira = new JiraConnectorFactory().descriptor();
        assertEquals(List.of(AuthMethod.USERNAME_PASSWORD), jira.authMethodsFor("cloud"));
        assertTrue(jira.authMethodsFor("datacenter").contains(AuthMethod.PAT));
    }

    @Test
    void factoriesAreRegisteredInDesktopConnectors() {
        List<String> ids = DesktopConnectorsProbe.ids();
        assertTrue(ids.contains("jira"));
        assertTrue(ids.contains("confluence"));
        assertTrue(ids.contains("bitbucket"));
        assertTrue(ids.contains("gitlab"));
    }

    private static ConnectorInstance instance(String type, AuthMethod auth, String deployment, String apiVersion) {
        return new ConnectorInstance("test-1", type, type, false, URI.create("https://example.com"),
                deployment, apiVersion, Duration.ofSeconds(5), auth, null, "test-1", true, true);
    }

    private static ConnectorInstance withUsername(ConnectorInstance base, String username) {
        return new ConnectorInstance(base.id(), base.type(), base.displayName(), base.enabled(),
                base.baseUrl(), base.deployment(), base.apiVersion(), base.timeout(),
                base.authMethod(), username, base.secretRef(), base.sslVerify(), base.readOnly());
    }

    /** Indirection so the test does not depend on the desktop package being on the classpath twice. */
    private static final class DesktopConnectorsProbe {
        static List<String> ids() {
            return com.company.fas.mcp.desktop.DesktopConnectors.factories().stream()
                    .map(ConnectorFactory::descriptor)
                    .map(ConnectorDescriptor::id)
                    .toList();
        }
    }
}
