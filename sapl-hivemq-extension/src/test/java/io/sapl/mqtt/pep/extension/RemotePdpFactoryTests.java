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

import static io.sapl.mqtt.pep.config.SaplMqttExtensionConfig.REMOTE_PDP_TYPE_RSOCKET;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.gen.OctetKeyPairGenerator;

import io.sapl.api.test.tls.TestTlsMaterial;
import io.sapl.mqtt.pep.config.SaplMqttExtensionConfig;
import io.sapl.pdp.remote.RSocketRemotePolicyDecisionPoint;
import io.sapl.pdp.remote.RemoteHttpReactivePolicyDecisionPoint;
import lombok.val;

@DisplayName("Client of a remote PDP built from the extension settings")
class RemotePdpFactoryTests {

    @TempDir
    static Path directory;

    private static Path certificateFile;
    private static Path sealingKeyFile;

    @BeforeAll
    static void createFiles() throws IOException, JOSEException {
        certificateFile = TestTlsMaterial.generate(directory).certificateFile();
        sealingKeyFile  = Files.writeString(directory.resolve("node-key.json"),
                new OctetKeyPairGenerator(Curve.X25519).keyID("node").generate().toPublicJWK().toJSONString());
    }

    private static SaplMqttExtensionConfig settings(Consumer<SaplMqttExtensionConfig> change) {
        val config = new SaplMqttExtensionConfig();
        config.setPdpImplementation(SaplMqttExtensionConfig.PDP_IMPLEMENTATION_REMOTE);
        config.setRemotePdpHost("https://localhost:8443");
        config.setRemotePdpBearerToken("token");
        change.accept(config);
        return config;
    }

    private static Consumer<SaplMqttExtensionConfig> rsocket(Consumer<SaplMqttExtensionConfig> change) {
        return config -> {
            config.setRemotePdpType(REMOTE_PDP_TYPE_RSOCKET);
            config.setRemotePdpHost("localhost");
            config.setRemotePdpTls(true);
            change.accept(config);
        };
    }

    static Stream<Arguments> validSettings() {
        return Stream.of(
                arguments("https with a bearer token", (Consumer<SaplMqttExtensionConfig>) config -> {},
                        RemoteHttpReactivePolicyDecisionPoint.class),
                arguments("https with a trusted certificate, a sealing key, back-off and timeout",
                        (Consumer<SaplMqttExtensionConfig>) config -> {
                            config.setRemotePdpTrustCertificate(certificateFile.toString());
                            config.setRemotePdpSealTo(sealingKeyFile.toString());
                            config.setRemotePdpFirstBackOffMillis(100);
                            config.setRemotePdpMaxBackOffMillis(1000);
                            config.setRemotePdpTimeoutMillis(1000);
                        }, RemoteHttpReactivePolicyDecisionPoint.class),
                arguments("plain http with key and secret", (Consumer<SaplMqttExtensionConfig>) config -> {
                    config.setRemotePdpHost("http://localhost:8080");
                    config.setRemotePdpAllowInsecureTransport(true);
                    config.setRemotePdpBearerToken("");
                    config.setRemotePdpKey("key");
                    config.setRemotePdpSecret("secret");
                }, RemoteHttpReactivePolicyDecisionPoint.class),
                arguments("rsocket with TLS", rsocket(config -> {}), RSocketRemotePolicyDecisionPoint.class),
                arguments("rsocket with a trusted certificate, a sealing key and the binary format", rsocket(config -> {
                    config.setRemotePdpTls(false);
                    config.setRemotePdpTrustCertificate(certificateFile.toString());
                    config.setRemotePdpSealTo(sealingKeyFile.toString());
                    config.setRemotePdpFormat(SaplMqttExtensionConfig.REMOTE_PDP_FORMAT_BINARY);
                }), RSocketRemotePolicyDecisionPoint.class),
                arguments("rsocket over a unix domain socket", rsocket(config -> {
                    config.setRemotePdpTls(false);
                    config.setRemotePdpSocketPath(directory.resolve("pdp.sock").toString());
                }), RSocketRemotePolicyDecisionPoint.class));
    }

    @MethodSource("validSettings")
    @ParameterizedTest(name = "{0}")
    @DisplayName("Validated settings give the client of the chosen transport")
    void whenSettingsAreValidThenClientOfTheTransportIsBuilt(String description,
            Consumer<SaplMqttExtensionConfig> change, Class<?> transport) {
        assertThat(RemotePdpFactory.build(settings(change))).isInstanceOf(transport);
    }

    static Stream<Arguments> unreadableFiles() {
        return Stream.of(
                arguments("a missing certificate file",
                        (Consumer<SaplMqttExtensionConfig>) config -> config
                                .setRemotePdpTrustCertificate(directory.resolve("missing.pem").toString())),
                arguments("a certificate file without a certificate",
                        (Consumer<SaplMqttExtensionConfig>) config -> config
                                .setRemotePdpTrustCertificate(sealingKeyFile.toString())),
                arguments("a missing sealing key file",
                        (Consumer<SaplMqttExtensionConfig>) config -> config
                                .setRemotePdpSealTo(directory.resolve("missing.json").toString())),
                arguments("a sealing key file without a key", (Consumer<SaplMqttExtensionConfig>) config -> config
                        .setRemotePdpSealTo(certificateFile.toString())));
    }

    @MethodSource("unreadableFiles")
    @ParameterizedTest(name = "{0}")
    @DisplayName("A file the client needs and cannot read keeps the client from being built")
    void whenFileIsUnreadableThenNoClientIsBuilt(String description, Consumer<SaplMqttExtensionConfig> change) {
        val config = settings(change);

        assertThatThrownBy(() -> RemotePdpFactory.build(config)).isInstanceOf(IllegalStateException.class);
    }
}
