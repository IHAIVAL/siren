package com.oneuibook.siren.next.net

/** Stands for the phone's SmbFs in a PC app built without smbj (gradle.properties, siren.smb): there is no SMB, and [NetDevice.KINDS] offers none. */
@Suppress("UNUSED_PARAMETER")
class SmbFs(host: String, port: Int, share: String, user: String, domain: String, password: String?) : NetFs {
    override fun list(dir: String): List<NetEntry> = none()
    override fun stat(path: String): NetEntry? = none()
    override fun read(path: String, pos: Long, buf: ByteArray, off: Int, len: Int): Int = none()
    override fun close() {}

    private fun none(): Nothing = throw NetError(NetError.OTHER, "no SMB in this build")

    companion object { const val HERE = false }
}
