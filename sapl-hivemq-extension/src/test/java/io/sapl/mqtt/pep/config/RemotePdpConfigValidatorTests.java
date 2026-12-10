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

import static io.sapl.mqtt.pep.config.RemotePdpConfigValidator.ERROR_AUTHENTICATION_REQUIRED;
import static io.sapl.mqtt.pep.config.RemotePdpConfigValidator.ERROR_BACK_OFF_INCOMPLETE;
import static io.sapl.mqtt.pep.config.RemotePdpConfigValidator.ERROR_BACK_OFF_INVALID;
import static io.sapl.mqtt.pep.config.RemotePdpConfigValidator.ERROR_CONNECTIONS_INVALID;
import static io.sapl.mqtt.pep.config.RemotePdpConfigValidator.ERROR_FORMAT_INVALID;
import static io.sapl.mqtt.pep.config.RemotePdpConfigValidator.ERROR_HOST_INVALID;
import static io.sapl.mqtt.pep.config.RemotePdpConfigValidator.ERROR_HOST_REQUIRED_HTTP;
import static io.sapl.mqtt.pep.config.RemotePdpConfigValidator.ERROR_HOST_REQUIRED_RSOCKET;
import static io.sapl.mqtt.pep.config.RemotePdpConfigValidator.ERROR_INSECURE_CREDENTIAL_TRANSPORT;
import static io.sapl.mqtt.pep.config.RemotePdpConfigValidator.ERROR_KEEP_ALIVE_INVALID;
import static io.sapl.mqtt.pep.config.RemotePdpConfigValidator.ERROR_PORT_INVALID;
import static io.sapl.mqtt.pep.config.RemotePdpConfigValidator.ERROR_SECRET_EMPTY;
import static io.sapl.mqtt.pep.config.RemotePdpConfigValidator.ERROR_TIMEOUT_INVALID;
import static io.sapl.mqtt.pep.config.RemotePdpConfigValidator.ERROR_TRUST_CERTIFICATE_PLAINTEXT_HOST;
import static io.sapl.mqtt.pep.config.RemotePdpConfigValidator.ERROR_TRUST_CERTIFICATE_WITH_IGNORE;
import static io.sapl.mqtt.pep.config.RemotePdpConfigValidator.ERROR_TYPE_INVALID;
import static io.sapl.mqtt.pep.config.SaplMqttExtensionConfig.REMOTE_PDP_FORMAT_BINARY;
import static io.sapl.mqtt.pep.config.SaplMqttExtensionConfig.REMOTE_PDP_FORMAT_PROTOBUF;
import static io.sapl.mqtt.pep.config.SaplMqttExtensionConfig.REMOTE_PDP_TYPE_RSOCKET;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import lombok.val;

@DisplayName("Remote PDP settings of the extension")
class RemotePdpConfigValidatorTests {

    private static final String HTTPS_HOST        = "https://pdp.example.org:8443";
    private static final String TRUST_CERTIFICATE = "/etc/sapl/node.pem";

    private static SaplMqttExtensionConfig httpsWithBearerToken(Consumer<SaplMqttExtensionConfig> change) {
        val config = new SaplMqttExtensionConfig();
        config.setPdpImplementation(SaplMqttExtensionConfig.PDP_IMPLEMENTATION_REMOTE);
        config.setRemotePdpHost(HTTPS_HOST);
        config.setRemotePdpBearerToken("token");
        change.accept(config);
        return config;
    }

    private static Consumer<SaplMqttExtensionConfig> rsocket(Consumer<SaplMqttExtensionConfig> change) {
        return config -> {
            config.setRemotePdpType(REMOTE_PDP_TYPE_RSOCKET);
            config.setRemotePdpHost("pdp.example.org");
            config.setRemotePdpTls(true);
            change.accept(config);
        };
    }

