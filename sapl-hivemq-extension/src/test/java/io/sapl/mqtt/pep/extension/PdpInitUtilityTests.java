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

import static io.sapl.mqtt.pep.MqttPep.SUBSCRIBE_AUTHZ_ACTION;
import static io.sapl.mqtt.pep.util.SaplSubscriptionUtility.ENVIRONMENT_AUTHZ_ACTION_TYPE;
import static io.sapl.mqtt.pep.util.SaplSubscriptionUtility.ENVIRONMENT_CLIENT_ID;
import static io.sapl.mqtt.pep.util.SaplSubscriptionUtility.ENVIRONMENT_TOPIC;
import static io.sapl.mqtt.pep.util.SaplSubscriptionUtility.ENVIRONMENT_USER_NAME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.io.File;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import tools.jackson.databind.node.JsonNodeFactory;

import io.sapl.api.pdp.AuthorizationSubscription;
import io.sapl.api.pdp.Decision;
import io.sapl.mqtt.pep.config.SaplMqttExtensionConfig;
import io.sapl.pdp.PolicyDecisionPointBuilder;
import io.sapl.pdp.remote.RemoteHttpReactivePolicyDecisionPoint;
import lombok.val;

@DisplayName("PDP init utility")
class PdpInitUtilityTests {

    private static final JsonNodeFactory JSON = JsonNodeFactory.instance;

    @Test
    @DisplayName("An unknown pdp-implementation builds no PDP and names the implementation")
    void whenPdpImplementationIsUnknownThenBuildingFails() {
        val config = new SaplMqttExtensionConfig();
        config.setPdpImplementation("false");

        assertThatThrownBy(() -> PdpInitUtility.buildPdp(config, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(PdpInitUtility.ERROR_PDP_IMPLEMENTATION_UNKNOWN.formatted("false"));
    }

    @Test
    void when_policiesPathIsNotProvidedAndPathFromConfigIsNotRelativeToExtensionHome_then_getPoliciesPathFromConfig() {
        // GIVEN
        var saplMqttExtensionConfigMock = Mockito.mock(SaplMqttExtensionConfig.class);
        when(saplMqttExtensionConfigMock.getPdpImplementation()).thenReturn(PdpInitUtility.EMBEDDED_PDP_IDENTIFIER);
        when(saplMqttExtensionConfigMock.isEmbeddedPdpPoliciesPathRelativeToExtensionHome()).thenReturn(Boolean.FALSE);
        when(saplMqttExtensionConfigMock.getEmbeddedPdpPoliciesPath())
                .thenReturn(new File("src/test/resources/policies").getAbsolutePath());
        var subject  = JSON.objectNode().put(ENVIRONMENT_CLIENT_ID, "MQTT_CLIENT_SUBSCRIBE").put(ENVIRONMENT_USER_NAME,
                "user1");
        var action   = JSON.objectNode().put(ENVIRONMENT_AUTHZ_ACTION_TYPE, SUBSCRIBE_AUTHZ_ACTION);
        var resource = JSON.objectNode().put(ENVIRONMENT_TOPIC, "topic");

        // WHEN
        var pdp = PdpInitUtility.buildPdp(saplMqttExtensionConfigMock, null, null);

        // THEN
        assertThat(pdp).isNotNull();
        var authzDecision = pdp.decide(AuthorizationSubscription.of(subject, action, resource)).blockFirst();
        assertThat(authzDecision).isNotNull();
        assertThat(authzDecision.decision()).isEqualTo(Decision.PERMIT);
    }

    @Test
    void when_policiesPathIsNotProvidedAndPathFromConfigIsRelativeToExtensionHome_then_getPoliciesPathFromConfig() {
        // GIVEN
        var saplMqttExtensionConfigMock = Mockito.mock(SaplMqttExtensionConfig.class);
        when(saplMqttExtensionConfigMock.getPdpImplementation()).thenReturn(PdpInitUtility.EMBEDDED_PDP_IDENTIFIER);
        when(saplMqttExtensionConfigMock.isEmbeddedPdpPoliciesPathRelativeToExtensionHome()).thenReturn(Boolean.TRUE);
        when(saplMqttExtensionConfigMock.getEmbeddedPdpPoliciesPath()).thenReturn("/resources/policies");
        var subject  = JSON.objectNode().put(ENVIRONMENT_CLIENT_ID, "MQTT_CLIENT_SUBSCRIBE").put(ENVIRONMENT_USER_NAME,
                "user1");
        var action   = JSON.objectNode().put(ENVIRONMENT_AUTHZ_ACTION_TYPE, SUBSCRIBE_AUTHZ_ACTION);
        var resource = JSON.objectNode().put(ENVIRONMENT_TOPIC, "topic");

        // WHEN
        var pdp = PdpInitUtility.buildPdp(saplMqttExtensionConfigMock, new File("src/test"), null);

        // THEN
        assertThat(pdp).isNotNull();
        var authzDecision = pdp.decide(AuthorizationSubscription.of(subject, action, resource)).blockFirst();
        assertThat(authzDecision).isNotNull();
        assertThat(authzDecision.decision()).isEqualTo(Decision.PERMIT);
    }

    @Test
    @DisplayName("An embedded PDP that cannot be built fails the build instead of returning no PDP")
    void whenEmbeddedPdpCannotBeBuiltThenBuildingFails() {
        val config = new SaplMqttExtensionConfig();

        try (val pdpBuilder = Mockito.mockStatic(PolicyDecisionPointBuilder.class)) {
            pdpBuilder.when(PolicyDecisionPointBuilder::withDefaults)
                    .thenThrow(new IllegalStateException("The policies cannot be loaded."));

            assertThatThrownBy(() -> PdpInitUtility.buildPdp(config, null, "/policies"))
                    .isInstanceOf(IllegalStateException.class).hasMessage(PdpInitUtility.ERROR_EMBEDDED_PDP_FAILED
                            .formatted("/policies", "The policies cannot be loaded."));
        }
    }

    @Test
    @DisplayName("A remote pdp-implementation builds the client of a remote PDP")
    void whenPdpImplementationIsRemoteThenRemotePdpClientIsBuilt() {
        val config = new SaplMqttExtensionConfig();
        config.setPdpImplementation(PdpInitUtility.REMOTE_PDP_IDENTIFIER);
        config.setRemotePdpHost("https://pdp.example.org:8443");
        config.setRemotePdpBearerToken("token");

        assertThat(PdpInitUtility.buildPdp(config, null, null))
                .isInstanceOf(RemoteHttpReactivePolicyDecisionPoint.class);
    }
}
