package com.arkhins.akashic.platform

import android.content.ContentUris
import android.content.Context
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds as K
import com.arkhins.akashic.vault.ContactDate
import com.arkhins.akashic.vault.ContactItem
import com.arkhins.akashic.vault.Contacts
import com.arkhins.akashic.vault.Labeled

/** Reads the device's contacts, everything Google keeps for each: names, numbers, emails, days, labels, photo. Never writes. */
internal object AndroidContacts {

    fun read(context: Context): List<PhoneContact> {
        val cr = context.contentResolver
        val res = context.resources
        // Labels: the user's own groups, not "My contacts" or "Starred in Android".
        val groups = mutableMapOf<Long, String>()
        cr.query(ContactsContract.Groups.CONTENT_URI, arrayOf(ContactsContract.Groups._ID, ContactsContract.Groups.TITLE, ContactsContract.Groups.SYSTEM_ID, ContactsContract.Groups.DELETED), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val title = c.getString(1) ?: continue
                if (!c.isNull(2) || c.getInt(3) != 0 || Contacts.isSystemLabel(title)) continue
                groups[c.getLong(0)] = title
            }
        }
        val starred = mutableSetOf<Long>()
        cr.query(ContactsContract.Contacts.CONTENT_URI, arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.STARRED), null, null, null)?.use { c ->
            while (c.moveToNext()) if (c.getInt(1) != 0) starred += c.getLong(0)
        }
        val people = linkedMapOf<Long, ContactItem>()
        val cols = arrayOf(
            ContactsContract.Data.CONTACT_ID, ContactsContract.Data.MIMETYPE,
            ContactsContract.Data.DATA1, ContactsContract.Data.DATA2, ContactsContract.Data.DATA3, ContactsContract.Data.DATA4,
            ContactsContract.Data.DATA5, ContactsContract.Data.DATA6, ContactsContract.Data.DATA7, ContactsContract.Data.DATA8, ContactsContract.Data.DATA9,
        )
        cr.query(ContactsContract.Data.CONTENT_URI, cols, null, null, ContactsContract.Data.CONTACT_ID)?.use { c ->
            fun str(i: Int): String = c.getString(i)?.trim().orEmpty()
            fun int(i: Int): Int = if (c.isNull(i)) 0 else c.getInt(i)
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val p = people.getOrPut(id) { ContactItem(starred = id in starred) }
                people[id] = when (c.getString(1)) {
                    // DATA1 the whole name, then given, family, prefix, middle, suffix, phonetic given, (middle), family.
                    K.StructuredName.CONTENT_ITEM_TYPE -> p.copy(
                        first = if (str(3).isNotEmpty() || str(4).isNotEmpty()) str(3) else str(2),
                        last = str(4), prefix = str(5), middle = str(6), suffix = str(7), phoneticFirst = str(8), phoneticLast = str(10),
                    )
                    K.Nickname.CONTENT_ITEM_TYPE -> if (p.nickname.isEmpty()) p.copy(nickname = str(2)) else p
                    K.Phone.CONTENT_ITEM_TYPE -> if (str(2).isEmpty()) p else
                        p.copy(phones = p.phones + Labeled(str(2), K.Phone.getTypeLabel(res, int(3), str(4)).toString()))
                    K.Email.CONTENT_ITEM_TYPE -> if (str(2).isEmpty()) p else
                        p.copy(emails = p.emails + Labeled(str(2), K.Email.getTypeLabel(res, int(3), str(4)).toString()))
                    K.StructuredPostal.CONTENT_ITEM_TYPE -> if (str(2).isEmpty()) p else
                        p.copy(addresses = p.addresses + Labeled(str(2), K.StructuredPostal.getTypeLabel(res, int(3), str(4)).toString()))
                    K.Organization.CONTENT_ITEM_TYPE -> p.copy(company = p.company.ifEmpty { str(2) }, jobTitle = p.jobTitle.ifEmpty { str(5) }, department = p.department.ifEmpty { str(6) })
                    K.Event.CONTENT_ITEM_TYPE -> {
                        val type = int(3)
                        val day = dateOf(str(2))
                        when {
                            day == null -> p
                            type == K.Event.TYPE_BIRTHDAY -> p.copy(birthday = p.birthday ?: day)
                            else -> p.copy(events = p.events + day.copy(type = if (type == K.Event.TYPE_ANNIVERSARY) "Anniversary" else str(4).ifEmpty { "Other" }))
                        }
                    }
                    K.Relation.CONTENT_ITEM_TYPE -> if (str(2).isEmpty()) p else
                        p.copy(relations = p.relations + Labeled(str(2), K.Relation.getTypeLabel(res, int(3), str(4)).toString()))
                    K.Website.CONTENT_ITEM_TYPE -> if (str(2).isEmpty()) p else p.copy(websites = p.websites + Labeled(str(2), ""))
                    K.Note.CONTENT_ITEM_TYPE -> if (str(2).isEmpty() || p.notes.isNotEmpty()) p else p.copy(notes = str(2))
                    K.GroupMembership.CONTENT_ITEM_TYPE -> groups[c.getLong(2).takeIf { !c.isNull(2) } ?: -1L]?.let { g -> p.copy(labels = (p.labels + g).distinct()) } ?: p
                    else -> p
                }
            }
        }
        return people.filter { (_, c) -> c.name.isNotBlank() || c.phones.isNotEmpty() || c.emails.isNotEmpty() }.map { (id, c) ->
            val photo = runCatching {
                val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id)
                ContactsContract.Contacts.openContactPhotoInputStream(cr, uri, true)?.use { it.readBytes() }
            }.getOrNull()
            PhoneContact(c.copy(phones = c.phones.distinctBy { it.value.filter(Char::isDigit) }, emails = c.emails.distinctBy { it.value.lowercase() }), photo)
        }
    }

    /** "1995-12-20", "--12-20" (no year) or "20151220", as phones keep the days. */
    private fun dateOf(s: String): ContactDate? {
        val m = Regex("""^(\d{4}|-)-?(\d{1,2})-?(\d{1,2})""").find(s.trim()) ?: return null
        val y = m.groupValues[1].toIntOrNull() ?: 0
        return ContactDate(m.groupValues[2].toInt(), m.groupValues[3].toInt(), y).takeIf { it.valid }
    }
}
