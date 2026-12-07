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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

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
import com.hivemq.extension.sdk.api.parameter.ExtensionInformation;
import com.hivemq.extension.sdk.api.parameter.ExtensionStartInput;
import com.hivemq.extension.sdk.api.parameter.ExtensionStartOutput;
import com.hivemq.extension.sdk.api.services.Services;
import com.hivemq.extension.sdk.api.services.auth.SecurityRegistry;
import com.hivemq.extension.sdk.api.services.auth.provider.AuthenticatorProvider;
import com.hivemq.extension.sdk.api.services.auth.provider.AuthorizerProvider;
import com.hivemq.extension.sdk.api.services.general.IterationCallback;
import com.hivemq.extension.sdk.api.services.general.IterationContext;
import com.hivemq.extension.sdk.api.services.session.ClientService;
import com.hivemq.extension.sdk.api.services.session.SessionInformation;

import io.sapl.mqtt.pep.config.SaplMqttExtensionConfig;
import io.sapl.mqtt.pep.extension.ConfigInitUtility;
import io.sapl.mqtt.pep.extension.PdpInitUtility;
import io.sapl.reactive.api.pdp.ReactivePolicyDecisionPoint;
import lombok.val;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("HiveMQ PEP extension main")
class HivemqPepExtensionMainTests {

    private static final String CONNECTED_CLIENT = "connected-client";

    @Mock
    ExtensionStartInput  extensionStartInput;
    @Mock
    ExtensionStartOutput extensionStartOutput;
    @Mock
    ExtensionInformation extensionInformation;
    @Mock
    SecurityRegistry     securityRegistry;
    @Mock
    ClientService        clientService;
    @Mock
    SessionInformation   connectedSession;

    @BeforeEach
    void setUpBroker() {
        when(extensionStartInput.getExtensionInformation()).thenReturn(extensionInformation);
        when(connectedSession.isConnected()).thenReturn(true);
        when(connectedSession.getClientIdentifier()).thenReturn(CONNECTED_CLIENT);
        when(clientService.iterateAllClients(any())).thenAnswer(invocation -> {
            IterationCallback<SessionInformation> callback = invocation.getArgument(0);
            callback.iterate(mock(IterationContext.class), connectedSession);
            return null;
        });
    }

    private void startWithFailingPep() {
        try (val services = mockStatic(Services.class); val configInit = mockStatic(ConfigInitUtility.class)) {
            services.when(Services::securityRegistry).thenReturn(securityRegistry);
            services.when(Services::clientService).thenReturn(clientService);
            configInit.when(() -> ConfigInitUtility.getSaplMqttExtensionConfig(any(), any()))
                    .thenThrow(new IllegalArgumentException("The configuration is invalid."));

            new HivemqPepExtensionMain().extensionStart(extensionStartInput, extensionStartOutput);
        }
    }

    private AuthorizerProvider registeredAuthorizerProvider() {
        val captor = ArgumentCaptor.forClass(AuthorizerProvider.class);
        verify(securityRegistry).setAuthorizerProvider(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("A PEP that cannot start keeps the broker up instead of letting it run without enforcement")
    void whenPepCannotStartThenExtensionStartupIsNotPrevented() {
        startWithFailingPep();

        verify(extensionStartOutput, never()).preventExtensionStartup(anyString());
    }

    @Test
    @DisplayName("A PEP that cannot start refuses every connection as not authorized")
    void whenPepCannotStartThenEveryConnectionIsRefused() {
        startWithFailingPep();
        val captor = ArgumentCaptor.forClass(AuthenticatorProvider.class);
        verify(securityRegistry).setAuthenticatorProvider(captor.capture());
        val authenticator = (SimpleAuthenticator) captor.getValue().getAuthenticator(null);
        val output        = mock(SimpleAuthOutput.class);

        authenticator.onConnect(mock(SimpleAuthInput.class), output);

        verify(output).failAuthentication(eq(ConnackReasonCode.NOT_AUTHORIZED), anyString());
    }

    @Test
    @DisplayName("A PEP that cannot start refuses every subscription as not authorized")
    void whenPepCannotStartThenEverySubscriptionIsRefused() {
        startWithFailingPep();
        val authorizer = (SubscriptionAuthorizer) registeredAuthorizerProvider().getAuthorizer(null);
        val output     = mock(SubscriptionAuthorizerOutput.class);

        authorizer.authorizeSubscribe(mock(SubscriptionAuthorizerInput.class), output);

        verify(output).failAuthorization(eq(SubackReasonCode.NOT_AUTHORIZED), anyString());
    }

    @Test
    @DisplayName("A PEP that cannot start refuses every publish as not authorized")
    void whenPepCannotStartThenEveryPublishIsRefused() {
        startWithFailingPep();
        val authorizer = (PublishAuthorizer) registeredAuthorizerProvider().getAuthorizer(null);
        val output     = mock(PublishAuthorizerOutput.class);

        authorizer.authorizePublish(mock(PublishAuthorizerInput.class), output);

        verify(output).failAuthorization(eq(AckReasonCode.NOT_AUTHORIZED), anyString());
    }

    @Test
    @DisplayName("A PEP that cannot start disconnects the clients that are already connected")
    void whenPepCannotStartThenConnectedClientsAreDisconnected() {
        startWithFailingPep();

        verify(clientService).disconnectClient(eq(CONNECTED_CLIENT), eq(false), eq(DisconnectReasonCode.NOT_AUTHORIZED),
                anyString());
    }

    @Test
    @DisplayName("An injected PDP is used without building another one from the configuration")
    void whenPdpIsInjectedThenNoPdpIsBuiltFromTheConfiguration() {
        val extensionMain = new HivemqPepExtensionMain("config", mock(ReactivePolicyDecisionPoint.class));

        try (val services = mockStatic(Services.class);
                val configInit = mockStatic(ConfigInitUtility.class);
                val pdpInit = mockStatic(PdpInitUtility.class)) {
            services.when(Services::securityRegistry).thenReturn(securityRegistry);
            services.when(Services::clientService).thenReturn(clientService);
            configInit.when(() -> ConfigInitUtility.getSaplMqttExtensionConfig(any(), any()))
                    .thenReturn(new SaplMqttExtensionConfig());

            extensionMain.extensionStart(extensionStartInput, extensionStartOutput);

            pdpInit.verify(() -> PdpInitUtility.buildPdp(any(), any(), any()), never());
        }
    }
}
