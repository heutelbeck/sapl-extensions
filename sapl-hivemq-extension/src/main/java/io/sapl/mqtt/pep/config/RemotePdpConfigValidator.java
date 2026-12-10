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

import static io.sapl.mqtt.pep.config.SaplMqttExtensionConfig.REMOTE_PDP_FORMAT_AUTO;
import static io.sapl.mqtt.pep.config.SaplMqttExtensionConfig.REMOTE_PDP_FORMAT_BINARY;
import static io.sapl.mqtt.pep.config.SaplMqttExtensionConfig.REMOTE_PDP_FORMAT_PROTOBUF;
import static io.sapl.mqtt.pep.config.SaplMqttExtensionConfig.REMOTE_PDP_TYPE_HTTP;
import static io.sapl.mqtt.pep.config.SaplMqttExtensionConfig.REMOTE_PDP_TYPE_RSOCKET;
import static org.apache.commons.validator.routines.UrlValidator.ALLOW_LOCAL_URLS;

import java.util.ArrayList;
import java.util.List;

import org.apache.commons.validator.routines.UrlValidator;

import lombok.experimental.UtilityClass;
import lombok.val;

/**
 * Checks the settings of a remote PDP with the rules the SAPL Spring Boot
 * starter applies to io.sapl.pdp.remote.
 */
@UtilityClass
class RemotePdpConfigValidator {

    static final String ERROR_AUTHENTICATION_REQUIRED          = "The remote PDP needs exactly one authentication: remote-pdp-bearer-token, or remote-pdp-key with remote-pdp-secret.";
    static final String ERROR_BACK_OFF_INCOMPLETE              = "The remote-pdp-first-back-off-millis and the remote-pdp-max-back-off-millis must be set together.";
    static final String ERROR_BACK_OFF_INVALID                 = "The remote-pdp-first-back-off-millis must be at least 1, and the remote-pdp-max-back-off-millis must be at least the first back-off.";
    static final String ERROR_CONNECTIONS_INVALID              = "The remote-pdp-connections must be at least 1 for the rsocket type.";
    static final String ERROR_FORMAT_INVALID                   = "The remote-pdp-format '%s' is invalid. Valid values are auto, binary and protobuf.";
    static final String ERROR_HOST_INVALID                     = "The remote-pdp-host '%s' is no valid http or https URL.";
    static final String ERROR_HOST_REQUIRED_HTTP               = "The remote-pdp-host with the URL of the PDP is required for the http type.";
    static final String ERROR_HOST_REQUIRED_RSOCKET            = "The remote-pdp-host is required for the rsocket type unless remote-pdp-socket-path is set.";
    static final String ERROR_INSECURE_CREDENTIAL_TRANSPORT    = "Refusing to send remote PDP credentials over an unencrypted channel. Use https or remote-pdp-tls, or set remote-pdp-allow-insecure-transport to permit this for local development only.";
    static final String ERROR_KEEP_ALIVE_INVALID               = "The remote-pdp-keep-alive-millis and the remote-pdp-max-life-time-millis must be at least 1.";
    static final String ERROR_PORT_INVALID                     = "The remote-pdp-port %d is invalid. It must be between 1 and 65535 for the rsocket type.";
    static final String ERROR_SECRET_EMPTY                     = "The remote-pdp-secret must not be empty when remote-pdp-key is set.";
    static final String ERROR_TIMEOUT_INVALID                  = "The remote-pdp-timeout-millis must be at least 1.";
    static final String ERROR_TRUST_CERTIFICATE_PLAINTEXT_HOST = "The remote-pdp-trust-certificate needs an https host for the http type.";
    static final String ERROR_TRUST_CERTIFICATE_WITH_IGNORE    = "The remote-pdp-trust-certificate cannot be combined with remote-pdp-ignore-certificates.";
    static final String ERROR_TYPE_INVALID                     = "The remote-pdp-type '%s' is invalid. Valid values are http and rsocket.";

    private static final String       HTTPS_SCHEME       = "https://";
    private static final int          MAX_PORT           = 65535;
    private static final UrlValidator HTTP_URL_VALIDATOR = new UrlValidator(new String[] { "http", "https" },
            ALLOW_LOCAL_URLS);

    /**
     * Checks the remote PDP settings of a configuration.
     *
     * @param config the configuration to check
     * @return the reasons the settings are invalid, empty if they are valid
     */
    static List<String> validate(SaplMqttExtensionConfig config) {
        val reasons         = new ArrayList<String>();
        val endpointReasons = endpointReasons(config);
        reasons.addAll(endpointReasons);
        validateAuthentication(config, reasons);
        // The channel of an invalid endpoint is unknown. Its reason alone is given.
        if (endpointReasons.isEmpty()) {
            validateCredentialTransport(config, reasons);
        }
        validateTrustCertificate(config, reasons);
        validateTiming(config, reasons);
        return List.copyOf(reasons);
    }

