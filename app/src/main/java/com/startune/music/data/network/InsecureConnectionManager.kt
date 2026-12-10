package com.startune.music.data.network

import android.annotation.SuppressLint
import com.startune.music.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * Dynamically controls TLS certificate and hostname verification for OkHttpClient
 * based on the user's "Allow insecure connections" preference in Advanced Options.
 *
 * Defaults to strict system CA and hostname verification. When enabled, self-signed
 * or user-installed HTTPS certificates are accepted at runtime without requiring an
 * app restart.
 */
@Singleton
class InsecureConnectionManager @Inject constructor(
    userPreferencesRepository: UserPreferencesRepository
) {
    private val allowInsecure = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val systemTrustManager: X509TrustManager = run {
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(null as KeyStore?)
        factory.trustManagers.filterIsInstance<X509TrustManager>().first()
    }

    @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    val trustManager: X509TrustManager = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            if (!allowInsecure.get()) {
                systemTrustManager.checkClientTrusted(chain, authType)
            }
        }

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            if (!allowInsecure.get()) {
                systemTrustManager.checkServerTrusted(chain, authType)
            }
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> {
            return if (allowInsecure.get()) emptyArray() else systemTrustManager.acceptedIssuers
        }
    }

    val sslSocketFactory: SSLSocketFactory = SSLContext.getInstance("TLS").apply {
        init(null, arrayOf(trustManager), SecureRandom())
    }.socketFactory

    @SuppressLint("BadHostnameVerifier")
    val hostnameVerifier: HostnameVerifier = HostnameVerifier { hostname, session ->
        if (allowInsecure.get()) {
            true
        } else {
            HttpsURLConnection.getDefaultHostnameVerifier().verify(hostname, session)
        }
    }

    init {
        scope.launch {
            userPreferencesRepository.allowInsecureConnectionsFlow.collect { enabled ->
                allowInsecure.set(enabled)
            }
        }
    }
}
