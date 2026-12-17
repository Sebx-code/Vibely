@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.sebxcode.vibely.data

import androidx.compose.runtime.Composable
import kotlinx.cinterop.*
import platform.CoreFoundation.*
import platform.Security.*

@Composable
internal actual fun rememberDeviceVault(): DeviceVault? = KeychainVault

private object KeychainVault : DeviceVault {
    // Dictionaries use borrowed references. Keep the service, account and data alive until the call returns.
    private inline fun <T> query(key: String, block: (CFMutableDictionaryRef) -> T): T {
        val service = checkNotNull(CFStringCreateWithCString(null,"Vibely.private",kCFStringEncodingUTF8))
        val account = checkNotNull(CFStringCreateWithCString(null,key,kCFStringEncodingUTF8))
        val query = checkNotNull(CFDictionaryCreateMutable(null,0,null,null))
        try {
            CFDictionarySetValue(query,kSecClass,kSecClassGenericPassword)
            CFDictionarySetValue(query,kSecAttrService,service)
            CFDictionarySetValue(query,kSecAttrAccount,account)
            return block(query)
        } finally {
            CFRelease(query)
            CFRelease(account)
            CFRelease(service)
        }
    }

    override fun read(key: String): String? = query(key) { query ->
        CFDictionarySetValue(query,kSecReturnData,kCFBooleanTrue)
        CFDictionarySetValue(query,kSecMatchLimit,kSecMatchLimitOne)
        memScoped {
            val result = alloc<CFTypeRefVar>()
            val status = SecItemCopyMatching(query,result.ptr)
            if (status == errSecItemNotFound) return@memScoped null
            check(status == errSecSuccess)
            val data: CFDataRef = checkNotNull(result.value).reinterpret()
            try {
                checkNotNull(CFDataGetBytePtr(data)).readBytes(CFDataGetLength(data).toInt())
                    .decodeToString(throwOnInvalidSequence = true)
            } finally { CFRelease(data) }
        }
    }

    override fun write(key: String, value: String?) = query(key) { query ->
        if (value == null) {
            val status = SecItemDelete(query)
            check(status == errSecSuccess || status == errSecItemNotFound)
        } else {
            val bytes = value.encodeToByteArray()
            val data = bytes.usePinned { checkNotNull(CFDataCreate(null,it.addressOf(0).reinterpret(),bytes.size.toLong())) }
            val change = checkNotNull(CFDictionaryCreateMutable(null,0,null,null))
            try {
                CFDictionarySetValue(change,kSecValueData,data)
                val status = SecItemUpdate(query,change)
                if (status == errSecItemNotFound) {
                    CFDictionarySetValue(query,kSecAttrAccessible,kSecAttrAccessibleWhenUnlockedThisDeviceOnly)
                    CFDictionarySetValue(query,kSecValueData,data)
                    check(SecItemAdd(query,null) == errSecSuccess)
                } else check(status == errSecSuccess)
            } finally {
                CFRelease(change)
                CFRelease(data)
            }
        }
    }
}
