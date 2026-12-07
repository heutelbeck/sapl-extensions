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

import static io.sapl.mqtt.pep.MqttPep.ERROR_NOT_AUTHORIZED_NOTICE;

import com.hivemq.extension.sdk.api.annotations.NotNull;
import com.hivemq.extension.sdk.api.auth.PublishAuthorizer;
import com.hivemq.extension.sdk.api.auth.SimpleAuthenticator;
import com.hivemq.extension.sdk.api.auth.SubscriptionAuthorizer;
import com.hivemq.extension.sdk.api.auth.parameter.PublishAuthorizerInput;
import com.hivemq.extension.sdk.api.auth.parameter.PublishAuthorizerOutput;
import com.hivemq.extension.sdk.api.auth.parameter.SimpleAuthInput;
import com.hivemq.extension.sdk.api.auth.parameter.SimpleAuthOutput;
import com.hivemq.extension.sdk.api.auth.parameter.SubscriptionAuthorizerInput;
import com.hivemq.extension.sdk.api.auth.parameter.SubscriptionAuthorizerOutput;
import com.hivemq.extension.sdk.api.packets.connect.ConnackReasonCode;
import com.hivemq.extension.sdk.api.packets.disconnect.DisconnectReasonCode;
import com.hivemq.extension.sdk.api.packets.publish.AckReasonCode;
import com.hivemq.extension.sdk.api.packets.subscribe.SubackReasonCode;
import com.hivemq.extension.sdk.api.services.Services;

/**
 * Refuses every connection, subscription and publish as not authorized. Takes
 * the place of the policy enforcement point when it cannot start, so the broker
 * stays up for diagnosis while no client gets through.
 */
final class DenyAllEnforcement implements SimpleAuthenticator, SubscriptionAuthorizer, PublishAuthorizer {

    private static final DenyAllEnforcement INSTANCE = new DenyAllEnforcement();

    private DenyAllEnforcement() {
    }

    /**
     * Registers the refusal for new connections and for every subscription and
     * publish, and disconnects the clients that are already connected.
     */
    static void register() {
        Services.securityRegistry().setAuthenticatorProvider(input -> INSTANCE);
        Services.securityRegistry().setAuthorizerProvider(input -> INSTANCE);
        Services.clientService().iterateAllClients((context, sessionInformation) -> {
            if (sessionInformation.isConnected()) {
                Services.clientService().disconnectClient(sessionInformation.getClientIdentifier(), false,
                        DisconnectReasonCode.NOT_AUTHORIZED, ERROR_NOT_AUTHORIZED_NOTICE);
            }
        });
    }

    @Override
    public void onConnect(@NotNull SimpleAuthInput input, @NotNull SimpleAuthOutput output) {
        output.failAuthentication(ConnackReasonCode.NOT_AUTHORIZED, ERROR_NOT_AUTHORIZED_NOTICE);
    }

    @Override
    public void authorizeSubscribe(@NotNull SubscriptionAuthorizerInput input,
            @NotNull SubscriptionAuthorizerOutput output) {
        output.failAuthorization(SubackReasonCode.NOT_AUTHORIZED, ERROR_NOT_AUTHORIZED_NOTICE);
    }

    @Override
    public void authorizePublish(@NotNull PublishAuthorizerInput input, @NotNull PublishAuthorizerOutput output) {
        output.failAuthorization(AckReasonCode.NOT_AUTHORIZED, ERROR_NOT_AUTHORIZED_NOTICE);
    }
}
