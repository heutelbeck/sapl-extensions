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

import static io.sapl.mqtt.pep.config.SaplMqttExtensionConfig.REMOTE_PDP_FORMAT_BINARY;
import static io.sapl.mqtt.pep.config.SaplMqttExtensionConfig.REMOTE_PDP_FORMAT_PROTOBUF;
import static io.sapl.mqtt.pep.config.SaplMqttExtensionConfig.REMOTE_PDP_TYPE_RSOCKET;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.ParseException;
import java.time.Duration;

import javax.net.ssl.SSLException;

import com.nimbusds.jose.jwk.OctetKeyPair;

import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import io.sapl.mqtt.pep.config.SaplMqttExtensionConfig;
import io.sapl.pdp.remote.RSocketRemotePolicyDecisionPoint;
import io.sapl.pdp.remote.RemoteHttpReactivePolicyDecisionPoint.RemoteHttpPolicyDecisionPointBuilder;
import io.sapl.pdp.remote.RemotePolicyDecisionPoint;
import io.sapl.reactive.api.pdp.ReactivePolicyDecisionPoint;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import lombok.val;

/**
 * Builds the client of a remote PDP from validated settings, the way the SAPL
 * Spring Boot starter builds it from io.sapl.pdp.remote.
 */
@Slf4j
@UtilityClass
class RemotePdpFactory {

    static final String ERROR_SEAL_TO_UNREADABLE           = "The key file %s in remote-pdp-seal-to cannot be read: %s";
    static final String ERROR_TRUST_CERTIFICATE_UNREADABLE = "The certificate file %s in remote-pdp-trust-certificate cannot be read: %s";

    static final String WARN_INSECURE_CREDENTIAL_TRANSPORT = "Sending remote PDP credentials over an unencrypted channel because remote-pdp-allow-insecure-transport is set. A network attacker on this hop can capture the credential and observe or forge authorization decisions. Do not use in production.";

    /**
     * Builds the client of the remote PDP.
     *
     * @param config settings that passed the validation of the configuration
     * @return the client of the remote PDP
     * @throws IllegalStateException if the trusted certificate or the sealing key
     * cannot be read
     */
    static ReactivePolicyDecisionPoint build(SaplMqttExtensionConfig config) {
        try {
            if (REMOTE_PDP_TYPE_RSOCKET.equals(config.getRemotePdpType())) {
                return buildRSocketPdp(config);
            }
            return buildHttpPdp(config);
        } catch (SSLException e) {
            throw new IllegalStateException(
                    ERROR_TRUST_CERTIFICATE_UNREADABLE.formatted(config.getRemotePdpTrustCertificate(), e.getMessage()),
                    e);
        }
    }

    private static ReactivePolicyDecisionPoint buildHttpPdp(SaplMqttExtensionConfig config) throws SSLException {
        log.info("Binding to http remote PDP server: {}", config.getRemotePdpHost());
        val builder = RemotePolicyDecisionPoint.builder().http().baseUrl(config.getRemotePdpHost());
        applyHttpAuthentication(builder, config);
        if (config.isRemotePdpIgnoreCertificates()) {
            builder.withUnsecureSSL();
        } else if (!config.getRemotePdpTrustCertificate().isEmpty()) {
            builder.secure(trustedCertificateContext(config));
        }
        if (!isHttpsHost(config)) {
            log.warn(WARN_INSECURE_CREDENTIAL_TRANSPORT);
            builder.allowInsecureTransport();
        }
        if (!config.getRemotePdpSealTo().isEmpty()) {
            builder.sealSecretsWith(sealingKey(config));
        }
        val pdp = builder.build();
        if (config.getRemotePdpFirstBackOffMillis() != null && config.getRemotePdpMaxBackOffMillis() != null) {
            pdp.setFirstBackoffMillis(config.getRemotePdpFirstBackOffMillis());
            pdp.setMaxBackOffMillis(config.getRemotePdpMaxBackOffMillis());
        }
        if (config.getRemotePdpTimeoutMillis() != null) {
            pdp.setTimeoutMillis(config.getRemotePdpTimeoutMillis());
        }
        return pdp;
    }

    private static void applyHttpAuthentication(RemoteHttpPolicyDecisionPointBuilder builder,
            SaplMqttExtensionConfig config) {
        if (!config.getRemotePdpKey().isEmpty()) {
            log.info("Connecting with basic authentication");
            builder.basicAuth(config.getRemotePdpKey(), config.getRemotePdpSecret());
        } else {
            log.info("Connecting with bearer token authentication");
            builder.apiKey(config.getRemotePdpBearerToken());
        }
    }

