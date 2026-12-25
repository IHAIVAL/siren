package com.oneuibook.siren.next.settings

/** What a settings backup may hold on this kind of device ([SettingsBackup.allowed]): the PC's own settings (`pc_…`) are not the phone's. */
internal object BackupHere {
    fun has(key: String): Boolean = !key.startsWith("pc_")
}
