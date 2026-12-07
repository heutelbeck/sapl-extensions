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
package io.sapl.mqtt.pep.constraint;

import static io.sapl.mqtt.pep.MqttTestUtil.BROKER_HOST;
import static io.sapl.mqtt.pep.MqttTestUtil.BROKER_PORT;
import static io.sapl.mqtt.pep.MqttTestUtil.PUBLISH_MESSAGE_PAYLOAD;
import static io.sapl.mqtt.pep.MqttTestUtil.buildAndStartBroker;
import static io.sapl.mqtt.pep.MqttTestUtil.buildAndStartMqttClient;
import static io.sapl.mqtt.pep.MqttTestUtil.buildMqttPublishMessage;
import static io.sapl.mqtt.pep.MqttTestUtil.buildMqttSubscribeMessage;
import static io.sapl.mqtt.pep.MqttTestUtil.stopBroker;
import static io.sapl.mqtt.pep.constraint.Constraints.ENVIRONMENT_CONSTRAINT_TYPE;
import static io.sapl.mqtt.pep.constraint.Constraints.ENVIRONMENT_ENABLED;
import static io.sapl.mqtt.pep.constraint.Constraints.ENVIRONMENT_LIMIT_MQTT_ACTION_DURATION;
import static io.sapl.mqtt.pep.constraint.Constraints.ENVIRONMENT_STATUS;
import static io.sapl.mqtt.pep.constraint.Constraints.ENVIRONMENT_TIME_LIMIT;
import static io.sapl.mqtt.pep.constraint.SubscriptionConstraints.ENVIRONMENT_RESUBSCRIBE_MQTT_SUBSCRIPTION;
import static org.awaitility.Awaitility.await;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import com.hivemq.client.mqtt.MqttGlobalPublishFilter;
import com.hivemq.client.mqtt.mqtt5.Mqtt5BlockingClient;
import com.hivemq.client.mqtt.mqtt5.Mqtt5Client;
import com.hivemq.client.mqtt.mqtt5.exceptions.Mqtt5ConnAckException;
import com.hivemq.client.mqtt.mqtt5.exceptions.Mqtt5SubAckException;
import com.hivemq.client.mqtt.mqtt5.message.connect.connack.Mqtt5ConnAckReasonCode;
import com.hivemq.client.mqtt.mqtt5.message.publish.Mqtt5Publish;
import com.hivemq.client.mqtt.mqtt5.message.subscribe.Mqtt5Subscribe;
import com.hivemq.client.mqtt.mqtt5.message.subscribe.suback.Mqtt5SubAckReasonCode;
import com.hivemq.embedded.EmbeddedHiveMQ;
import com.nimbusds.jose.util.StandardCharset;

import io.sapl.api.model.ArrayValue;
import io.sapl.api.model.ObjectValue;
import io.sapl.api.model.Value;
import io.sapl.api.pdp.AuthorizationDecision;
import io.sapl.api.pdp.Decision;
import io.sapl.api.pdp.IdentifiableAuthorizationDecision;
import io.sapl.api.pdp.MultiAuthorizationSubscription;
import io.sapl.reactive.api.pdp.ReactivePolicyDecisionPoint;
import io.sapl.mqtt.pep.MqttPep;
import io.sapl.mqtt.pep.util.SaplSubscriptionUtility;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

class ConstraintHandlingIT {

    @TempDir
    Path dataFolder;
    @TempDir
    Path configFolder;
    @TempDir
    Path extensionFolder;

    private static final String SUBSCRIPTION_CLIENT_ID = "subscriptionClient";
    private static final String TOPIC                  = "testTopic";

