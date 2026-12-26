package io.github.ihaival.siren.soloistprobe

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager

object Outputs {
    fun word(d: AudioDeviceInfo): String = when (d.type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> "스피커"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_BLE_BROADCAST -> "블루투스"
        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "이어폰 단자"
        else -> "그 밖(${d.type})"
    }

    /** The sample rates Android offers on a USB output, when one is there. */
    fun usb(c: Context): String? = c.getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        .firstOrNull { word(it) == "USB" }?.let { d ->
            "USB 출력: 표본율 ${d.sampleRates.sorted().joinToString("/").ifEmpty { "모름" }}, 형식 ${d.encodings.sorted().joinToString("/").ifEmpty { "모름" }}"
        }
}
