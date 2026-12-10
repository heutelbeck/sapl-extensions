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

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;
import jakarta.xml.bind.annotation.XmlType;

import org.jspecify.annotations.Nullable;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

/**
 * Used to specify the sapl mqtt extension configuration file and to define the
 * default configuration values. The settings of a remote PDP follow the
 * properties io.sapl.pdp.remote of the SAPL Spring Boot starter.
 */
@Data
@NoArgsConstructor
@XmlType(propOrder = {})
@XmlAccessorType(XmlAccessType.NONE)
@XmlRootElement(name = SaplMqttExtensionConfig.ENVIRONMENT_ROOT_ELEMENT)
public class SaplMqttExtensionConfig {

    /**
     * Specifies the root tag for the sapl mqtt extension configuration file.
     */
    public static final String ENVIRONMENT_ROOT_ELEMENT = "sapl-extension-config";

    /**
     * The value of pdp-implementation that selects the embedded PDP.
     */
    public static final String PDP_IMPLEMENTATION_EMBEDDED = "embedded";

    /**
     * The value of pdp-implementation that selects a remote PDP.
     */
    public static final String PDP_IMPLEMENTATION_REMOTE = "remote";

    /**
     * The value of remote-pdp-type that connects to the remote PDP over HTTP.
     */
    public static final String REMOTE_PDP_TYPE_HTTP = "http";

    /**
     * The value of remote-pdp-type that connects to the remote PDP over RSocket.
     */
    public static final String REMOTE_PDP_TYPE_RSOCKET = "rsocket";

    /**
     * The value of remote-pdp-format that negotiates the format with the node.
     */
    public static final String REMOTE_PDP_FORMAT_AUTO = "auto";

    /**
     * The value of remote-pdp-format that sends the SAPL binary format.
     */
    public static final String REMOTE_PDP_FORMAT_BINARY = "binary";

    /**
     * The value of remote-pdp-format that sends protobuf.
     */
    public static final String REMOTE_PDP_FORMAT_PROTOBUF = "protobuf";

    private static final String ENVIRONMENT_CONNECTION_ENFORCEMENT_TIMEOUT_MILLIS                    = "connection-enforcement-timeout-millis";
    private static final String ENVIRONMENT_SUBSCRIPTION_ENFORCEMENT_TIMEOUT_MILLIS                  = "subscription-enforcement-timeout-millis";
    private static final String ENVIRONMENT_PUBLISH_ENFORCEMENT_TIMEOUT_MILLIS                       = "publish-enforcement-timeout-millis";
    private static final String ENVIRONMENT_AUTHZ_SUBSCRIPTION_TIMEOUT_MILLIS                        = "authz-subscription-timeout-millis";
    private static final String ENVIRONMENT_PDP_IMPLEMENTATION                                       = "pdp-implementation";
    private static final String ENVIRONMENT_EMBEDDED_PDP_POLICIES_PATH                               = "embedded-pdp-policies-path";
    private static final String ENVIRONMENT_IS_EMBEDDED_PDP_POLICIES_PATH_RELATIVE_TO_EXTENSION_HOME = "embedded-pdp-policies-path-is-relative-to-extension-home";
    private static final String ENVIRONMENT_REMOTE_PDP_ALLOW_INSECURE_TRANSPORT                      = "remote-pdp-allow-insecure-transport";
    private static final String ENVIRONMENT_REMOTE_PDP_BEARER_TOKEN                                  = "remote-pdp-bearer-token";
    private static final String ENVIRONMENT_REMOTE_PDP_CONNECTIONS                                   = "remote-pdp-connections";
    private static final String ENVIRONMENT_REMOTE_PDP_FIRST_BACK_OFF_MILLIS                         = "remote-pdp-first-back-off-millis";
    private static final String ENVIRONMENT_REMOTE_PDP_FORMAT                                        = "remote-pdp-format";
    private static final String ENVIRONMENT_REMOTE_PDP_HOST                                          = "remote-pdp-host";
    private static final String ENVIRONMENT_REMOTE_PDP_IGNORE_CERTIFICATES                           = "remote-pdp-ignore-certificates";
    private static final String ENVIRONMENT_REMOTE_PDP_KEEP_ALIVE_MILLIS                             = "remote-pdp-keep-alive-millis";
    private static final String ENVIRONMENT_REMOTE_PDP_KEY                                           = "remote-pdp-key";
    private static final String ENVIRONMENT_REMOTE_PDP_MAX_BACK_OFF_MILLIS                           = "remote-pdp-max-back-off-millis";
    private static final String ENVIRONMENT_REMOTE_PDP_MAX_LIFE_TIME_MILLIS                          = "remote-pdp-max-life-time-millis";
    private static final String ENVIRONMENT_REMOTE_PDP_PORT                                          = "remote-pdp-port";
    private static final String ENVIRONMENT_REMOTE_PDP_SEAL_TO                                       = "remote-pdp-seal-to";
    private static final String ENVIRONMENT_REMOTE_PDP_SECRET                                        = "remote-pdp-secret";
    private static final String ENVIRONMENT_REMOTE_PDP_SOCKET_PATH                                   = "remote-pdp-socket-path";
    private static final String ENVIRONMENT_REMOTE_PDP_TIMEOUT_MILLIS                                = "remote-pdp-timeout-millis";
    private static final String ENVIRONMENT_REMOTE_PDP_TLS                                           = "remote-pdp-tls";
    private static final String ENVIRONMENT_REMOTE_PDP_TRUST_CERTIFICATE                             = "remote-pdp-trust-certificate";
    private static final String ENVIRONMENT_REMOTE_PDP_TYPE                                          = "remote-pdp-type";

