package com.heyjb.assistant.contacts

import android.content.Context
import android.provider.ContactsContract
import com.heyjb.assistant.domain.model.ContactSearchResult
import com.heyjb.assistant.utils.PermissionUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ContactsManager(private val context: Context) {

    suspend fun searchContacts(query: String): Result<List<ContactSearchResult>> =
        withContext(Dispatchers.IO) {
            if (!PermissionUtils.hasContacts(context)) {
                return@withContext Result.failure(
                    SecurityException("Contacts permission is required to search phone contacts.")
                )
            }

            val trimmed = query.trim()
            val results = mutableListOf<ContactSearchResult>()
            val seenNumbers = mutableSetOf<String>()

            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )

            val selection: String?
            val selectionArgs: Array<String>?
            if (trimmed.isNotEmpty()) {
                selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
                selectionArgs = arrayOf("%$trimmed%")
            } else {
                selection = null
                selectionArgs = null
            }

            runCatching {
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projection,
                    selection,
                    selectionArgs,
                    "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                    val nameCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)

                    while (cursor.moveToNext() && results.size < 25) {
                        val id = cursor.getString(idCol).orEmpty()
                        val name = cursor.getString(nameCol).orEmpty()
                        val number = cursor.getString(numCol).orEmpty().trim()
                        val normalized = number.replace(Regex("[\\s\\-()]+"), "")
                        if (name.isNotBlank() && normalized.isNotBlank() && seenNumbers.add("$id:$normalized")) {
                            results.add(
                                ContactSearchResult(
                                    id = id,
                                    displayName = name,
                                    phoneNumber = number
                                )
                            )
                        }
                    }
                }
            }.onFailure { err ->
                return@withContext Result.failure(err)
            }

            Result.success(results)
        }
}
