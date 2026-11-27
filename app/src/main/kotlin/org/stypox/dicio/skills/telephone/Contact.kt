package org.stypox.dicio.skills.telephone

import android.content.ContentResolver
import android.provider.ContactsContract
import android.util.Log
import java.util.regex.Pattern

class Contact(val name: String, val score: Int, private val id: String) {
    fun getNumbers(contentResolver: ContentResolver): List<String> {
        val numbers: MutableList<String> = ArrayList()
        try {
            contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                null, NUMBERS_QUERY, arrayOf(id), null
            )?.use { phoneNumberCursor ->
                val cleanedNumbers: MutableSet<String> = HashSet() // used to check for duplication
                val numberColumnIndex = phoneNumberCursor
                    .getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val typeColumnIndex = phoneNumberCursor
                    .getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
                val mobileNumbers: MutableList<String> = ArrayList()
                val otherNumbers: MutableList<String> = ArrayList()
                while (phoneNumberCursor.moveToNext()) {
                    val number = phoneNumberCursor.getString(numberColumnIndex)
                    if (!number.isNullOrEmpty()) {
                        val cleanedNumber = NUMBER_CLEANER.matcher(number).replaceAll("")
                        if (!cleanedNumbers.contains(cleanedNumber)) {
                            val isMobile = typeColumnIndex >= 0 &&
                                phoneNumberCursor.getInt(typeColumnIndex) ==
                                ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                            if (isMobile) mobileNumbers.add(number) else otherNumbers.add(number)
                            cleanedNumbers.add(cleanedNumber) // prevent duplicated numbers
                        }
                    }
                }
                // Mobile first: a saved landline should never win over a mobile.
                numbers.addAll(mobileNumbers)
                numbers.addAll(otherNumbers)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not get numbers for contact $name", e)
        }
        return numbers
    }

    companion object {
        private val TAG = Contact::class.java.simpleName
        private const val NUMBERS_QUERY = (ContactsContract.CommonDataKinds.Phone.NUMBER
                + " IS NOT NULL AND " + ContactsContract.CommonDataKinds.Phone.CONTACT_ID + " = ?")
        private val NUMBER_CLEANER = Pattern.compile("\\D")

        /**
         * Every contact that has a name, ranked against what was said, best first.
         *
         * The ranking lives in [ContactMatching] so it can be unit tested without a phone -
         * which is how the "it offered me five Moms" bug was found and fixed.
         */
        fun getFilteredSortedContacts(
            contentResolver: ContentResolver,
            userContactName: String
        ): List<Contact> {
            val all: MutableList<Pair<String, String>> = ArrayList()
            contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                null, null, null, null
            )?.use { contactCursor ->
                val contactNameColumnIndex =
                    contactCursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)
                val contactIdColumnIndex =
                    contactCursor.getColumnIndex(ContactsContract.Contacts._ID)
                while (contactCursor.moveToNext()) {
                    val name = contactCursor.getString(contactNameColumnIndex)
                    val id = contactCursor.getString(contactIdColumnIndex)
                    if (name != null && id != null) {
                        all.add(Pair(name, id))
                    }
                }
            }
            return ContactMatching.rank(userContactName, all) { it.first }
                .map { Contact(it.value.first, it.score, it.value.second) }
        }

    }
}
