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
package io.sapl.mqtt.pep.config;

import static io.sapl.mqtt.pep.config.SaplMqttExtensionConfig.PDP_IMPLEMENTATION_EMBEDDED;
import static io.sapl.mqtt.pep.config.SaplMqttExtensionConfig.PDP_IMPLEMENTATION_REMOTE;
import static java.lang.Math.min;

import java.io.File;
import java.io.IOException;
import java.util.List;

import lombok.extern.slf4j.Slf4j;
import lombok.val;

/**
 * Used to read the sapl mqtt extension configuration file and to validate it's
 * content.
 */
@Slf4j
public class SaplExtensionConfiguration {

    static final String ERROR_CONFIGURATION_INVALID      = "The SAPL extension configuration %s is invalid: %s";
    static final String ERROR_CONFIGURATION_NOT_PARSABLE = "The SAPL extension configuration %s cannot be parsed: %s";
    static final String ERROR_CONFIGURATION_UNREADABLE   = "The SAPL extension configuration %s is missing, empty or cannot be read.";
    static final String ERROR_PDP_IMPLEMENTATION_INVALID = "The pdp-implementation '%s' is invalid. Valid values are embedded and remote.";

    private static final String SAPL_MQTT_EXTENSION_CONFIG_FILE_NAME = "sapl-extension-config.xml";

    private final ConfigurationXmlParser configurationXmlParser = new ConfigurationXmlParser();
    private final File                   extensionHomeFolder;

    /**
     * Creates an object used to unmarshal and validate the sapl mqtt configuration
     * file.
     *
     * @param extensionHomeFolder the folder containing the configuration file
     */
    public SaplExtensionConfiguration(File extensionHomeFolder) {
        this.extensionHomeFolder = extensionHomeFolder;
    }

    /**
     * Selects and reads the configuration file.
     *
     * @return the {@link SaplMqttExtensionConfig} object contains the
     * configurations for the pep
     */
    public SaplMqttExtensionConfig getSaplMqttExtensionConfig() {
        return readConfigFile(new File(extensionHomeFolder, SAPL_MQTT_EXTENSION_CONFIG_FILE_NAME));
    }

    /**
     * Reads the extension configuration file and evaluates the params.
     *
     * @param saplExtensionConfigFile the configuration file
     * @return the {@link SaplMqttExtensionConfig} object contains the
     * configurations for the pep
     * @throws IllegalStateException if the file is missing, empty, cannot be read
     * or cannot be parsed
     * @throws IllegalArgumentException if the PDP settings in the file are invalid
     */
    protected SaplMqttExtensionConfig readConfigFile(File saplExtensionConfigFile) {
        val configFilePath = saplExtensionConfigFile.getAbsolutePath();
        if (!saplExtensionConfigFile.isFile() || !saplExtensionConfigFile.canRead()
                || saplExtensionConfigFile.length() == 0) {
            throw new IllegalStateException(ERROR_CONFIGURATION_UNREADABLE.formatted(configFilePath));
        }
        final SaplMqttExtensionConfig newSaplMqttExtensionConfig;
        try {
            newSaplMqttExtensionConfig = configurationXmlParser.unmarshalExtensionConfig(saplExtensionConfigFile);
        } catch (IOException e) {
            throw new IllegalStateException(ERROR_CONFIGURATION_NOT_PARSABLE.formatted(configFilePath, e.getMessage()),
                    e);
        }
        rejectInvalidPdpSettings(newSaplMqttExtensionConfig, saplExtensionConfigFile);
        return validateConfig(newSaplMqttExtensionConfig, new SaplMqttExtensionConfig());
    }

    private static void rejectInvalidPdpSettings(SaplMqttExtensionConfig config, File configFile) {
        val reasons = pdpSettingReasons(config);
        if (!reasons.isEmpty()) {
            throw new IllegalArgumentException(
                    ERROR_CONFIGURATION_INVALID.formatted(configFile.getAbsolutePath(), String.join(" ", reasons)));
        }
    }

    private static List<String> pdpSettingReasons(SaplMqttExtensionConfig config) {
        val pdpImplementation = config.getPdpImplementation();
        if (PDP_IMPLEMENTATION_REMOTE.equals(pdpImplementation)) {
            return RemotePdpConfigValidator.validate(config);
        }
        if (PDP_IMPLEMENTATION_EMBEDDED.equals(pdpImplementation)) {
            return List.of();
        }
        return List.of(ERROR_PDP_IMPLEMENTATION_INVALID.formatted(pdpImplementation));
    }

