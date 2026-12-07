package com.bastion.kiosk.appcontrol

/** In-memory [SecureSettings]. [onPut] can rewrite a value right after a write (snap-back). */
class FakeSecureSettings(
    var writable: Boolean = true,
    val log: MutableList<String> = mutableListOf(),
) : SecureSettings {
    val values = mutableMapOf<String, String?>()
    var onPut: (name: String, value: String?) -> Unit = { _, _ -> }

    override fun canWrite() = writable

    override fun get(name: String): String? = values[name]

    override fun put(name: String, value: String?): Boolean {
        if (!writable) return false
        log += "put $name=$value"
        if (value == null) values.remove(name) else values[name] = value
        onPut(name, value)
        return true
    }
}
