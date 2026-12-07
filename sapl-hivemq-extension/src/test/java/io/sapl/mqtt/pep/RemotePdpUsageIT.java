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

import static io.sapl.mqtt.pep.MqttTestUtil.POLICIES_PATH;
import static io.sapl.mqtt.pep.MqttTestUtil.PUBLISH_MESSAGE_PAYLOAD;
import static io.sapl.mqtt.pep.MqttTestUtil.buildAndStartBroker;
import static io.sapl.mqtt.pep.MqttTestUtil.buildAndStartMqttClient;
import static io.sapl.mqtt.pep.MqttTestUtil.buildMqttPublishMessage;
import static io.sapl.mqtt.pep.MqttTestUtil.buildMqttSubscribeMessage;
import static io.sapl.mqtt.pep.MqttTestUtil.stopBroker;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.ImagePullPolicy;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

import com.hivemq.client.mqtt.MqttGlobalPublishFilter;
import com.hivemq.client.mqtt.mqtt5.Mqtt5BlockingClient;
import com.hivemq.client.mqtt.mqtt5.exceptions.Mqtt5ConnAckException;
import com.hivemq.client.mqtt.mqtt5.message.connect.connack.Mqtt5ConnAckReasonCode;
import com.hivemq.embedded.EmbeddedHiveMQ;

import io.sapl.api.test.tls.TestTlsMaterial;
import lombok.val;

@Timeout(value = 3, unit = TimeUnit.MINUTES)
@DisplayName("Extension with a remote PDP on a SAPL node")
class RemotePdpUsageIT {

    private static final int             HTTP_PORT       = 8080;
    private static final int             RSOCKET_PORT    = 7000;
    private static final String          SAPL_NODE_IMAGE = System.getProperty("sapl.node.image",
            "ghcr.io/heutelbeck/sapl-node:5.0.0-SNAPSHOT");
    private static final ImagePullPolicy NEVER_PULL      = imageName -> false;
    private static final Duration        STARTUP         = Duration.ofMinutes(2);
    private static final String          STARTUP_LOG     = ".*SAPL Node ready.*\\n";
    private static final Duration        DECISION_WAIT   = Duration.ofSeconds(30);

    private static final String API_KEY         = "sapl_7A7ByyQd6U_5nTv3KXXLPiZ8JzHQywF9gww2v0iuA3j";
    private static final String API_KEY_ENCODED = "$argon2id$v=19$m=16384,t=2,p=1$FttHTp38SkUUzUA4cA5Epg$QjzIAdvmNGP0auVlkCDpjrgr2LHeM5ul0BYLr7QKwBM";

    private static final String NODE_KEY_STORE = "/pdp/tls/keystore.p12";
    private static final String PUBLISHER      = "MQTT_CLIENT_PUBLISH";
    private static final String SUBSCRIBER     = "MQTT_CLIENT_SUBSCRIBE";
    private static final String TOPIC          = "topic";

    @TempDir
    static Path nodeTlsDirectory;
    @TempDir
    static Path otherTlsDirectory;

    private static TestTlsMaterial nodeTls;
    private static TestTlsMaterial otherTls;

    @TempDir
    Path dataFolder;
    @TempDir
    Path configFolder;
    @TempDir
    Path extensionFolder;
    @TempDir
    Path extensionConfigFolder;

    private GenericContainer<?> node;
    private EmbeddedHiveMQ      broker;
    private Mqtt5BlockingClient subscribeClient;
    private Mqtt5BlockingClient publishClient;

    @BeforeAll
    static void createTlsMaterial() {
        nodeTls  = TestTlsMaterial.generate(nodeTlsDirectory);
        otherTls = TestTlsMaterial.generate(otherTlsDirectory);
    }

    @AfterEach
    void stopEverything() {
        disconnect(publishClient);
        disconnect(subscribeClient);
        stopBroker(broker);
        if (node != null) {
            node.close();
        }
    }

