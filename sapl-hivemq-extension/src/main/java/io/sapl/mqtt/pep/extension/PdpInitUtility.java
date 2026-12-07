/*
 * Copyright (C) 2017-2026 Dominic Heutelbeck (dominic@heutelbeck.com)
 *
 * SPDX-License-Identifier: Apache-2.0
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.sapl.mqtt.pep.extension;

import java.io.File;
import java.nio.file.Path;
import java.util.Objects;

import io.sapl.reactive.api.pdp.ReactivePolicyDecisionPoint;
import io.sapl.extensions.mqtt.MqttFunctionLibrary;
import io.sapl.mqtt.pep.config.SaplMqttExtensionConfig;
import io.sapl.pdp.PolicyDecisionPointBuilder;
import io.sapl.reactive.pdp.DelegatingReactivePolicyDecisionPoint;
import lombok.val;
import lombok.experimental.UtilityClass;

/**
 * This utility class provides functions for initialization of an embedded or
 * remote PDP.
 */
@UtilityClass
public class PdpInitUtility {

    static final String ERROR_EMBEDDED_PDP_FAILED        = "The embedded PDP with the policies in %s cannot be built: %s";
    static final String ERROR_PDP_IMPLEMENTATION_UNKNOWN = "The pdp-implementation '%s' is unknown. No PDP can be built.";

    static final String EMBEDDED_PDP_IDENTIFIER = SaplMqttExtensionConfig.PDP_IMPLEMENTATION_EMBEDDED;
    static final String REMOTE_PDP_IDENTIFIER   = SaplMqttExtensionConfig.PDP_IMPLEMENTATION_REMOTE;

    /**
     * Builds an embedded or remote sapl policy decision point.
     *
     * @param saplMqttExtensionConfig contains the configurations of the sapl mqtt
     * pep extension
     * @param extensionHomeFolder If the {@link SaplMqttExtensionConfig} specifies
     * that the by configuration provided policies path is relative to the extension
     * home folder, use this extension home folder.
     * @param policiesPath The path to find the specified sapl policies. In case the
     * path is null the {@link SaplMqttExtensionConfig} respectively the extension
     * home folder will be used to extract the policy path from.
     * @return an embedded or remote sapl policy decision point
     * @throws IllegalArgumentException if the pdp-implementation is unknown
     * @throws IllegalStateException if the PDP cannot be built
     */
    public static ReactivePolicyDecisionPoint buildPdp(SaplMqttExtensionConfig saplMqttExtensionConfig,
            File extensionHomeFolder, String policiesPath) {
        String pdpImplementation = saplMqttExtensionConfig.getPdpImplementation();
        if (REMOTE_PDP_IDENTIFIER.equals(pdpImplementation)) {
            return RemotePdpFactory.build(saplMqttExtensionConfig);
        } else if (EMBEDDED_PDP_IDENTIFIER.equals(pdpImplementation)) {
            return buildEmbeddedPdp(saplMqttExtensionConfig, extensionHomeFolder, policiesPath);
        } else {
            throw new IllegalArgumentException(ERROR_PDP_IMPLEMENTATION_UNKNOWN.formatted(pdpImplementation));
        }
    }

    private static ReactivePolicyDecisionPoint buildEmbeddedPdp(SaplMqttExtensionConfig saplMqttExtensionConfig,
            File extensionHomeFolder, String policiesPath) {
        val path = getPoliciesPath(saplMqttExtensionConfig, extensionHomeFolder, policiesPath);
        try {
            return new DelegatingReactivePolicyDecisionPoint(PolicyDecisionPointBuilder.withDefaults()
                    .withFunctionLibrary(new MqttFunctionLibrary()).withDirectorySource(Path.of(path)).build().pdp());
        } catch (Exception e) {
            throw new IllegalStateException(ERROR_EMBEDDED_PDP_FAILED.formatted(path, e.getMessage()), e);
        }
    }

    private static String getPoliciesPath(SaplMqttExtensionConfig saplMqttExtensionConfig, File extensionHomeFolder,
            String policiesPath) {
        return Objects.requireNonNullElseGet(policiesPath,
                () -> getPoliciesPathFromConfig(saplMqttExtensionConfig, extensionHomeFolder));
    }

    private static String getPoliciesPathFromConfig(SaplMqttExtensionConfig saplMqttExtensionConfig,
            File extensionHomeFolder) {
        if (saplMqttExtensionConfig.isEmbeddedPdpPoliciesPathRelativeToExtensionHome()) {
            return extensionHomeFolder + assureLeadingFileSeparator(
                    assureRightFileSeparatorUsage(saplMqttExtensionConfig.getEmbeddedPdpPoliciesPath()));
        } else {
            return assureRightFileSeparatorUsage(saplMqttExtensionConfig.getEmbeddedPdpPoliciesPath());
        }
    }

    private static String assureRightFileSeparatorUsage(String path) {
        return path.replace("/", File.separator);
    }

    private static String assureLeadingFileSeparator(String path) {
        if (!path.startsWith(File.separator)) {
            return File.separator + path;
        }
        return path;
    }
}
