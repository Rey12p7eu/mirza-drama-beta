package com.lagradost.cloudstream3.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress

/**
 * Based on https://github.com/tachiyomiorg/tachiyomi/blob/master/app/src/main/java/eu/kanade/tachiyomi/network/DohProviders.kt
 */

fun OkHttpClient.Builder.addGenericDns(url: String, ips: List<String>) = dns(
    DnsOverHttps
        .Builder()
        .client(build())
        .url(url.toHttpUrl())
        .bootstrapDnsHosts(
            ips.map { InetAddress.getByName(it) }
        )
        .build()
)

/**
 * Apply a user supplied DoH server. Returns false (and leaves the builder
 * untouched, so the client falls back to system DNS) when the URL or any
 * bootstrap IP is invalid, instead of crashing the app.
 */
fun OkHttpClient.Builder.addCustomDns(url: String, ips: List<String>): Boolean {
    val httpUrl = url.trim().toHttpUrlOrNull() ?: return false
    val hosts = try {
        ips.map { InetAddress.getByName(it) }
    } catch (e: Exception) {
        return false
    }
    return try {
        dns(
            DnsOverHttps
                .Builder()
                .client(build())
                .url(httpUrl)
                .bootstrapDnsHosts(hosts)
                .build()
        )
        true
    } catch (e: Exception) {
        false
    }
}

/**
 * Test whether a custom DoH server works by resolving a hostname through it.
 * Returns the resolved addresses on success, or the error on failure.
 */
suspend fun testCustomDns(url: String, ips: List<String>): Result<List<InetAddress>> {
    return withContext(Dispatchers.IO) {
        try {
            val httpUrl = url.trim().toHttpUrlOrNull()
                ?: return@withContext Result.failure(IllegalArgumentException("Invalid URL"))
            val hosts = ips.map { InetAddress.getByName(it) }
            val doh = DnsOverHttps.Builder()
                .client(OkHttpClient())
                .url(httpUrl)
                .bootstrapDnsHosts(hosts)
                .build()
            val addresses = doh.lookup("example.com")
            if (addresses.isEmpty()) {
                Result.failure(IllegalStateException("No addresses returned"))
            } else {
                Result.success(addresses)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

fun OkHttpClient.Builder.addGoogleDns() = (
        addGenericDns(
            "https://dns.google/dns-query",
            listOf(
                "8.8.4.4",
                "8.8.8.8"
            )
        ))

fun OkHttpClient.Builder.addCloudFlareDns() = (
        addGenericDns(
            "https://cloudflare-dns.com/dns-query",
            // https://www.cloudflare.com/ips/
            listOf(
                "1.1.1.1",
                "1.0.0.1",
                "2606:4700:4700::1111",
                "2606:4700:4700::1001"
            )
        ))

// Commented out as it doesn't work
//fun OkHttpClient.Builder.addOpenDns() = (
//        addGenericDns(
//            "https://doh.opendns.com/dns-query",
//            // https://support.opendns.com/hc/en-us/articles/360038086532-Using-DNS-over-HTTPS-DoH-with-OpenDNS
//            listOf(
//                "208.67.222.222",
//                "208.67.220.220",
//                "2620:119:35::35",
//                "2620:119:53::53",
//            )
//        ))


fun OkHttpClient.Builder.addAdGuardDns() = (
        addGenericDns(
            "https://dns.adguard.com/dns-query",
            // https://github.com/AdguardTeam/AdGuardDNS
            listOf(
                // "Non-filtering"
                "94.140.14.140",
                "94.140.14.141",
            )
        ))

fun OkHttpClient.Builder.addDNSWatchDns() = (
    addGenericDns(
        "https://resolver2.dns.watch/dns-query",
        // https://dns.watch/
        listOf(
            "84.200.69.80",
            "84.200.70.40",
        )
    ))

fun OkHttpClient.Builder.addQuad9Dns() = (
    addGenericDns(
        "https://dns.quad9.net/dns-query",
        // https://www.quad9.net/service/service-addresses-and-features
        listOf(
            "9.9.9.9",
            "149.112.112.112",
        )
    ))

fun OkHttpClient.Builder.addTiarDns() = (
    addGenericDns(
        "https://doh.tiar.app/dns-query",
        listOf(
            "174.138.29.175",
        )
    ))

fun OkHttpClient.Builder.addDnsSbDns() = (
        addGenericDns(
            "https://doh.dns.sb/dns-query",
            //https://dns.sb/guide/
            listOf(
                "185.222.222.222",
                "45.11.45.11",
            )
        ))

fun OkHttpClient.Builder.addCanadianShieldDns() = (
        addGenericDns(
            "https://private.canadianshield.cira.ca/dns-query",
            //https://www.cira.ca/en/canadian-shield/configure/summary-cira-canadian-shield-dns-resolver-addresses/
            listOf(
                "149.112.121.10",
                "149.112.122.10",
            )
        ))

fun OkHttpClient.Builder.addAdGuardDnsCom() = (
        addGenericDns(
            "https://dns.adguard-dns.com/dns-query",
            listOf(
                "94.140.14.14",
                "94.140.15.15",
            )
        ))

fun OkHttpClient.Builder.addCensurfridnsAnycastDns() = (
        addGenericDns(
            "https://anycast.censurfridns.dk/dns-query",
            listOf(
                "91.239.100.100",
            )
        ))

fun OkHttpClient.Builder.addCensurfridnsUnicastDns() = (
        addGenericDns(
            "https://unicast.censurfridns.dk/dns-query",
            listOf(
                "89.233.43.71",
            )
        ))

fun OkHttpClient.Builder.addControlDHageziProDns() = (
        addGenericDns(
            "https://x-hagezi-pro.freedns.controld.com/dns-query",
            listOf(
                "76.76.2.11",
            )
        ))

fun OkHttpClient.Builder.addControlDP2Dns() = (
        addGenericDns(
            "https://p2.freedns.controld.com/dns-query",
            listOf(
                "76.76.2.11",
            )
        ))

fun OkHttpClient.Builder.addMullvadDns() = (
        addGenericDns(
            "https://dns.mullvad.net/dns-query",
            listOf(
                "194.242.2.2",
            )
        ))

fun OkHttpClient.Builder.addMullvadAdblockDns() = (
        addGenericDns(
            "https://adblock.dns.mullvad.net/dns-query",
            listOf(
                "194.242.2.3",
            )
        ))

fun OkHttpClient.Builder.addMullvadBaseDns() = (
        addGenericDns(
            "https://base.dns.mullvad.net/dns-query",
            listOf(
                "194.242.2.4",
            )
        ))

fun OkHttpClient.Builder.addMullvadExtendedDns() = (
        addGenericDns(
            "https://extended.dns.mullvad.net/dns-query",
            listOf(
                "194.242.2.5",
            )
        ))

fun OkHttpClient.Builder.addMullvadFamilyDns() = (
        addGenericDns(
            "https://family.dns.mullvad.net/dns-query",
            listOf(
                "194.242.2.6",
            )
        ))

fun OkHttpClient.Builder.addMullvadAllDns() = (
        addGenericDns(
            "https://all.dns.mullvad.net/dns-query",
            listOf(
                "194.242.2.9",
            )
        ))

fun OkHttpClient.Builder.addZfysoraDns() = (
        addGenericDns(
            "https://dns.zfysora.com/dns-query",
            listOf(
                "43.133.141.206",
            )
        ))

fun OkHttpClient.Builder.addAntiIklanDns() = (
        addGenericDns(
            "https://nama.antiiklan.netaver.my.id/dns-query",
            listOf(
                "3.107.222.56",
            )
        ))
