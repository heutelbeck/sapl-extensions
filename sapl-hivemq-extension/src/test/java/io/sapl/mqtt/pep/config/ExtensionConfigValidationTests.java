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

import static io.sapl.mqtt.pep.config.SaplMqttExtensionConfig.DEFAULT_CONNECTION_ENFORCEMENT_TIMEOUT_MILLIS;
import static io.sapl.mqtt.pep.config.SaplMqttExtensionConfig.DEFAULT_PDP_IMPLEMENTATION;
import static io.sapl.mqtt.pep.config.SaplMqttExtensionConfig.DEFAULT_PUBLISH_ENFORCEMENT_TIMEOUT_MILLIS;
import static io.sapl.mqtt.pep.config.SaplMqttExtensionConfig.DEFAULT_SUBSCRIPTION_ENFORCEMENT_TIMEOUT_MILLIS;
import static io.sapl.mqtt.pep.config.RemotePdpConfigValidator.ERROR_HOST_REQUIRED_HTTP;
import static io.sapl.mqtt.pep.config.SaplExtensionConfiguration.ERROR_CONFIGURATION_INVALID;
import static io.sapl.mqtt.pep.config.SaplExtensionConfiguration.ERROR_PDP_IMPLEMENTATION_INVALID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.File;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import lombok.val;

@DisplayName("Extension config validation")
class ExtensionConfigValidationTests {

    @Test
    @DisplayName("An unknown PDP implementation keeps the extension from starting instead of falling back")
    void whenPdpImplementationIsUnknownThenConfigurationIsRefused() {
        val configFile    = new File("src/test/resources/config/validate/pdp-implementation");
        val configuration = new SaplExtensionConfiguration(configFile);
        val expected      = ERROR_CONFIGURATION_INVALID.formatted(
                new File(configFile, "sapl-extension-config.xml").getAbsolutePath(),
                ERROR_PDP_IMPLEMENTATION_INVALID.formatted("wrongImplementationType"));

        assertThatThrownBy(configuration::getSaplMqttExtensionConfig).isInstanceOf(IllegalArgumentException.class)
                .hasMessage(expected);
    }

    @Test
    @DisplayName("Invalid remote PDP settings keep the extension from starting instead of falling back")
    void whenRemotePdpSettingsAreInvalidThenConfigurationIsRefused() {
        val configFile    = new File("src/test/resources/config/validate/remote-pdp");
        val configuration = new SaplExtensionConfiguration(configFile);
        val expected      = ERROR_CONFIGURATION_INVALID.formatted(
                new File(configFile, "sapl-extension-config.xml").getAbsolutePath(), ERROR_HOST_REQUIRED_HTTP);

        assertThatThrownBy(configuration::getSaplMqttExtensionConfig).isInstanceOf(IllegalArgumentException.class)
                .hasMessage(expected);
    }

    @Test
    void when_connectionTimeoutIsSpecifiedWithLessThanOne_then_usingDefaultConnectionTimeout() {
        // GIVEN
        var pathToConfig = new File("src/test/resources/config/validate");

        // WHEN
        var saplMqttExtensionConfiguration = new SaplExtensionConfiguration(pathToConfig);
        var saplMqttExtensionConfig        = saplMqttExtensionConfiguration.getSaplMqttExtensionConfig();

        // THEN
        assertThat(saplMqttExtensionConfig.getConnectionEnforcementTimeoutMillis())
                .isEqualTo(DEFAULT_CONNECTION_ENFORCEMENT_TIMEOUT_MILLIS);
    }

    @Test
    void when_subscriptionTimeoutIsSpecifiedWithLessThanOne_then_usingDefaultSubscriptionTimeout() {
        // GIVEN
        var pathToConfig = new File("src/test/resources/config/validate");

        // WHEN
        var saplMqttExtensionConfiguration = new SaplExtensionConfiguration(pathToConfig);
        var saplMqttExtensionConfig        = saplMqttExtensionConfiguration.getSaplMqttExtensionConfig();

        // THEN
        assertThat(saplMqttExtensionConfig.getSubscriptionEnforcementTimeoutMillis())
                .isEqualTo(DEFAULT_SUBSCRIPTION_ENFORCEMENT_TIMEOUT_MILLIS);
    }