    @Test
    @Timeout(30)
    void when_mqttSubscriptionTimeoutIsSetAndNoSaplDecisionOccursWhileMqttSubscriptionExists_then_timeoutMqttSubscription()
            throws InterruptedException {
        // GIVEN
        String subscriptionClientMqttConnectionSaplSubscriptionId   = SaplSubscriptionUtility
                .buildSubscriptionId(SUBSCRIPTION_CLIENT_ID, MqttPep.CONNECT_AUTHZ_ACTION);
        String subscriptionClientMqttSubscriptionSaplSubscriptionId = SaplSubscriptionUtility
                .buildSubscriptionId(SUBSCRIPTION_CLIENT_ID, MqttPep.SUBSCRIBE_AUTHZ_ACTION, TOPIC);
        String subscriptionClientMqttPublishSaplSubscriptionId      = SaplSubscriptionUtility
                .buildSubscriptionId(SUBSCRIPTION_CLIENT_ID, MqttPep.PUBLISH_AUTHZ_ACTION, TOPIC);

        ArrayValue mqttSubscriptionTimeLimitObligation = buildTimeLimitObligation(1);

        Flux<IdentifiableAuthorizationDecision> subscriptionClientConnectionDecisionFlux       = Flux
                .<IdentifiableAuthorizationDecision>never().mergeWith(Flux.just(new IdentifiableAuthorizationDecision(
                        subscriptionClientMqttConnectionSaplSubscriptionId, AuthorizationDecision.PERMIT)));
        Flux<IdentifiableAuthorizationDecision> subscriptionClientMqttSubscriptionDecisionFlux = Flux.just(
                new IdentifiableAuthorizationDecision(subscriptionClientMqttSubscriptionSaplSubscriptionId,
                        new AuthorizationDecision(Decision.PERMIT, mqttSubscriptionTimeLimitObligation,
                                Value.EMPTY_ARRAY, Value.UNDEFINED)),
                new IdentifiableAuthorizationDecision(subscriptionClientMqttConnectionSaplSubscriptionId,
                        AuthorizationDecision.PERMIT));
        Flux<IdentifiableAuthorizationDecision> subscriptionClientMqttPublishDecisionFlux      = Flux
                .<IdentifiableAuthorizationDecision>never()
                .mergeWith(Flux.just(
                        new IdentifiableAuthorizationDecision(subscriptionClientMqttConnectionSaplSubscriptionId,
                                AuthorizationDecision.PERMIT),
                        new IdentifiableAuthorizationDecision(subscriptionClientMqttPublishSaplSubscriptionId,
                                AuthorizationDecision.PERMIT)));

        ReactivePolicyDecisionPoint pdpMock = mock(ReactivePolicyDecisionPoint.class);
        when(pdpMock.decide(any(MultiAuthorizationSubscription.class)))
                .thenReturn(subscriptionClientConnectionDecisionFlux)
                .thenReturn(subscriptionClientMqttSubscriptionDecisionFlux)
                .thenReturn(subscriptionClientMqttPublishDecisionFlux);

        Mqtt5Subscribe subscribeMessage = buildMqttSubscribeMessage(TOPIC);
        Mqtt5Publish   publishMessage   = buildMqttPublishMessage(TOPIC, false);

        // WHEN
        EmbeddedHiveMQ mqttBroker = buildAndStartBroker(dataFolder, configFolder, extensionFolder, pdpMock);

        Mqtt5BlockingClient subscribeClient = buildAndStartMqttClient(SUBSCRIPTION_CLIENT_ID);
        subscribeClient.subscribe(subscribeMessage);
        subscribeClient.publish(publishMessage);
        assertThat(subscribeClient.publishes(MqttGlobalPublishFilter.SUBSCRIBED).receive(800, TimeUnit.MILLISECONDS))
                .isPresent();

        // THEN
        await().atMost(5, TimeUnit.SECONDS).untilAsserted(() -> {
            subscribeClient.publish(publishMessage);
            assertThat(
                    subscribeClient.publishes(MqttGlobalPublishFilter.SUBSCRIBED).receive(1000, TimeUnit.MILLISECONDS))
                    .isEmpty();
        });
        verify(pdpMock, times(3)).decide(any(MultiAuthorizationSubscription.class));

        // FINALLY
        stopBroker(mqttBroker);
    }

