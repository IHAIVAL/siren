package com.oneuibook.siren.next.watch.install

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.math.BigInteger
import java.security.KeyFactory
import java.security.interfaces.RSAPublicKey
import java.security.spec.RSAPublicKeySpec

/** 폰에서 워치 앱 설치: the phone's public key as the watch keeps it. */
class PhoneKeyTest {
    private fun key(n: String) = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(BigInteger(n, 16), BigInteger.valueOf(65537))) as RSAPublicKey

    /** The answer is `adb pubkey`'s own for the same key (core/siren-adb/tests/watch/phone.pk8), and an independent calculation's. */
    @Test fun aKeyIsWrittenAsAdbWritesIt() = assertEquals("$LINE Siren", adbLine(key(MODULUS), "Siren"))

    @Test fun onlyTheSizeAWatchTakes() { assertThrows(IllegalArgumentException::class.java) { adbLine(key("c5" + "01".repeat(127)), "Siren") } }

    private companion object {
        const val MODULUS = "a8148a01e82bba0fb2736dea15716db3f09b768c9d9e44534239ca3243e86105fba92deb911fc71495549a8770688803233c01ccb42b167e8763294eb2acf98e" +
            "a8e379302ac56b658156fab315b9b6cfc04fa128ba8cfafd9748567ed1dd6791da9c9cdec4cc7d25cab4d646f100c4676b4cbd65cd9eb9a699d49786ec76d002" +
            "bedcbee48c09d0e658f952888531adf954321d60e1f2bc5aacbfff53eb9a43327319b0bff607d2374cae67e28616869ebb266049e878a227cb37ca8585bcfe03" +
            "e84828fefdfb53182510d219caa06c48b4fc82681144959176b3edf80b69b021c7ee3450151f2c3551a00bf7d4ef65abc9c76ad777f7fac88f5ab0d85ff2dd4d"
        const val LINE = "QAAAAHtc6NVN3fJf2LBaj8j693fXasfJq2Xv1PcLoFE1LB8VUDTuxyGwaQv47bN2kZVEEWiC/LRIbKDKGdIQJRhT+/3+KEjoA/68hYXKN8snonjoSWAmu56GFobiZ65M" +
            "N9IH9r+wGXMyQ5rrU/+/rFq88uFgHTJU+a0xhYhS+Vjm0AmM5L7cvgLQduyGl9SZprmezWW9TGtnxADxRta0yiV9zMTenJzakWfd0X5WSJf9+oy6KKFPwM+2uRWz+laB" +
            "ZWvFKjB546iO+ayyTiljh34WK7TMATwjA4hocIeaVJUUxx+R6y2p+wVh6EMyyjlCU0SenYx2m/CzbXEV6m1zsg+6K+gBihSoNS2FDCKarasQHoz6OH9iiRqGMHsWEF2I" +
            "KVRV098ZzBMGbkneMWhN6ZxRejNDhNM/bsrUfvlXsXovrODrjZaxVnh3u6T/lMsywKXOwZRPTF0sEc+vpVrLkeOn+yM8VmO85UhgGtg0cn04HQS08W4WtcVAJt2SM3vM" +
            "5wupgK9QIeC7P9A6xLfdbe3iopO/AdmFrLSZXagw+DSZg1hS28vgZMfgRiHll8lMTYfmWFaw9i+SW0z4/QbZFjCAw17IWqcKGDd4LqJXGra3nCfcGti67kjirvv+WiSd" +
            "w8KxOhme9ZIU2iA5He3PRLb5CX1NBX83Ho4kIhuYmT7vFjri2YtDBwEAAQA="
    }
}