    @Test
    @DisplayName("Over HTTPS with a bearer token and a trusted certificate, permitted publish and subscribe work")
    void whenHttpsWithBearerTokenAndTrustedCertificateThenPermittedPublishIsReceived() throws IOException {
        startNode();
        startBrokerWith(httpsSettings(nodeTls));

        assertPermittedPublishIsReceived();
    }

    @Test
    @DisplayName("Over RSocket with TLS and a trusted certificate, permitted publish and subscribe work")
    void whenRSocketWithTlsAndTrustedCertificateThenPermittedPublishIsReceived() throws IOException {
        startNode();
        startBrokerWith("""
                <remote-pdp-type>rsocket</remote-pdp-type>
                <remote-pdp-host>%s</remote-pdp-host>
                <remote-pdp-port>%d</remote-pdp-port>
                <remote-pdp-tls>true</remote-pdp-tls>
                <remote-pdp-trust-certificate>%s</remote-pdp-trust-certificate>
                <remote-pdp-bearer-token>%s</remote-pdp-bearer-token>
                """.formatted(node.getHost(), node.getMappedPort(RSOCKET_PORT), nodeTls.certificateFile(), API_KEY));

        assertPermittedPublishIsReceived();
    }

    @Test
    @DisplayName("Losing the PDP disconnects the clients")
    void whenPdpIsLostThenClientsAreDisconnected() throws IOException {
        startNode();
        startBrokerWith(httpsSettings(nodeTls));
        connectClients();
        subscribeClient.subscribe(buildMqttSubscribeMessage(TOPIC));
        publishClient.publish(buildMqttPublishMessage(TOPIC, 1, true));

        node.stop();

        await().atMost(DECISION_WAIT)
                .untilAsserted(() -> assertThat(
                        Stream.of(subscribeClient, publishClient).map(client -> client.getState().isConnected()))
                        .containsOnly(false));
    }

    @Test
    @DisplayName("A node whose certificate is not trusted gives no access")
    void whenNodeCertificateIsNotTrustedThenClientCannotConnect() throws IOException {
        startNode();
        startBrokerWith(httpsSettings(otherTls));

        assertConnectionIsNotAuthorized();
    }

    @Test
    @DisplayName("An invalid configuration makes the broker refuse every client")
    void whenConfigurationIsInvalidThenClientCannotConnect() throws IOException {
        startBrokerWith("""
                <remote-pdp-host>http://localhost:%d</remote-pdp-host>
                <remote-pdp-bearer-token>%s</remote-pdp-bearer-token>
                """.formatted(HTTP_PORT, API_KEY));

        assertConnectionIsNotAuthorized();
    }

    private static void assertConnectionIsNotAuthorized() {
        assertThatThrownBy(() -> buildAndStartMqttClient(SUBSCRIBER)).isInstanceOfSatisfying(
                Mqtt5ConnAckException.class, refusal -> assertThat(refusal.getMqttMessage().getReasonCode())
                        .isEqualTo(Mqtt5ConnAckReasonCode.NOT_AUTHORIZED));
    }

