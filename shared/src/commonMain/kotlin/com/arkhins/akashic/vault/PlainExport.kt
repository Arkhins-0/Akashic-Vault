package com.arkhins.akashic.vault

import com.arkhins.akashic.otp.OtpEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Everything in the vault as readable JSON, for moving to another app or keeping a copy you can
 * read without Akashic. Not encrypted: whoever has the file can read every secret in it.
 * Custom icons are left out; keystores carry their file as base64.
 */
@Serializable
data class PlainExport(
    val app: String = "Akashic Vault",
    val format: Int = 1,
    val exportedAt: Long,
    val codes: List<OtpEntry>,
    val passwords: List<LoginItem>,
    val apiKeys: List<ApiKeyItem>,
    val envAndCloud: List<EnvFile>,
    val keystores: List<KeystoreItem>,
    val projects: List<ProjectItem>,
    val cards: List<CardItem> = emptyList(),
    val bankAccounts: List<BankAccountItem> = emptyList(),
    val paymentApps: List<UpiAppItem> = emptyList(),
    val passcodes: List<PasscodeItem> = emptyList(),
    val personalIds: List<IdDocItem> = emptyList(),
    val vehicles: List<VehicleItem> = emptyList(),
    val contacts: List<ContactItem> = emptyList(),
    val familyTree: List<FamilyPerson> = emptyList(),
)

private val exportJson = Json { prettyPrint = true; encodeDefaults = true }

fun Vault.exportPlain(now: Long): String = exportJson.encodeToString(
    PlainExport.serializer(),
    PlainExport(
        exportedAt = now,
        codes = entries.value, passwords = logins.value, apiKeys = apiKeys.value,
        envAndCloud = envFiles.value, keystores = keystores.value, projects = projects.value,
        cards = cards.value, bankAccounts = bankAccounts.value, paymentApps = upiApps.value, passcodes = passcodes.value,
        personalIds = idDocs.value, vehicles = vehicles.value, contacts = contacts.value, familyTree = family.value,
    ),
)

/** How many things an export holds, for the confirmation. */
fun Vault.exportCount(): Int =
    entries.value.size + logins.value.size + apiKeys.value.size + envFiles.value.size + keystores.value.size + projects.value.size + cards.value.size + bankAccounts.value.size + upiApps.value.size + passcodes.value.size + idDocs.value.size + vehicles.value.size + contacts.value.size + family.value.size