    static Stream<Arguments> validSettings() {
        return Stream.of(arguments("https with a bearer token", (Consumer<SaplMqttExtensionConfig>) config -> {}),
                arguments("https with key and secret", (Consumer<SaplMqttExtensionConfig>) config -> {
                    config.setRemotePdpBearerToken("");
                    config.setRemotePdpKey("key");
                    config.setRemotePdpSecret("secret");
                }),
                arguments("https trusting a certificate file",
                        (Consumer<SaplMqttExtensionConfig>) config -> config
                                .setRemotePdpTrustCertificate(TRUST_CERTIFICATE)),
                arguments("plain http with the explicit opt-in", (Consumer<SaplMqttExtensionConfig>) config -> {
                    config.setRemotePdpHost("http://localhost:8080");
                    config.setRemotePdpAllowInsecureTransport(true);
                }), arguments("back-off and timeout", (Consumer<SaplMqttExtensionConfig>) config -> {
                    config.setRemotePdpFirstBackOffMillis(100);
                    config.setRemotePdpMaxBackOffMillis(100);
                    config.setRemotePdpTimeoutMillis(1);
                }), arguments("rsocket with TLS", rsocket(config -> {})),
                arguments("rsocket trusting a certificate file", rsocket(config -> {
                    config.setRemotePdpTls(false);
                    config.setRemotePdpTrustCertificate(TRUST_CERTIFICATE);
                })), arguments("rsocket ignoring certificates", rsocket(config -> {
                    config.setRemotePdpTls(false);
                    config.setRemotePdpIgnoreCertificates(true);
                })), arguments("rsocket over a unix domain socket", rsocket(config -> {
                    config.setRemotePdpTls(false);
                    config.setRemotePdpHost("");
                    config.setRemotePdpPort(0);
                    config.setRemotePdpSocketPath("/run/sapl/pdp.sock");
                })),
                arguments("rsocket in the binary format",
                        rsocket(config -> config.setRemotePdpFormat(REMOTE_PDP_FORMAT_BINARY))),
                arguments("rsocket in protobuf",
                        rsocket(config -> config.setRemotePdpFormat(REMOTE_PDP_FORMAT_PROTOBUF))),
                arguments("rsocket with several connections", rsocket(config -> config.setRemotePdpConnections(4))));
    }

    @MethodSource("validSettings")
    @ParameterizedTest(name = "{0}")
    @DisplayName("Valid settings of the starter are valid here, too")
    void whenSettingsAreValidThenNoReasonIsGiven(String description, Consumer<SaplMqttExtensionConfig> change) {
        assertThat(RemotePdpConfigValidator.validate(httpsWithBearerToken(change))).isEmpty();
    }