    @Test
    @Timeout(30)
    void when_constraintResubscribeMqttSubscriptionsIsSetAndSaplDecisionChangesToPermit_then_resubscribeClientToTopic() {
        // GIVEN
        String subscriptionClientMqttConnectionSaplSubscriptionId   = SaplSubscriptionUtility
                .buildSubscriptionId(SUBSCRIPTION_CLIENT_ID, MqttPep.CONNECT_AUTHZ_ACTION);
        String subscriptionClientMqttSubscriptionSaplSubscriptionId = SaplSubscriptionUtility
                .buildSubscriptionId(SUBSCRIPTION_CLIENT_ID, MqttPep.SUBSCRIBE_AUTHZ_ACTION, TOPIC);
        String publishClientId                                      = "publishClient";
        String publishClientMqttConnectionSaplSubscriptionId        = SaplSubscriptionUtility
                .buildSubscriptionId(publishClientId, MqttPep.CONNECT_AUTHZ_ACTION);
        String publishClientMqttPublishSaplSubscriptionId           = SaplSubscriptionUtility
                .buildSubscriptionId(publishClientId, MqttPep.PUBLISH_AUTHZ_ACTION, TOPIC);

        ArrayValue resubscribeObligation = ArrayValue.builder()
                .add(ObjectValue.builder()
                        .put(ENVIRONMENT_CONSTRAINT_TYPE, Value.of(ENVIRONMENT_RESUBSCRIBE_MQTT_SUBSCRIPTION))
                        .put(ENVIRONMENT_STATUS, Value.of(ENVIRONMENT_ENABLED)).build())
                .build();

        Flux<IdentifiableAuthorizationDecision> subscriptionClientConnectionDecisionFlux                 = Flux
                .just(new IdentifiableAuthorizationDecision(subscriptionClientMqttConnectionSaplSubscriptionId,
                        AuthorizationDecision.PERMIT));
        AtomicBoolean                           isCompleteSubscriptionClientMqttSubscriptionDecisionFlux = new AtomicBoolean(
                false);
        Flux<IdentifiableAuthorizationDecision> subscriptionClientMqttSubscriptionDecisionFlux           = Flux
                .just(new IdentifiableAuthorizationDecision(subscriptionClientMqttSubscriptionSaplSubscriptionId,
                        AuthorizationDecision.PERMIT),
                        new IdentifiableAuthorizationDecision(subscriptionClientMqttSubscriptionSaplSubscriptionId,
                                AuthorizationDecision.DENY),
                        new IdentifiableAuthorizationDecision(subscriptionClientMqttSubscriptionSaplSubscriptionId,
                                new AuthorizationDecision(Decision.PERMIT, resubscribeObligation, Value.EMPTY_ARRAY,
                                        Value.UNDEFINED)))
                .delayElements(Duration.ofSeconds(2))
                .startWith(new IdentifiableAuthorizationDecision(subscriptionClientMqttConnectionSaplSubscriptionId,
                        AuthorizationDecision.PERMIT))
                .doOnComplete(() -> isCompleteSubscriptionClientMqttSubscriptionDecisionFlux.set(true));
        Flux<IdentifiableAuthorizationDecision> publishClientConnectionDecisionFlux                      = Flux
                .just(new IdentifiableAuthorizationDecision(publishClientMqttConnectionSaplSubscriptionId,
                        AuthorizationDecision.PERMIT));
        Flux<IdentifiableAuthorizationDecision> publishClientMqttPublishDecisionFlux                     = Flux.just(
                new IdentifiableAuthorizationDecision(publishClientMqttConnectionSaplSubscriptionId,
                        AuthorizationDecision.PERMIT),
                new IdentifiableAuthorizationDecision(publishClientMqttPublishSaplSubscriptionId,
                        AuthorizationDecision.PERMIT));

        ReactivePolicyDecisionPoint pdpMock = mock(ReactivePolicyDecisionPoint.class);
        when(pdpMock.decide(any(MultiAuthorizationSubscription.class)))
                .thenReturn(subscriptionClientConnectionDecisionFlux).thenReturn(publishClientConnectionDecisionFlux)
                .thenReturn(subscriptionClientMqttSubscriptionDecisionFlux)
                .thenReturn(publishClientMqttPublishDecisionFlux);

        Mqtt5Subscribe subscribeMessage = buildMqttSubscribeMessage(TOPIC);
        Mqtt5Publish   publishMessage   = buildMqttPublishMessage(TOPIC, false);

        EmbeddedHiveMQ mqttBroker = buildAndStartBroker(dataFolder, configFolder, extensionFolder, pdpMock);

        Mqtt5BlockingClient subscribeClient = buildAndStartMqttClient(SUBSCRIPTION_CLIENT_ID);
        Mqtt5BlockingClient publishClient   = buildAndStartMqttClient(publishClientId);

        // WHEN
        subscribeClient.subscribe(subscribeMessage);
        await().atMost(5, TimeUnit.SECONDS).untilTrue(isCompleteSubscriptionClientMqttSubscriptionDecisionFlux);

        // THEN
        await().atMost(10, TimeUnit.SECONDS).untilAsserted(() -> {
            publishClient.publish(publishMessage);
            Optional<Mqtt5Publish> receivedMessage = subscribeClient.publishes(MqttGlobalPublishFilter.ALL).receive(3,
                    TimeUnit.SECONDS);
            assertThat(receivedMessage).isPresent();
            assertThat(new String(receivedMessage.get().getPayloadAsBytes(), StandardCharset.UTF_8))
                    .isEqualTo(PUBLISH_MESSAGE_PAYLOAD);
        });

        verify(pdpMock, times(4)).decide(any(MultiAuthorizationSubscription.class));

        // FINALLY
        stopBroker(mqttBroker);
    }