    static final String          DEFAULT_PDP_IMPLEMENTATION                                       = PDP_IMPLEMENTATION_EMBEDDED;
    static final String          DEFAULT_EMBEDDED_PDP_POLICIES_PATH                               = "policies";
    static final int             DEFAULT_CONNECTION_ENFORCEMENT_TIMEOUT_MILLIS                    = 5000;
    static final int             DEFAULT_SUBSCRIPTION_ENFORCEMENT_TIMEOUT_MILLIS                  = 5000;
    static final int             DEFAULT_PUBLISH_ENFORCEMENT_TIMEOUT_MILLIS                       = 5000;
    private static final int     DEFAULT_AUTHZ_SUBSCRIPTION_TIMEOUT_MILLIS                        = 100_000;
    private static final boolean DEFAULT_IS_EMBEDDED_PDP_POLICIES_PATH_RELATIVE_TO_EXTENSION_HOME = true;
    private static final int     DEFAULT_REMOTE_PDP_CONNECTIONS                                   = 1;
    private static final int     DEFAULT_REMOTE_PDP_KEEP_ALIVE_MILLIS                             = 20_000;
    private static final int     DEFAULT_REMOTE_PDP_MAX_LIFE_TIME_MILLIS                          = 90_000;
    private static final int     DEFAULT_REMOTE_PDP_PORT                                          = 7000;

    /**
     * This method is a copy constructor to replicate another
     * {@link SaplMqttExtensionConfig}.
     *
     * @param other the {@link SaplMqttExtensionConfig} to copy
     */
    public SaplMqttExtensionConfig(SaplMqttExtensionConfig other) {
        this.connectionEnforcementTimeoutMillis               = other.connectionEnforcementTimeoutMillis;
        this.subscriptionEnforcementTimeoutMillis             = other.subscriptionEnforcementTimeoutMillis;
        this.publishEnforcementTimeoutMillis                  = other.publishEnforcementTimeoutMillis;
        this.authzSubscriptionTimeoutMillis                   = other.authzSubscriptionTimeoutMillis;
        this.pdpImplementation                                = other.pdpImplementation;
        this.embeddedPdpPoliciesPath                          = other.embeddedPdpPoliciesPath;
        this.isEmbeddedPdpPoliciesPathRelativeToExtensionHome = other.isEmbeddedPdpPoliciesPathRelativeToExtensionHome;
        this.remotePdpAllowInsecureTransport                  = other.remotePdpAllowInsecureTransport;
        this.remotePdpBearerToken                             = other.remotePdpBearerToken;
        this.remotePdpConnections                             = other.remotePdpConnections;
        this.remotePdpFirstBackOffMillis                      = other.remotePdpFirstBackOffMillis;
        this.remotePdpFormat                                  = other.remotePdpFormat;
        this.remotePdpHost                                    = other.remotePdpHost;
        this.remotePdpIgnoreCertificates                      = other.remotePdpIgnoreCertificates;
        this.remotePdpKeepAliveMillis                         = other.remotePdpKeepAliveMillis;
        this.remotePdpKey                                     = other.remotePdpKey;
        this.remotePdpMaxBackOffMillis                        = other.remotePdpMaxBackOffMillis;
        this.remotePdpMaxLifeTimeMillis                       = other.remotePdpMaxLifeTimeMillis;
        this.remotePdpPort                                    = other.remotePdpPort;
        this.remotePdpSealTo                                  = other.remotePdpSealTo;
        this.remotePdpSecret                                  = other.remotePdpSecret;
        this.remotePdpSocketPath                              = other.remotePdpSocketPath;
        this.remotePdpTimeoutMillis                           = other.remotePdpTimeoutMillis;
        this.remotePdpTls                                     = other.remotePdpTls;
        this.remotePdpTrustCertificate                        = other.remotePdpTrustCertificate;
        this.remotePdpType                                    = other.remotePdpType;
    }

    @XmlElement(name = ENVIRONMENT_CONNECTION_ENFORCEMENT_TIMEOUT_MILLIS)
    private int connectionEnforcementTimeoutMillis = DEFAULT_CONNECTION_ENFORCEMENT_TIMEOUT_MILLIS;