    private static ReactivePolicyDecisionPoint buildRSocketPdp(SaplMqttExtensionConfig config) throws SSLException {
        val builder = RemotePolicyDecisionPoint.builder().rsocket();
        if (config.getRemotePdpSocketPath().isEmpty()) {
            log.info("Binding to rsocket remote PDP server: {}:{}", config.getRemotePdpHost(),
                    config.getRemotePdpPort());
            builder.host(config.getRemotePdpHost()).port(config.getRemotePdpPort());
        } else {
            log.info("Binding to rsocket remote PDP server via unix domain socket: {}",
                    config.getRemotePdpSocketPath());
            builder.socketPath(config.getRemotePdpSocketPath());
        }
        builder.keepAlive(Duration.ofMillis(config.getRemotePdpKeepAliveMillis()),
                Duration.ofMillis(config.getRemotePdpMaxLifeTimeMillis()));
        builder.connections(config.getRemotePdpConnections());
        if (config.getRemotePdpFirstBackOffMillis() != null && config.getRemotePdpMaxBackOffMillis() != null) {
            builder.backoff(Duration.ofMillis(config.getRemotePdpFirstBackOffMillis()),
                    Duration.ofMillis(config.getRemotePdpMaxBackOffMillis()));
        }
        if (config.getRemotePdpTimeoutMillis() != null) {
            builder.timeout(Duration.ofMillis(config.getRemotePdpTimeoutMillis()));
        }
        if (REMOTE_PDP_FORMAT_BINARY.equals(config.getRemotePdpFormat())) {
            builder.binaryFormat();
        } else if (REMOTE_PDP_FORMAT_PROTOBUF.equals(config.getRemotePdpFormat())) {
            builder.protobufFormat();
        }
        applyRSocketAuthentication(builder, config);
        val tlsConfigured = applyRSocketTls(builder, config);
        // A unix domain socket is local IPC with no network hop, so it counts as a
        // secure channel.
        if (!tlsConfigured) {
            if (config.getRemotePdpSocketPath().isEmpty()) {
                log.warn(WARN_INSECURE_CREDENTIAL_TRANSPORT);
            }
            builder.allowInsecureTransport();
        }
        if (!config.getRemotePdpSealTo().isEmpty()) {
            builder.sealSecretsWith(sealingKey(config));
        }
        return builder.build();
    }

    private static void applyRSocketAuthentication(RSocketRemotePolicyDecisionPoint.Builder builder,
            SaplMqttExtensionConfig config) {
        if (!config.getRemotePdpKey().isEmpty()) {
            log.info("Connecting with basic authentication");
            builder.basicAuth(config.getRemotePdpKey(), config.getRemotePdpSecret());
        } else {
            log.info("Connecting with bearer token authentication");
            builder.apiKey(config.getRemotePdpBearerToken());
        }
    }

    private static boolean applyRSocketTls(RSocketRemotePolicyDecisionPoint.Builder builder,
            SaplMqttExtensionConfig config) throws SSLException {
        if (config.isRemotePdpIgnoreCertificates()) {
            builder.withUnsecureSSL();
        } else if (!config.getRemotePdpTrustCertificate().isEmpty()) {
            builder.secure(trustedCertificateContext(config));
        } else if (config.isRemotePdpTls()) {
            builder.secure();
        } else {
            return false;
        }
        return true;
    }

    private static SslContext trustedCertificateContext(SaplMqttExtensionConfig config) throws SSLException {
        val certificateFile = config.getRemotePdpTrustCertificate();
        try {
            return SslContextBuilder.forClient().trustManager(new File(certificateFile)).build();
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(
                    ERROR_TRUST_CERTIFICATE_UNREADABLE.formatted(certificateFile, e.getMessage()), e);
        }
    }

    private static OctetKeyPair sealingKey(SaplMqttExtensionConfig config) {
        val keyFile = config.getRemotePdpSealTo();
        try {
            return OctetKeyPair.parse(Files.readString(Path.of(keyFile)));
        } catch (IOException | ParseException e) {
            throw new IllegalStateException(ERROR_SEAL_TO_UNREADABLE.formatted(keyFile, e.getMessage()), e);
        }
    }

    private static boolean isHttpsHost(SaplMqttExtensionConfig config) {
        return config.getRemotePdpHost().regionMatches(true, 0, "https://", 0, "https://".length());
    }
}