    private SaplMqttExtensionConfig validateConfig(SaplMqttExtensionConfig newSaplMqttExtensionConfig,
            SaplMqttExtensionConfig defaultSaplMqttExtensionConfig) {
        validateTimeoutMillis(newSaplMqttExtensionConfig, defaultSaplMqttExtensionConfig);
        return newSaplMqttExtensionConfig;
    }

    private void validateTimeoutMillis(SaplMqttExtensionConfig newSaplMqttExtensionConfig,
            SaplMqttExtensionConfig defaultSaplMqttExtensionConfig) {
        validateConnectionTimeoutMillis(newSaplMqttExtensionConfig, defaultSaplMqttExtensionConfig);
        validateSubscriptionTimeoutMillis(newSaplMqttExtensionConfig, defaultSaplMqttExtensionConfig);
        validatePublishTimeoutMillis(newSaplMqttExtensionConfig, defaultSaplMqttExtensionConfig);
        validateAuthzSubscriptionTimeoutMillis(newSaplMqttExtensionConfig, defaultSaplMqttExtensionConfig);
    }

    private void validateConnectionTimeoutMillis(SaplMqttExtensionConfig newSaplMqttExtensionConfig,
            SaplMqttExtensionConfig defaultSaplMqttExtensionConfig) {
        if (newSaplMqttExtensionConfig.getConnectionEnforcementTimeoutMillis() <= 0) {
            log.warn("The connection enforcement timeout frame must be greater than 0 milliseconds, using default: {}",
                    defaultSaplMqttExtensionConfig.getConnectionEnforcementTimeoutMillis());
            newSaplMqttExtensionConfig.setConnectionEnforcementTimeoutMillis(
                    defaultSaplMqttExtensionConfig.getConnectionEnforcementTimeoutMillis());
        }
    }

    private void validateSubscriptionTimeoutMillis(SaplMqttExtensionConfig newSaplMqttExtensionConfig,
            SaplMqttExtensionConfig defaultSaplMqttExtensionConfig) {
        if (newSaplMqttExtensionConfig.getSubscriptionEnforcementTimeoutMillis() <= 0) {
            log.warn(
                    "The subscription enforcement timeout frame must be greater than 0 milliseconds, using default: {}",
                    defaultSaplMqttExtensionConfig.getSubscriptionEnforcementTimeoutMillis());
            newSaplMqttExtensionConfig.setSubscriptionEnforcementTimeoutMillis(
                    defaultSaplMqttExtensionConfig.getSubscriptionEnforcementTimeoutMillis());
        }
    }

    private void validatePublishTimeoutMillis(SaplMqttExtensionConfig newSaplMqttExtensionConfig,
            SaplMqttExtensionConfig defaultSaplMqttExtensionConfig) {
        if (newSaplMqttExtensionConfig.getPublishEnforcementTimeoutMillis() <= 0) {
            log.warn("The publish enforcement timeout frame must be greater than 0 milliseconds, using default: {}",
                    defaultSaplMqttExtensionConfig.getPublishEnforcementTimeoutMillis());
            newSaplMqttExtensionConfig.setPublishEnforcementTimeoutMillis(
                    defaultSaplMqttExtensionConfig.getPublishEnforcementTimeoutMillis());
        }
    }

    private void validateAuthzSubscriptionTimeoutMillis(SaplMqttExtensionConfig newSaplMqttExtensionConfig,
            SaplMqttExtensionConfig defaultSaplMqttExtensionConfig) {
        int authzSubscriptionTimeout        = newSaplMqttExtensionConfig.getAuthzSubscriptionTimeoutMillis();
        int defaultAuthzSubscriptionTimeout = defaultSaplMqttExtensionConfig.getAuthzSubscriptionTimeoutMillis();
        int publishEnforcementTimeout       = newSaplMqttExtensionConfig.getPublishEnforcementTimeoutMillis();
        int subscriptionEnforcementTimeout  = newSaplMqttExtensionConfig.getSubscriptionEnforcementTimeoutMillis();

        if (authzSubscriptionTimeout < publishEnforcementTimeout
                || authzSubscriptionTimeout < subscriptionEnforcementTimeout) {
            int minimumAuthzSubscriptionTimeout = min(defaultAuthzSubscriptionTimeout,
                    min(publishEnforcementTimeout, subscriptionEnforcementTimeout));
            log.warn(
                    "The authorization subscription timeout must be at least equal than the timeout of the "
                            + "publish enforcement or of the subscription enforcement, using minimum timeout: {}",
                    minimumAuthzSubscriptionTimeout);
            newSaplMqttExtensionConfig.setAuthzSubscriptionTimeoutMillis(minimumAuthzSubscriptionTimeout);
        }
    }

}
