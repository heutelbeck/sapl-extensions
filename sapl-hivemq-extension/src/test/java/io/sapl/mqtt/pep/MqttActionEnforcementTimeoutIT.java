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
package io.sapl.mqtt.pep;

import static io.sapl.mqtt.pep.MqttTestUtil.BROKER_HOST;
import static io.sapl.mqtt.pep.MqttTestUtil.BROKER_PORT;
import static io.sapl.mqtt.pep.MqttTestUtil.buildAndStartBroker;
import static io.sapl.mqtt.pep.MqttTestUtil.buildAndStartMqttClient;
import static io.sapl.mqtt.pep.MqttTestUtil.buildMqttPublishMessage;
import static io.sapl.mqtt.pep.MqttTestUtil.buildMqttSubscribeMessage;
import static io.sapl.mqtt.pep.MqttTestUtil.stopBroker;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.hivemq.client.mqtt.mqtt5.Mqtt5BlockingClient;
import com.hivemq.client.mqtt.mqtt5.Mqtt5Client;
import com.hivemq.client.mqtt.mqtt5.exceptions.Mqtt5ConnAckException;
import com.hivemq.client.mqtt.mqtt5.exceptions.Mqtt5PubAckException;
import com.hivemq.client.mqtt.mqtt5.exceptions.Mqtt5SubAckException;
import com.hivemq.client.mqtt.mqtt5.message.connect.connack.Mqtt5ConnAckReasonCode;
import com.hivemq.client.mqtt.mqtt5.message.publish.Mqtt5Publish;
import com.hivemq.client.mqtt.mqtt5.message.publish.puback.Mqtt5PubAckReasonCode;
import com.hivemq.client.mqtt.mqtt5.message.subscribe.Mqtt5Subscribe;
import com.hivemq.client.mqtt.mqtt5.message.subscribe.suback.Mqtt5SubAckReasonCode;
import com.hivemq.embedded.EmbeddedHiveMQ;

import io.sapl.api.pdp.AuthorizationDecision;
import io.sapl.api.pdp.IdentifiableAuthorizationDecision;
import io.sapl.api.pdp.MultiAuthorizationSubscription;
import io.sapl.reactive.api.pdp.ReactivePolicyDecisionPoint;
import io.sapl.mqtt.pep.util.SaplSubscriptionUtility;
import reactor.core.publisher.Flux;

class MqttActionEnforcementTimeoutIT {

    @TempDir
    Path dataFolder;
    @TempDir
    Path configFolder;
    @TempDir
    Path extensionFolder;

    @Test
    void when_timeoutWhileConnecting_then_denyConnection() {
        // GIVEN
        Flux<IdentifiableAuthorizationDecision> mqttConnectionDecisionFlux = Flux.never();

        ReactivePolicyDecisionPoint pdpMock = mock(ReactivePolicyDecisionPoint.class);
        when(pdpMock.decide(any(MultiAuthorizationSubscription.class))).thenReturn(mqttConnectionDecisionFlux);

        String              connectClientId    = "connectClient";
        Mqtt5BlockingClient blockingMqttClient = Mqtt5Client.builder().identifier(connectClientId)
                .serverHost(BROKER_HOST).serverPort(BROKER_PORT).buildBlocking();

        EmbeddedHiveMQ mqttBroker = buildAndStartBroker(dataFolder, configFolder, extensionFolder, pdpMock,
                "src/test/resources/config/timeout/connection");

        // THEN
        assertThatThrownBy(blockingMqttClient::connect).isExactlyInstanceOf(Mqtt5ConnAckException.class)
                .satisfies(e -> assertThat(((Mqtt5ConnAckException) e).getMqttMessage().getReasonCode())
                        .isEqualTo(Mqtt5ConnAckReasonCode.NOT_AUTHORIZED));

        // FINALLY
        stopBroker(mqttBroker);
    }

    @Test
    void when_timeoutWhileSubscribing_then_denySubscription() {
        // GIVEN
        String subscriptionClientId                               = "MQTT_CLIENT_SUBSCRIBE";
        String subscriptionClientMqttConnectionSaplSubscriptionId = SaplSubscriptionUtility
                .buildSubscriptionId(subscriptionClientId, MqttPep.CONNECT_AUTHZ_ACTION);

        Flux<IdentifiableAuthorizationDecision> mqttConnectionDecisionFlux   = Flux
                .just(new IdentifiableAuthorizationDecision(subscriptionClientMqttConnectionSaplSubscriptionId,
                        AuthorizationDecision.PERMIT));
        Flux<IdentifiableAuthorizationDecision> mqttSubscriptionDecisionFlux = Flux.never();

        ReactivePolicyDecisionPoint pdpMock = mock(ReactivePolicyDecisionPoint.class);
        when(pdpMock.decide(any(MultiAuthorizationSubscription.class))).thenReturn(mqttConnectionDecisionFlux)
                .thenReturn(mqttSubscriptionDecisionFlux);

        Mqtt5Subscribe subscribeMessage = buildMqttSubscribeMessage("topic");

        // WHEN
        EmbeddedHiveMQ      mqttBroker      = buildAndStartBroker(dataFolder, configFolder, extensionFolder, pdpMock,
                "src/test/resources/config/timeout/subscription");
        Mqtt5BlockingClient subscribeClient = buildAndStartMqttClient(subscriptionClientId);

        assertThatThrownBy(() -> subscribeClient.subscribe(subscribeMessage))
                .isExactlyInstanceOf(Mqtt5SubAckException.class)
                .satisfies(e -> assertThat(((Mqtt5SubAckException) e).getMqttMessage().getReasonCodes().get(0))
                        .isEqualTo(Mqtt5SubAckReasonCode.NOT_AUTHORIZED));

        // FINALLY
        stopBroker(mqttBroker);
    }

    @Test
    void when_timeoutWhilePublishing_then_denyPublish() {
        // GIVEN
        String publishClientId                               = "MQTT_CLIENT_PUBLISH";
        String publishClientMqttConnectionSaplSubscriptionId = SaplSubscriptionUtility
                .buildSubscriptionId(publishClientId, MqttPep.CONNECT_AUTHZ_ACTION);

        Flux<IdentifiableAuthorizationDecision> mqttConnectionDecisionFlux = Flux
                .just(new IdentifiableAuthorizationDecision(publishClientMqttConnectionSaplSubscriptionId,
                        AuthorizationDecision.PERMIT));
        Flux<IdentifiableAuthorizationDecision> mqttPublishDecisionFlux    = Flux.never();

        ReactivePolicyDecisionPoint pdpMock = mock(ReactivePolicyDecisionPoint.class);
        when(pdpMock.decide(any(MultiAuthorizationSubscription.class))).thenReturn(mqttConnectionDecisionFlux)
                .thenReturn(mqttPublishDecisionFlux);

        Mqtt5Publish publishMessage = buildMqttPublishMessage("denied_publish", 1, false);

        // WHEN
        EmbeddedHiveMQ      mqttBroker    = buildAndStartBroker(dataFolder, configFolder, extensionFolder, pdpMock,
                "src/test/resources/config/timeout/publish");
        Mqtt5BlockingClient publishClient = buildAndStartMqttClient(publishClientId);

        assertThatThrownBy(() -> publishClient.publish(publishMessage)).isExactlyInstanceOf(Mqtt5PubAckException.class)
                .satisfies(e -> assertThat(((Mqtt5PubAckException) e).getMqttMessage().getReasonCode())
                        .isEqualTo(Mqtt5PubAckReasonCode.NOT_AUTHORIZED));

        // FINALLY
        stopBroker(mqttBroker);
    }
}