    static Stream<Arguments> invalidSettings() {
        return Stream.of(
                arguments("an unknown type",
                        (Consumer<SaplMqttExtensionConfig>) config -> config.setRemotePdpType("mqtt"),
                        ERROR_TYPE_INVALID.formatted("mqtt")),
                arguments("no http host", (Consumer<SaplMqttExtensionConfig>) config -> config.setRemotePdpHost(""),
                        ERROR_HOST_REQUIRED_HTTP),
                arguments("an http host that is no URL",
                        (Consumer<SaplMqttExtensionConfig>) config -> config
                                .setRemotePdpHost("https:local-host:ab8080"),
                        ERROR_HOST_INVALID.formatted("https:local-host:ab8080")),
                arguments("an http host with another scheme",
                        (Consumer<SaplMqttExtensionConfig>) config -> config.setRemotePdpHost("ftp://pdp.example.org"),
                        ERROR_HOST_INVALID.formatted("ftp://pdp.example.org")),
                arguments("no authentication",
                        (Consumer<SaplMqttExtensionConfig>) config -> config.setRemotePdpBearerToken(""),
                        ERROR_AUTHENTICATION_REQUIRED),
                arguments("two authentications", (Consumer<SaplMqttExtensionConfig>) config -> {
                    config.setRemotePdpKey("key");
                    config.setRemotePdpSecret("secret");
                }, ERROR_AUTHENTICATION_REQUIRED),
                arguments("a key without a secret", (Consumer<SaplMqttExtensionConfig>) config -> {
                    config.setRemotePdpBearerToken("");
                    config.setRemotePdpKey("key");
                }, ERROR_SECRET_EMPTY),
                arguments("credentials over plain http",
                        (Consumer<SaplMqttExtensionConfig>) config -> config
                                .setRemotePdpHost("http://pdp.example.org:8080"),
                        ERROR_INSECURE_CREDENTIAL_TRANSPORT),
                arguments("a trusted certificate while certificates are ignored",
                        (Consumer<SaplMqttExtensionConfig>) config -> {
                            config.setRemotePdpTrustCertificate(TRUST_CERTIFICATE);
                            config.setRemotePdpIgnoreCertificates(true);
                        }, ERROR_TRUST_CERTIFICATE_WITH_IGNORE),
                arguments("a trusted certificate for plain http", (Consumer<SaplMqttExtensionConfig>) config -> {
                    config.setRemotePdpHost("http://pdp.example.org:8080");
                    config.setRemotePdpAllowInsecureTransport(true);
                    config.setRemotePdpTrustCertificate(TRUST_CERTIFICATE);
                }, ERROR_TRUST_CERTIFICATE_PLAINTEXT_HOST),
                arguments("only the first back-off",
                        (Consumer<SaplMqttExtensionConfig>) config -> config.setRemotePdpFirstBackOffMillis(100),
                        ERROR_BACK_OFF_INCOMPLETE),
                arguments("a first back-off below 1", (Consumer<SaplMqttExtensionConfig>) config -> {
                    config.setRemotePdpFirstBackOffMillis(0);
                    config.setRemotePdpMaxBackOffMillis(100);
                }, ERROR_BACK_OFF_INVALID),
                arguments("a max back-off below the first", (Consumer<SaplMqttExtensionConfig>) config -> {
                    config.setRemotePdpFirstBackOffMillis(200);
                    config.setRemotePdpMaxBackOffMillis(100);
                }, ERROR_BACK_OFF_INVALID),
                arguments("a timeout below 1",
                        (Consumer<SaplMqttExtensionConfig>) config -> config.setRemotePdpTimeoutMillis(0),
                        ERROR_TIMEOUT_INVALID),
                arguments("a keep-alive below 1",
                        (Consumer<SaplMqttExtensionConfig>) config -> config.setRemotePdpKeepAliveMillis(0),
                        ERROR_KEEP_ALIVE_INVALID),
                arguments("no rsocket host", rsocket(config -> config.setRemotePdpHost("")),
                        ERROR_HOST_REQUIRED_RSOCKET),
                arguments("rsocket port 0", rsocket(config -> config.setRemotePdpPort(0)),
                        ERROR_PORT_INVALID.formatted(0)),
                arguments("rsocket port 65536", rsocket(config -> config.setRemotePdpPort(65536)),
                        ERROR_PORT_INVALID.formatted(65536)),
                arguments("no rsocket connection", rsocket(config -> config.setRemotePdpConnections(0)),
                        ERROR_CONNECTIONS_INVALID),
                arguments("an unknown rsocket format", rsocket(config -> config.setRemotePdpFormat("json")),
                        ERROR_FORMAT_INVALID.formatted("json")),
                arguments("credentials over plain rsocket", rsocket(config -> config.setRemotePdpTls(false)),
                        ERROR_INSECURE_CREDENTIAL_TRANSPORT));
    }

    @MethodSource("invalidSettings")
    @ParameterizedTest(name = "{0}")
    @DisplayName("Settings the starter refuses are refused with the reason")
    void whenSettingIsInvalidThenTheReasonIsGiven(String description, Consumer<SaplMqttExtensionConfig> change,
            String reason) {
        assertThat(RemotePdpConfigValidator.validate(httpsWithBearerToken(change))).containsExactly(reason);
    }

    @Test
    @DisplayName("Every invalid setting is reported, not only the first")
    void whenSeveralSettingsAreInvalidThenAllReasonsAreGiven() {
        val config = httpsWithBearerToken(c -> {
            c.setRemotePdpHost("");
            c.setRemotePdpTimeoutMillis(0);
        });

        assertThat(RemotePdpConfigValidator.validate(config)).containsExactlyInAnyOrder(ERROR_HOST_REQUIRED_HTTP,
                ERROR_TIMEOUT_INVALID);
    }

    @Test
    @DisplayName("The configuration written to the log carries no credentials")
    void whenConfigIsPrintedThenCredentialsAreLeftOut() {
        val config = httpsWithBearerToken(c -> {
            c.setRemotePdpBearerToken("bearer-value");
            c.setRemotePdpKey("key-value");
            c.setRemotePdpSecret("secret-value");
        });

        assertThat(config.toString()).contains(HTTPS_HOST).doesNotContain("bearer-value", "key-value", "secret-value");
    }
}
