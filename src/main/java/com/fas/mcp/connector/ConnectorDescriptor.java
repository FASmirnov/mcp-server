package com.company.fas.mcp.connector;

import java.util.List;
import java.util.Map;

/**
 * Static description of a connector type shown in the desktop UI.
 *
 * @param deployments            deployment variants the user can pick in the connector dialog
 *                               (e.g. {@code datacenter}, {@code cloud}, {@code self-hosted})
 * @param deploymentBaseUrls     optional preset base URL per deployment id (empty = user enters it)
 * @param deploymentAuthMethods  optional auth methods per deployment id; deployments not listed
 *                               here fall back to {@link #authMethods()}
 */
public record ConnectorDescriptor(
        String id,
        String displayName,
        String description,
        boolean available,
        List<AuthMethod> authMethods,
        List<String> apiVersions,
        String defaultApiVersion,
        List<String> deployments,
        Map<String, String> deploymentBaseUrls,
        Map<String, List<AuthMethod>> deploymentAuthMethods) {

    public ConnectorDescriptor(String id, String displayName, String description, boolean available,
                               List<AuthMethod> authMethods, List<String> apiVersions, String defaultApiVersion) {
        this(id, displayName, description, available, authMethods, apiVersions, defaultApiVersion,
                List.of("datacenter"), Map.of(), Map.of());
    }

    public ConnectorDescriptor(String id, String displayName, String description, boolean available,
                               List<AuthMethod> authMethods, List<String> apiVersions, String defaultApiVersion,
                               List<String> deployments, Map<String, String> deploymentBaseUrls) {
        this(id, displayName, description, available, authMethods, apiVersions, defaultApiVersion,
                deployments, deploymentBaseUrls, Map.of());
    }

    public ConnectorDescriptor {
        authMethods = authMethods == null ? List.of() : List.copyOf(authMethods);
        apiVersions = apiVersions == null ? List.of() : List.copyOf(apiVersions);
        deployments = deployments == null || deployments.isEmpty() ? List.of("datacenter") : List.copyOf(deployments);
        deploymentBaseUrls = deploymentBaseUrls == null ? Map.of() : Map.copyOf(deploymentBaseUrls);
        deploymentAuthMethods = deploymentAuthMethods == null ? Map.of() : Map.copyOf(deploymentAuthMethods);
    }

    /**
     * Auth methods applicable to the given deployment; falls back to the connector-wide list.
     */
    public List<AuthMethod> authMethodsFor(String deployment) {
        if (deployment != null) {
            List<AuthMethod> specific = deploymentAuthMethods.get(deployment);
            if (specific != null && !specific.isEmpty()) {
                return specific;
            }
        }
        return authMethods;
    }
}