    @Test
    @Timeout(30)
    void when_obligationForMqttSubscriptionFailed_then_denyMqttSubscription() {
        // GIVEN
        String subscriptionClientMqttConnectionSaplSubscriptionId   = SaplSubscriptionUtility
                .buildSubscriptionId(SUBSCRIPTION_CLIENT_ID, MqttPep.CONNECT_AUTHZ_ACTION);
        String subscriptionClientMqttSubscriptionSaplSubscriptionId = SaplSubscriptionUtility
                .buildSubscriptionId(SUBSCRIPTION_CLIENT_ID, MqttPep.SUBSCRIBE_AUTHZ_ACTION, TOPIC);

        ArrayValue illegalConstraint = ArrayValue.builder()
                .add(ObjectValue.builder().put("illegalConstraint", Value.of(5)).build()).build();

        Flux<IdentifiableAuthorizationDecision> subscriptionClientConnectionDecisionFlux       = Flux
                .just(new IdentifiableAuthorizationDecision(subscriptionClientMqttConnectionSaplSubscriptionId,
                        AuthorizationDecision.PERMIT));
        Flux<IdentifiableAuthorizationDecision> subscriptionClientMqttSubscriptionDecisionFlux = Flux.just(
                new IdentifiableAuthorizationDecision(subscriptionClientMqttConnectionSaplSubscriptionId,
                        AuthorizationDecision.PERMIT),
                new IdentifiableAuthorizationDecision(subscriptionClientMqttSubscriptionSaplSubscriptionId,
                        new AuthorizationDecision(Decision.PERMIT, illegalConstraint, Value.EMPTY_ARRAY,
                                Value.UNDEFINED)));

        ReactivePolicyDecisionPoint pdpMock = mock(ReactivePolicyDecisionPoint.class);
        when(pdpMock.decide(any(MultiAuthorizationSubscription.class)))
                .thenReturn(subscriptionClientConnectionDecisionFlux)
                .thenReturn(subscriptionClientMqttSubscriptionDecisionFlux);

        Mqtt5Subscribe subscribeMessage = buildMqttSubscribeMessage(TOPIC);

        // WHEN
        EmbeddedHiveMQ      mqttBroker      = buildAndStartBroker(dataFolder, configFolder, extensionFolder, pdpMock);
        Mqtt5BlockingClient subscribeClient = buildAndStartMqttClient(SUBSCRIPTION_CLIENT_ID);

        // THEN
        assertThatThrownBy(() -> subscribeClient.subscribe(subscribeMessage))
                .isExactlyInstanceOf(Mqtt5SubAckException.class)
                .satisfies(e -> assertThat(((Mqtt5SubAckException) e).getMqttMessage().getReasonCodes().get(0))
                        .isEqualTo(Mqtt5SubAckReasonCode.NOT_AUTHORIZED));
        verify(pdpMock, times(2)).decide(any(MultiAuthorizationSubscription.class));

        // FINALLY
        stopBroker(mqttBroker);
    }

    @Test
    @Timeout(30)
    void when_obligationForMqttConnectionFailed_then_cancelMqttSubscription() {
        // GIVEN
        String     subscriptionClientMqttConnectionSaplSubscriptionId = SaplSubscriptionUtility
                .buildSubscriptionId(SUBSCRIPTION_CLIENT_ID, MqttPep.CONNECT_AUTHZ_ACTION);
        ArrayValue illegalConstraint                                  = ArrayValue.builder()
                .add(ObjectValue.builder().put("illegalConstraint", Value.of(5)).build()).build();

        Flux<IdentifiableAuthorizationDecision> subscriptionClientConnectionDecisionFlux = Flux
                .just(new IdentifiableAuthorizationDecision(subscriptionClientMqttConnectionSaplSubscriptionId,
                        new AuthorizationDecision(Decision.PERMIT, illegalConstraint, Value.EMPTY_ARRAY,
                                Value.UNDEFINED)));

        ReactivePolicyDecisionPoint pdpMock = mock(ReactivePolicyDecisionPoint.class);
        when(pdpMock.decide(any(MultiAuthorizationSubscription.class)))
                .thenReturn(subscriptionClientConnectionDecisionFlux);

        Mqtt5BlockingClient blockingMqttSubscriptionClient = Mqtt5Client.builder().identifier(SUBSCRIPTION_CLIENT_ID)
                .serverHost(BROKER_HOST).serverPort(BROKER_PORT).buildBlocking();

        // WHEN
        EmbeddedHiveMQ mqttBroker = buildAndStartBroker(dataFolder, configFolder, extensionFolder, pdpMock);

        // THEN
        assertThatThrownBy(blockingMqttSubscriptionClient::connect).isExactlyInstanceOf(Mqtt5ConnAckException.class)
                .satisfies(e -> assertThat(((Mqtt5ConnAckException) e).getMqttMessage().getReasonCode())
                        .isEqualTo(Mqtt5ConnAckReasonCode.NOT_AUTHORIZED));
        verify(pdpMock, times(1)).decide(any(MultiAuthorizationSubscription.class));

        // FINALLY
        stopBroker(mqttBroker);
    }