    @XmlElement(name = ENVIRONMENT_SUBSCRIPTION_ENFORCEMENT_TIMEOUT_MILLIS)
    private int subscriptionEnforcementTimeoutMillis = DEFAULT_SUBSCRIPTION_ENFORCEMENT_TIMEOUT_MILLIS;

    @XmlElement(name = ENVIRONMENT_PUBLISH_ENFORCEMENT_TIMEOUT_MILLIS)
    private int publishEnforcementTimeoutMillis = DEFAULT_PUBLISH_ENFORCEMENT_TIMEOUT_MILLIS;

    @XmlElement(name = ENVIRONMENT_AUTHZ_SUBSCRIPTION_TIMEOUT_MILLIS)
    private int authzSubscriptionTimeoutMillis = DEFAULT_AUTHZ_SUBSCRIPTION_TIMEOUT_MILLIS;

    @XmlElement(name = ENVIRONMENT_PDP_IMPLEMENTATION)
    private String pdpImplementation = DEFAULT_PDP_IMPLEMENTATION;

    @XmlElement(name = ENVIRONMENT_EMBEDDED_PDP_POLICIES_PATH)
    private String embeddedPdpPoliciesPath = DEFAULT_EMBEDDED_PDP_POLICIES_PATH;

    @XmlElement(name = ENVIRONMENT_IS_EMBEDDED_PDP_POLICIES_PATH_RELATIVE_TO_EXTENSION_HOME)
    private boolean isEmbeddedPdpPoliciesPathRelativeToExtensionHome = DEFAULT_IS_EMBEDDED_PDP_POLICIES_PATH_RELATIVE_TO_EXTENSION_HOME;

    @XmlElement(name = ENVIRONMENT_REMOTE_PDP_ALLOW_INSECURE_TRANSPORT)
    private boolean remotePdpAllowInsecureTransport;

    @ToString.Exclude
    @XmlElement(name = ENVIRONMENT_REMOTE_PDP_BEARER_TOKEN)
    private String remotePdpBearerToken = "";

    @XmlElement(name = ENVIRONMENT_REMOTE_PDP_CONNECTIONS)
    private int remotePdpConnections = DEFAULT_REMOTE_PDP_CONNECTIONS;

    @XmlElement(name = ENVIRONMENT_REMOTE_PDP_FIRST_BACK_OFF_MILLIS)
    private @Nullable Integer remotePdpFirstBackOffMillis;

    @XmlElement(name = ENVIRONMENT_REMOTE_PDP_FORMAT)
    private String remotePdpFormat = REMOTE_PDP_FORMAT_AUTO;

    @XmlElement(name = ENVIRONMENT_REMOTE_PDP_HOST)
    private String remotePdpHost = "";

    @XmlElement(name = ENVIRONMENT_REMOTE_PDP_IGNORE_CERTIFICATES)
    private boolean remotePdpIgnoreCertificates;

    @XmlElement(name = ENVIRONMENT_REMOTE_PDP_KEEP_ALIVE_MILLIS)
    private int remotePdpKeepAliveMillis = DEFAULT_REMOTE_PDP_KEEP_ALIVE_MILLIS;

    @ToString.Exclude
    @XmlElement(name = ENVIRONMENT_REMOTE_PDP_KEY)
    private String remotePdpKey = "";

    @XmlElement(name = ENVIRONMENT_REMOTE_PDP_MAX_BACK_OFF_MILLIS)
    private @Nullable Integer remotePdpMaxBackOffMillis;

    @XmlElement(name = ENVIRONMENT_REMOTE_PDP_MAX_LIFE_TIME_MILLIS)
    private int remotePdpMaxLifeTimeMillis = DEFAULT_REMOTE_PDP_MAX_LIFE_TIME_MILLIS;

    @XmlElement(name = ENVIRONMENT_REMOTE_PDP_PORT)
    private int remotePdpPort = DEFAULT_REMOTE_PDP_PORT;

    @XmlElement(name = ENVIRONMENT_REMOTE_PDP_SEAL_TO)
    private String remotePdpSealTo = "";

    @ToString.Exclude
    @XmlElement(name = ENVIRONMENT_REMOTE_PDP_SECRET)
    private String remotePdpSecret = "";

    @XmlElement(name = ENVIRONMENT_REMOTE_PDP_SOCKET_PATH)
    private String remotePdpSocketPath = "";

    @XmlElement(name = ENVIRONMENT_REMOTE_PDP_TIMEOUT_MILLIS)
    private @Nullable Integer remotePdpTimeoutMillis;

    @XmlElement(name = ENVIRONMENT_REMOTE_PDP_TLS)
    private boolean remotePdpTls;

    @XmlElement(name = ENVIRONMENT_REMOTE_PDP_TRUST_CERTIFICATE)
    private String remotePdpTrustCertificate = "";

    @XmlElement(name = ENVIRONMENT_REMOTE_PDP_TYPE)
    private String remotePdpType = REMOTE_PDP_TYPE_HTTP;
}