    @Test
    void when_publishTimeoutIsSpecifiedWithLessThanOne_then_usingDefaultPublishTimeout() {
        // GIVEN
        var pathToConfig = new File("src/test/resources/config/validate");

        // WHEN
        var saplMqttExtensionConfiguration = new SaplExtensionConfiguration(pathToConfig);
        var saplMqttExtensionConfig        = saplMqttExtensionConfiguration.getSaplMqttExtensionConfig();

        // THEN
        assertThat(saplMqttExtensionConfig.getPublishEnforcementTimeoutMillis())
                .isEqualTo(DEFAULT_PUBLISH_ENFORCEMENT_TIMEOUT_MILLIS);
    }

    @Test
    void when_saplSubscriptionTimeoutIsShorterPublishEnforcement_then_usingMinimalSaplSubscriptionTimeout() {
        // GIVEN
        var pathToConfig = new File("src/test/resources/config/validate/authz-sub-timeout-against-mqtt-pub");

        // WHEN
        var saplMqttExtensionConfiguration = new SaplExtensionConfiguration(pathToConfig);
        var saplMqttExtensionConfig        = saplMqttExtensionConfiguration.getSaplMqttExtensionConfig();

        // THEN
        assertThat(saplMqttExtensionConfig.getAuthzSubscriptionTimeoutMillis()).isEqualTo(1000);
    }

    @Test
    void when_saplSubscriptionTimeoutIsShorterThanSubscriptionEnforcement_then_usingMinimalSaplSubscriptionTimeout() {
        // GIVEN
        var pathToConfig = new File("src/test/resources/config/validate/authz-sub-timeout-against-mqtt-sub");

        // WHEN
        var saplMqttExtensionConfiguration = new SaplExtensionConfiguration(pathToConfig);
        var saplMqttExtensionConfig        = saplMqttExtensionConfiguration.getSaplMqttExtensionConfig();

        // THEN
        assertThat(saplMqttExtensionConfig.getAuthzSubscriptionTimeoutMillis()).isEqualTo(1000);
    }

    @Test
    void when_saplExtensionConfigFileIsNotExisting_then_useDefaultConfig() {
        // GIVEN
        var saplExtensionConfiguration = new SaplExtensionConfiguration(new File("src/test/resources/config/illegal"));

        // WHEN
        var saplMqttExtensionConfig = saplExtensionConfiguration.getSaplMqttExtensionConfig();

        // THEN
        assertThat(saplMqttExtensionConfig.getPublishEnforcementTimeoutMillis())
                .isEqualTo(DEFAULT_PUBLISH_ENFORCEMENT_TIMEOUT_MILLIS);
    }

    @Test
    void when_saplExtensionConfigFileIsNotReadable_then_useDefaultConfig() {
        // GIVEN
        var fileMock = mock(File.class);
        when(fileMock.exists()).thenReturn(Boolean.TRUE);
        when(fileMock.canRead()).thenReturn(Boolean.FALSE);
        var saplExtensionConfiguration = new SaplExtensionConfiguration(fileMock);

        // WHEN
        var saplMqttExtensionConfig = saplExtensionConfiguration.readConfigFile(fileMock);

        // THEN
        assertThat(saplMqttExtensionConfig.getPdpImplementation()).isEqualTo(DEFAULT_PDP_IMPLEMENTATION);
    }

    @Test
    void when_saplExtensionConfigFileIsEmpty_then_useDefaultConfig() {
        // GIVEN
        var fileMock = mock(File.class);
        when(fileMock.exists()).thenReturn(Boolean.TRUE);
        when(fileMock.canRead()).thenReturn(Boolean.TRUE);
        when(fileMock.length()).thenReturn(0L);
        var saplExtensionConfiguration = new SaplExtensionConfiguration(fileMock);

        // WHEN
        var saplMqttExtensionConfig = saplExtensionConfiguration.readConfigFile(fileMock);

        // THEN
        assertThat(saplMqttExtensionConfig.getPdpImplementation()).isEqualTo(DEFAULT_PDP_IMPLEMENTATION);
    }
}
