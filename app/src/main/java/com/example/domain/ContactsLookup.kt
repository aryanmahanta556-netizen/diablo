package com.example.domain

import android.content.Context
import android.provider.ContactsContract

/**
 * Real Android ContactsContract lookup for "Call Ma"-style requests.
 * Requires runtime READ_CONTACTS permission before calling.
 */
object ContactsLookup {

    fun searchByName(context: Context, rawQuery: String, maxResults: Int = 8): List<ContactMatch> {
        val query = rawQuery.trim()
        if (query.isEmpty()) return emptyList()
        val lowerQuery = query.lowercase()

        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL
        )
        val escapedQuery = lowerQuery
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        val selection = "LOWER(${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME}) LIKE ? ESCAPE '\\'"
        val selectionArgs = arrayOf("%$escapedQuery%")
        val sortOrder = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"

        val seenKeys = mutableSetOf<String>()
        val exact = mutableListOf<ContactMatch>()
        val partial = mutableListOf<ContactMatch>()

        try {
            context.contentResolver.query(uri, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
                val labelIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LABEL)

                while (cursor.moveToNext()) {
                    val id = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else ""
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                    val number = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
                    if (name.isBlank() || number.isBlank()) continue

                    val normalizedNum = number.replace(Regex("[^+0-9]"), "")
                    val dedupeKey = "${name.lowercase()}:$normalizedNum"
                    if (!seenKeys.add(dedupeKey)) continue

                    val typeInt = if (typeIdx >= 0) cursor.getInt(typeIdx) else ContactsContract.CommonDataKinds.Phone.TYPE_OTHER
                    val customLabel = if (labelIdx >= 0) cursor.getString(labelIdx) else null
                    val phoneLabel = ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                        context.resources,
                        typeInt,
                        customLabel
                    )?.toString().orEmpty()

                    val match = ContactMatch(
                        id = id,
                        displayName = name,
                        phoneNumber = number,
                        phoneLabel = phoneLabel
                    )
                    if (name.equals(query, ignoreCase = true)) {
                        exact.add(match)
                    } else {
                        partial.add(match)
                    }
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        }

        // Prefer exact name matches if present; otherwise return all partial matches.
        return (if (exact.isNotEmpty()) exact else partial).take(maxResults)
    }
}