    @Test
    @Timeout(30)
    void when_mqttSubscriptionTimeoutIsSetAndSaplDecisionOccursAfterAsyncProcessingTimeout_then_doNotBuildTimeout() {
        // GIVEN
        String subscriptionClientMqttConnectionSaplSubscriptionId   = SaplSubscriptionUtility
                .buildSubscriptionId(SUBSCRIPTION_CLIENT_ID, MqttPep.CONNECT_AUTHZ_ACTION);
        String subscriptionClientMqttSubscriptionSaplSubscriptionId = SaplSubscriptionUtility
                .buildSubscriptionId(SUBSCRIPTION_CLIENT_ID, MqttPep.SUBSCRIBE_AUTHZ_ACTION, TOPIC);

        ArrayValue mqttSubscriptionTimeLimitObligation = buildTimeLimitObligation(1);

        Flux<IdentifiableAuthorizationDecision>       subscriptionClientConnectionDecisionFlux = Flux
                .<IdentifiableAuthorizationDecision>never().mergeWith(Flux.just(new IdentifiableAuthorizationDecision(
                        subscriptionClientMqttConnectionSaplSubscriptionId, AuthorizationDecision.PERMIT)));
        AtomicBoolean                                 wasCanceled                              = new AtomicBoolean(
                false);
        Sinks.Many<IdentifiableAuthorizationDecision> emitterUndefined                         = Sinks.many()
                .multicast().directAllOrNothing();

        ReactivePolicyDecisionPoint pdpMock = mock(ReactivePolicyDecisionPoint.class);
        when(pdpMock.decide(any(MultiAuthorizationSubscription.class)))
                .thenReturn(subscriptionClientConnectionDecisionFlux)
                .thenReturn(emitterUndefined.asFlux().doOnCancel(() -> wasCanceled.set(true)));

        Mqtt5Subscribe subscribeMessage = buildMqttSubscribeMessage(TOPIC);

        // WHEN
        EmbeddedHiveMQ      mqttBroker      = buildAndStartBroker(dataFolder, configFolder, extensionFolder, pdpMock);
        Mqtt5BlockingClient subscribeClient = buildAndStartMqttClient(SUBSCRIPTION_CLIENT_ID);
        assertThatThrownBy(() -> subscribeClient.subscribe(subscribeMessage))
                .isExactlyInstanceOf(Mqtt5SubAckException.class)
                .satisfies(e -> assertThat(((Mqtt5SubAckException) e).getMqttMessage().getReasonCodes().get(0))
                        .isEqualTo(Mqtt5SubAckReasonCode.NOT_AUTHORIZED));

        emitterUndefined.tryEmitNext(new IdentifiableAuthorizationDecision(
                subscriptionClientMqttSubscriptionSaplSubscriptionId, new AuthorizationDecision(Decision.PERMIT,
                        mqttSubscriptionTimeLimitObligation, Value.EMPTY_ARRAY, Value.UNDEFINED)));

        // THEN
        verify(pdpMock, times(2)).decide(any(MultiAuthorizationSubscription.class));
        assertThat(wasCanceled.get()).isFalse();

        // FINALLY
        stopBroker(mqttBroker);
    }

    private static ArrayValue buildTimeLimitObligation(long timeLimitSeconds) {
        return ArrayValue.builder()
                .add(ObjectValue.builder()
                        .put(ENVIRONMENT_CONSTRAINT_TYPE, Value.of(ENVIRONMENT_LIMIT_MQTT_ACTION_DURATION))
                        .put(ENVIRONMENT_TIME_LIMIT, Value.of(timeLimitSeconds)).build())
                .build();
    }
}