    private static List<String> endpointReasons(SaplMqttExtensionConfig config) {
        val reasons = new ArrayList<String>();
        val type    = config.getRemotePdpType();
        if (REMOTE_PDP_TYPE_HTTP.equals(type)) {
            validateHttpHost(config.getRemotePdpHost(), reasons);
        } else if (REMOTE_PDP_TYPE_RSOCKET.equals(type)) {
            validateRSocketEndpoint(config, reasons);
        } else {
            reasons.add(ERROR_TYPE_INVALID.formatted(type));
        }
        return reasons;
    }

    private static void validateHttpHost(String host, List<String> reasons) {
        if (host.isEmpty()) {
            reasons.add(ERROR_HOST_REQUIRED_HTTP);
        } else if (!HTTP_URL_VALIDATOR.isValid(host)) {
            reasons.add(ERROR_HOST_INVALID.formatted(host));
        }
    }

    private static void validateRSocketEndpoint(SaplMqttExtensionConfig config, List<String> reasons) {
        if (config.getRemotePdpSocketPath().isEmpty()) {
            if (config.getRemotePdpHost().isEmpty()) {
                reasons.add(ERROR_HOST_REQUIRED_RSOCKET);
            }
            val port = config.getRemotePdpPort();
            if (port < 1 || port > MAX_PORT) {
                reasons.add(ERROR_PORT_INVALID.formatted(port));
            }
        }
        if (config.getRemotePdpConnections() < 1) {
            reasons.add(ERROR_CONNECTIONS_INVALID);
        }
        val format = config.getRemotePdpFormat();
        if (!REMOTE_PDP_FORMAT_AUTO.equals(format) && !REMOTE_PDP_FORMAT_BINARY.equals(format)
                && !REMOTE_PDP_FORMAT_PROTOBUF.equals(format)) {
            reasons.add(ERROR_FORMAT_INVALID.formatted(format));
        }
    }

    private static void validateAuthentication(SaplMqttExtensionConfig config, List<String> reasons) {
        val hasKey         = !config.getRemotePdpKey().isEmpty();
        val hasBearerToken = !config.getRemotePdpBearerToken().isEmpty();
        if (hasKey == hasBearerToken) {
            reasons.add(ERROR_AUTHENTICATION_REQUIRED);
        } else if (hasKey && config.getRemotePdpSecret().isEmpty()) {
            reasons.add(ERROR_SECRET_EMPTY);
        }
    }

    private static void validateCredentialTransport(SaplMqttExtensionConfig config, List<String> reasons) {
        val hasCredentials = !config.getRemotePdpKey().isEmpty() || !config.getRemotePdpBearerToken().isEmpty();
        if (hasCredentials && !isChannelEncrypted(config) && !config.isRemotePdpAllowInsecureTransport()) {
            reasons.add(ERROR_INSECURE_CREDENTIAL_TRANSPORT);
        }
    }

    private static boolean isChannelEncrypted(SaplMqttExtensionConfig config) {
        if (REMOTE_PDP_TYPE_HTTP.equals(config.getRemotePdpType())) {
            return isHttpsHost(config);
        }
        // A unix domain socket is local IPC with no network hop, so it counts as a
        // secure channel.
        return config.isRemotePdpTls() || config.isRemotePdpIgnoreCertificates()
                || !config.getRemotePdpTrustCertificate().isEmpty() || !config.getRemotePdpSocketPath().isEmpty();
    }

    private static void validateTrustCertificate(SaplMqttExtensionConfig config, List<String> reasons) {
        if (config.getRemotePdpTrustCertificate().isEmpty()) {
            return;
        }
        if (config.isRemotePdpIgnoreCertificates()) {
            reasons.add(ERROR_TRUST_CERTIFICATE_WITH_IGNORE);
        }
        if (REMOTE_PDP_TYPE_HTTP.equals(config.getRemotePdpType()) && !isHttpsHost(config)) {
            reasons.add(ERROR_TRUST_CERTIFICATE_PLAINTEXT_HOST);
        }
    }

    private static void validateTiming(SaplMqttExtensionConfig config, List<String> reasons) {
        val firstBackOff = config.getRemotePdpFirstBackOffMillis();
        val maxBackOff   = config.getRemotePdpMaxBackOffMillis();
        if ((firstBackOff == null) != (maxBackOff == null)) {
            reasons.add(ERROR_BACK_OFF_INCOMPLETE);
        } else if (firstBackOff != null && maxBackOff != null && (firstBackOff < 1 || maxBackOff < firstBackOff)) {
            reasons.add(ERROR_BACK_OFF_INVALID);
        }
        val timeout = config.getRemotePdpTimeoutMillis();
        if (timeout != null && timeout < 1) {
            reasons.add(ERROR_TIMEOUT_INVALID);
        }
        if (config.getRemotePdpKeepAliveMillis() < 1 || config.getRemotePdpMaxLifeTimeMillis() < 1) {
            reasons.add(ERROR_KEEP_ALIVE_INVALID);
        }
    }

    private static boolean isHttpsHost(SaplMqttExtensionConfig config) {
        return config.getRemotePdpHost().regionMatches(true, 0, HTTPS_SCHEME, 0, HTTPS_SCHEME.length());
    }
}
