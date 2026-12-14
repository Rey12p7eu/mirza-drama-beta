package com.lagradost.cloudstream3.network

import android.content.Context
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.USER_AGENT
import com.lagradost.cloudstream3.mvvm.logError
import com.lagradost.cloudstream3.mvvm.safe
import com.lagradost.nicehttp.Requests
import com.lagradost.nicehttp.ignoreAllSSLErrors
import okhttp3.Cache
import okhttp3.Headers
import okhttp3.Headers.Companion.toHeaders
import okhttp3.OkHttpClient
import org.conscrypt.Conscrypt
import java.io.File
import java.io.IOException
import java.security.Security
import com.lagradost.cloudstream3.utils.accountSettingsPreferences

// Backwards compatible constructor, mark as deprecated later
fun Requests.initClient(context: Context) {
    this.baseClient = buildDefaultClient(context)
}

/** Only use ignoreSSL if you know what you are doing*/
fun Requests.initClient(context: Context, ignoreSSL: Boolean = false) {
    this.baseClient = buildDefaultClient(context, ignoreSSL)
}


// Backwards compatible constructor, mark as deprecated later
fun buildDefaultClient(context: Context): OkHttpClient {
    return buildDefaultClient(context, false)
}

/** Only use ignoreSSL if you know what you are doing*/
fun buildDefaultClient(context: Context, ignoreSSL: Boolean = false): OkHttpClient {
    safe { Security.insertProviderAt(Conscrypt.newProvider(), 1) }
    
    val settingsManager = context.accountSettingsPreferences()
    val dns = settingsManager.getInt(context.getString(R.string.dns_key), 0)
    val baseClient = OkHttpClient.Builder()
        // Has to be the first interceptor, to see what the ones added after it throw, like an
        // extension's own. OkHttp passes an IOException on to the caller, but throws anything
        // else again on its own thread, where nothing can catch it and the app crashes.
        .addInterceptor { chain ->
            try {
                chain.proceed(chain.request())
            } catch (e: IOException) {
                throw e
            } catch (t: Throwable) {
                throw IOException(t)
            }
        }
        .followRedirects(true)
        .followSslRedirects(true)
        .apply {
            if (ignoreSSL) {
                ignoreAllSSLErrors()
            }
        }
        .cache(
            // Note that you need to add a ResponseInterceptor to make this 100% active.
            // The server response dictates if and when stuff should be cached.
            Cache(
                directory = File(context.cacheDir, "http_cache"),
                maxSize = 50L * 1024L * 1024L // 50 MiB
            )
        ).apply {
            when (dns) {
                1 -> addGoogleDns()
                2 -> addCloudFlareDns()
//                3 -> addOpenDns()
                4 -> addAdGuardDns()
                5 -> addDNSWatchDns()
                6 -> addQuad9Dns()
                7 -> addDnsSbDns()
                8 -> addCanadianShieldDns()
                9 -> addTiarDns()
                11 -> addAdGuardDnsCom()
                12 -> addCensurfridnsAnycastDns()
                13 -> addCensurfridnsUnicastDns()
                14 -> addControlDHageziProDns()
                15 -> addControlDP2Dns()
                16 -> addMullvadDns()
                17 -> addMullvadAdblockDns()
                18 -> addMullvadBaseDns()
                19 -> addMullvadExtendedDns()
                20 -> addMullvadFamilyDns()
                21 -> addMullvadAllDns()
                22 -> addZfysoraDns()
                23 -> addAntiIklanDns()
                10 -> {
                    // Custom DoH server entered by the user in Settings > General.
                    // Invalid URL/IPs are ignored (system DNS is used instead)
                    // so a bad entry can never break the app.
                    val customUrl = settingsManager.getString(
                        context.getString(R.string.custom_dns_url_key), ""
                    ) ?: ""
                    val bootstrapStr = settingsManager.getString(
                        context.getString(R.string.custom_dns_bootstrap_key), ""
                    ) ?: ""
                    val bootstrapIps = bootstrapStr.split(",")
                        .map { it.trim() }.filter { it.isNotEmpty() }
                    if (!addCustomDns(customUrl, bootstrapIps)) {
                        logError(Exception("Invalid custom DNS ($customUrl), falling back to system DNS"))
                    }
                }
            }
        }
        // Needs to be build as otherwise the other builders will change this object
        .build()
    return baseClient
}

private val DEFAULT_HEADERS = mapOf("user-agent" to USER_AGENT)

/**
 * Set headers > Set cookies > Default headers > Default Cookies
 * TODO REMOVE AND REPLACE WITH NICEHTTP
 */
fun getHeaders(
    headers: Map<String, String>,
    cookie: Map<String, String>
): Headers {
    val cookieMap =
        if (cookie.isNotEmpty()) mapOf(
            "Cookie" to cookie.entries.joinToString(" ") {
                "${it.key}=${it.value};"
            }) else mapOf()
    val tempHeaders = (DEFAULT_HEADERS + headers + cookieMap)
    return tempHeaders.toHeaders()
}
