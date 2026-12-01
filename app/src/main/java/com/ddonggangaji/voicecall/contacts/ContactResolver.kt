package com.ddonggangaji.voicecall.contacts

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

/**
 * 핸드폰 연락처에서 말한 이름을 찾습니다.
 *
 * 찾는 순서: 똑같은 이름 -> 띄어쓰기만 다른 이름 -> 이름이 들어 있는 연락처
 */
class ContactResolver(private val context: Context) {

    data class Contact(val name: String, val number: String)

    private var cache: List<Contact> = emptyList()
    private var cachedAt: Long = 0L

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    /** 말한 이름에 맞는 연락처를 찾습니다. */
    fun find(query: String): List<Contact> {
        val wanted = clean(query)
        if (wanted.isBlank()) return emptyList()

        val all = load()
        if (all.isEmpty()) return emptyList()

        val exact = all.filter { clean(it.name) == wanted }
        if (exact.isNotEmpty()) return exact.distinctBy { key(it) }

        val compact = wanted.replace(" ", "")
        val noSpace = all.filter { clean(it.name).replace(" ", "") == compact }
        if (noSpace.isNotEmpty()) return noSpace.distinctBy { key(it) }

        val partial = all.filter { contact ->
            val name = clean(contact.name)
            when {
                name.length >= wanted.length -> name.contains(wanted)
                name.length >= 2 -> wanted.contains(name)
                else -> false
            }
        }
        return partial.distinctBy { key(it) }
    }

    /** 통화하기 좋은 번호를 고릅니다. (휴대폰 번호 우선) */
    fun pickBestNumber(contacts: List<Contact>): Contact? {
        if (contacts.isEmpty()) return null
        val digits = contacts.filter { it.number.count { ch -> ch.isDigit() } >= 7 }
        val pool = digits.ifEmpty { contacts }
        return pool.firstOrNull { it.number.filter { ch -> ch.isDigit() }.startsWith("01") }
            ?: pool.first()
    }

    private fun load(): List<Contact> {
        val now = System.currentTimeMillis()
        if (cache.isNotEmpty() && now - cachedAt < CACHE_TTL_MS) return cache
        if (!hasPermission()) return emptyList()

        val result = ArrayList<Contact>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
            )?.use { cursor ->
                val nameIndex =
                    cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIndex =
                    cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIndex)?.trim().orEmpty()
                    val number = cursor.getString(numberIndex)?.trim().orEmpty()
                    if (name.isEmpty()) continue
                    if (number.count { it.isDigit() } < 7) continue
                    result.add(Contact(name, number))
                }
            }
        } catch (e: SecurityException) {
            return emptyList()
        } catch (e: Exception) {
            return emptyList()
        }

        cache = result
        cachedAt = now
        return cache
    }

    private fun clean(raw: String): String =
        raw.replace(Regex("\\s+"), " ").trim().lowercase()

    private fun key(contact: Contact): String =
        contact.name.trim() + "|" + contact.number.filter { it.isDigit() }

    companion object {
        private const val CACHE_TTL_MS = 5 * 60 * 1000L
    }
}