    private void startNode() {
        node = new GenericContainer<>(DockerImageName.parse(SAPL_NODE_IMAGE)).withImagePullPolicy(NEVER_PULL)
                .withExposedPorts(HTTP_PORT, RSOCKET_PORT).withEnv("SERVER_ADDRESS", "0.0.0.0")
                .withEnv("SERVER_PORT", String.valueOf(HTTP_PORT))
                .withEnv("IO_SAPL_PDP_EMBEDDED_PDPCONFIGTYPE", "DIRECTORY")
                .withEnv("IO_SAPL_PDP_EMBEDDED_POLICIESPATH", "/pdp/data")
                .withCopyFileToContainer(MountableFile.forHostPath(POLICIES_PATH), "/pdp/data")
                .withEnv("IO_SAPL_NODE_RSOCKET_ENABLED", "true")
                .withEnv("IO_SAPL_NODE_RSOCKET_PORT", String.valueOf(RSOCKET_PORT))
                .withEnv("IO_SAPL_NODE_ALLOWNOAUTH", "false").withEnv("IO_SAPL_NODE_ALLOWAPIKEYAUTH", "true")
                .withEnv("IO_SAPL_NODE_USERS_0_ID", "test-apikey-client")
                .withEnv("IO_SAPL_NODE_USERS_0_PDPID", "default").withEnv("IO_SAPL_NODE_USERS_0_APIKEYID", "7A7ByyQd6U")
                .withEnv("IO_SAPL_NODE_USERS_0_APIKEY", API_KEY_ENCODED)
                .withCopyFileToContainer(MountableFile.forHostPath(nodeTls.keyStoreFile()), NODE_KEY_STORE)
                .withEnv("SPRING_SSL_BUNDLE_JKS_SAPLBUNDLE_KEY_ALIAS", TestTlsMaterial.ALIAS)
                .withEnv("SPRING_SSL_BUNDLE_JKS_SAPLBUNDLE_KEY_PASSWORD", TestTlsMaterial.PASSWORD)
                .withEnv("SPRING_SSL_BUNDLE_JKS_SAPLBUNDLE_KEYSTORE_LOCATION", "file:" + NODE_KEY_STORE)
                .withEnv("SPRING_SSL_BUNDLE_JKS_SAPLBUNDLE_KEYSTORE_PASSWORD", TestTlsMaterial.PASSWORD)
                .withEnv("SPRING_SSL_BUNDLE_JKS_SAPLBUNDLE_KEYSTORE_TYPE", "PKCS12")
                .withEnv("SERVER_SSL_ENABLED", "true").withEnv("SERVER_SSL_BUNDLE", "saplbundle")
                .withEnv("IO_SAPL_NODE_RSOCKET_SSL_BUNDLE", "saplbundle")
                .waitingFor(Wait.forLogMessage(STARTUP_LOG, 1).withStartupTimeout(STARTUP));
        node.start();
    }

    private String httpsSettings(TestTlsMaterial trusted) {
        return """
                <remote-pdp-host>https://%s:%d</remote-pdp-host>
                <remote-pdp-trust-certificate>%s</remote-pdp-trust-certificate>
                <remote-pdp-bearer-token>%s</remote-pdp-bearer-token>
                """.formatted(node.getHost(), node.getMappedPort(HTTP_PORT), trusted.certificateFile(), API_KEY);
    }

    private void startBrokerWith(String remotePdpSettings) throws IOException {
        Files.writeString(extensionConfigFolder.resolve("sapl-extension-config.xml"), """
                <?xml version="1.0" encoding="UTF-8"?>
                <sapl-extension-config>
                <pdp-implementation>remote</pdp-implementation>
                %s</sapl-extension-config>
                """.formatted(remotePdpSettings));
        broker = buildAndStartBroker(configFolder, dataFolder, extensionFolder,
                new HivemqPepExtensionMain(extensionConfigFolder.toString()));
    }

    private void connectClients() {
        subscribeClient = buildAndStartMqttClient(SUBSCRIBER);
        publishClient   = buildAndStartMqttClient(PUBLISHER);
    }

    private void assertPermittedPublishIsReceived() {
        connectClients();
        try (val publishes = subscribeClient.publishes(MqttGlobalPublishFilter.ALL)) {
            subscribeClient.subscribe(buildMqttSubscribeMessage(TOPIC));
            publishClient.publish(buildMqttPublishMessage(TOPIC, false));

            assertThat(publishes.receive(DECISION_WAIT.toSeconds(), TimeUnit.SECONDS)).hasValueSatisfying(
                    publish -> assertThat(new String(publish.getPayloadAsBytes(), StandardCharsets.UTF_8))
                            .isEqualTo(PUBLISH_MESSAGE_PAYLOAD));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static void disconnect(Mqtt5BlockingClient client) {
        if (client != null && client.getState().isConnected()) {
            client.disconnect();
        }
    }
}
