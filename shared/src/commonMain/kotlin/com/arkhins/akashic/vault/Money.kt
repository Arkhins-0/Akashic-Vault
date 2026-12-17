package com.arkhins.akashic.vault

import kotlinx.serialization.Serializable

/** A payment card. The number is kept as digits only. */
@Serializable
data class CardItem(
    val id: String = "",
    /** Your own name for it ("Travel card"); blank shows the bank. */
    val name: String = "",
    val bank: String = "",
    /** One of [CardKinds]. */
    val kind: String = "credit",
    val number: String = "",
    val holder: String = "",
    val expMonth: Int = 0,
    /** Four digits (2029); 0 when not set. */
    val expYear: Int = 0,
    val cvv: String = "",
    val pin: String = "",
    /** A [CardNetwork] id picked by hand; blank reads it from the number. */
    val network: String = "",
    /** The number to call when the card is lost. */
    val contact: String = "",
    val notes: String = "",
    /** An uploaded picture or a picked logo shown in place of the bank's own: "" for none. */
    val iconId: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    /** Every kind the card is, when more than one: a debit card that is also prepaid. Empty means just [kind]. */
    val kinds: List<String> = emptyList(),
    /** Valid from, as the card prints it: month and four-digit year, 0 when not set. */
    val fromMonth: Int = 0,
    val fromYear: Int = 0,
    /** The A to P grid some banks print on the back of a debit card: 16 values, "" where empty. A secret. */
    val grid: List<String> = emptyList(),
) {
    val title: String get() = name.ifBlank { bank }.ifBlank { "Card" }
    /** Its kinds in order, the first one the one it is filed under. */
    val allKinds: List<String> get() = kinds.filter { it.isNotBlank() }.ifEmpty { listOf(kind) }
    /** "Debit + Prepaid". */
    val kindLabel: String get() = allKinds.joinToString(" + ") { CardKinds.label(it) }
    /** The name a list shows first: the name on the card, else your name for it, else the bank. */
    val who: String get() = holder.ifBlank { title }
    val hasGrid: Boolean get() = grid.any { it.isNotBlank() }

    /** "09/24", or "" when no valid-from date is set. */
    val validFrom: String get() = if (fromMonth in 1..12 && fromYear > 0) "${fromMonth.toString().padStart(2, '0')}/${(fromYear % 100).toString().padStart(2, '0')}" else ""
    val scheme: CardNetwork? get() = CardNetwork.of(network) ?: Cards.network(number)
    val last4: String get() = number.takeLast(4)

    /** "08/29", or "" when no expiry is set. */
    val expiry: String get() = if (expMonth in 1..12 && expYear > 0) "${expMonth.toString().padStart(2, '0')}/${(expYear % 100).toString().padStart(2, '0')}" else ""

    /** Whole months from [now] to the end of the expiry month: 0 in its last month, negative once past. Null with no expiry. */
    fun monthsLeft(now: Long): Int? {
        if (expMonth !in 1..12 || expYear <= 0) return null
        val (y, m) = Cards.yearMonth(now)
        return (expYear - y) * 12 + (expMonth - m)
    }

    /** "Credit · Visa · •• 1234 · 08/29": the one quiet line under the title. */
    fun line(): String = listOfNotNull(kindLabel, scheme?.label, last4.takeIf { it.isNotEmpty() }?.let { "•• $it" }, expiry.takeIf { it.isNotEmpty() }).joinToString(" · ")

    /** "Expired" once its month has passed, "Soon" within its last three months; null otherwise. */
    fun expiryTag(now: Long): String? {
        val left = monthsLeft(now) ?: return null
        return when { left < 0 -> "Expired"; left <= 2 -> "Soon"; else -> null }
    }

    /** The same card: its number when there is one, else the same bank, name and holder. */
    fun sameCardAs(o: CardItem): Boolean =
        if (number.isNotEmpty() || o.number.isNotEmpty()) number == o.number
        else bank.equals(o.bank, true) && name.equals(o.name, true) && holder.equals(o.holder, true)
}

/** The orders the cards page can show its cards in. */
enum class CardSort(val id: String, val label: String, val detail: String) {
    ADDED("added", "Recently added", "Newest first"),
    CHANGED("changed", "Recently changed", "Last edited first"),
    KIND("kind", "Kind", "Credit, debit, prepaid, forex"),
    BANK("bank", "Bank", "Grouped by bank"),
    AZ("az", "A to Z", "By the name on the card"),
    ZA("za", "Z to A", "By the name on the card");

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id } ?: ADDED

        private val byName = compareBy<CardItem, String>(String.CASE_INSENSITIVE_ORDER) { it.who }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.bank }

        /** [cards] in [sort]'s order. */
        fun sorted(cards: List<CardItem>, sort: CardSort): List<CardItem> = when (sort) {
            ADDED -> cards.sortedByDescending { it.createdAt }
            CHANGED -> cards.sortedByDescending { it.updatedAt }
            KIND -> cards.sortedWith(compareBy<CardItem> { c -> CardKinds.all.indexOfFirst { it.first == c.allKinds.first() }.let { if (it < 0) 99 else it } }.then(byName))
            BANK -> cards.sortedWith(compareBy<CardItem, String>(String.CASE_INSENSITIVE_ORDER) { it.bank.ifBlank { "~" } }.then(byName))
            AZ -> cards.sortedWith(byName)
            ZA -> cards.sortedWith(byName.reversed())
        }

        /** The cards under headings: by their first kind or by bank; one group with no heading for the other orders. */
        fun groups(cards: List<CardItem>, sort: CardSort): List<Pair<String?, List<CardItem>>> {
            val list = sorted(cards, sort)
            return when (sort) {
                KIND -> list.groupBy { CardKinds.label(it.allKinds.first()) }.toList()
                BANK -> list.groupBy { it.bank.ifBlank { "No bank" } }.toList()
                else -> listOf(null to list)
            }
        }
    }
}

/** What a card is for. */
object CardKinds {
    val all = listOf("credit" to "Credit", "debit" to "Debit", "prepaid" to "Prepaid", "forex" to "Forex")
    fun label(id: String) = all.firstOrNull { it.first == id }?.second ?: "Card"
}

/** The card schemes the app tells apart. [brand] is the logo's name in the catalog, "" when it has none. */
enum class CardNetwork(val id: String, val label: String, val brand: String) {
    VISA("visa", "Visa", "visa"),
    MASTERCARD("mastercard", "Mastercard", "mastercard"),
    RUPAY("rupay", "RuPay", "maderupay"),
    AMEX("amex", "American Express", "americanexpress"),
    DINERS("diners", "Diners Club", "dinersclub"),
    DISCOVER("discover", "Discover", "discover"),
    JCB("jcb", "JCB", "jcb"),
    MAESTRO("maestro", "Maestro", "mademaestro");

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id }
    }
}

/** Reading, checking and showing card numbers. */
object Cards {
    /** Only the digits of what was typed or pasted, at most the 19 a card can have. */
    fun digits(text: String): String = text.filter { it in '0'..'9' }.take(19)

    /** The scheme a number belongs to, from how it starts; null until enough is typed to tell. */
    fun network(number: String): CardNetwork? {
        val d = digits(number)
        fun head(n: Int) = if (d.length >= n) d.take(n).toInt() else -1
        val two = head(2); val three = head(3); val four = head(4)
        return when {
            d.isEmpty() -> null
            two == 34 || two == 37 -> CardNetwork.AMEX
            two == 36 || two == 38 || two == 39 || three in 300..305 -> CardNetwork.DINERS
            two == 35 -> CardNetwork.JCB
            d[0] == '4' -> CardNetwork.VISA
            two in 51..55 || four in 2221..2720 -> CardNetwork.MASTERCARD
            four == 6011 || three in 644..649 -> CardNetwork.DISCOVER
            three == 508 || two == 60 || two == 65 || two == 81 || two == 82 -> CardNetwork.RUPAY
            two == 50 || two in 56..58 || two == 63 || two == 67 -> CardNetwork.MAESTRO
            else -> null
        }
    }

    /** The check digit every card number carries: catches a mistyped or swapped digit. */
    fun luhn(number: String): Boolean {
        val d = digits(number)
        if (d.length < 12) return false
        var sum = 0
        d.reversed().forEachIndexed { i, ch ->
            var n = ch - '0'
            if (i % 2 == 1) { n *= 2; if (n > 9) n -= 9 }
            sum += n
        }
        return sum % 10 == 0
    }

    /** What to say under a number being typed: null while it is short, or once it checks out. */
    fun problem(number: String): String? {
        val d = digits(number)
        val full = when (network(d)) { CardNetwork.AMEX -> 15; CardNetwork.DINERS -> 14; else -> 16 }
        return if (d.length >= full && !luhn(d)) "Check the number: a digit looks wrong" else null
    }

    /** "4111 1111 1111 1111"; American Express and Diners in their own 4-6-5 and 4-6-4. */
    fun grouped(number: String): String {
        val d = digits(number)
        val cuts = cuts(d)
        return buildString { d.forEachIndexed { i, ch -> if (i in cuts) append(' '); append(ch) } }
    }

    /** The digit positions a gap goes before, for this number's scheme. */
    fun cuts(number: String): List<Int> {
        val d = digits(number)
        return when {
            network(d) == CardNetwork.AMEX && d.length <= 15 -> listOf(4, 10)
            network(d) == CardNetwork.DINERS && d.length <= 14 -> listOf(4, 10)
            else -> listOf(4, 8, 12, 16)
        }
    }

    /** The grouped number with every digit but the last four as a dot. */
    fun masked(number: String): String {
        val g = grouped(number)
        var hide = (g.count { it != ' ' } - 4).coerceAtLeast(0)
        return buildString { g.forEach { ch -> if (ch == ' ') append(ch) else if (hide > 0) { append('•'); hide-- } else append(ch) } }
    }

    /** (month, four-digit year) from "08/29" or "08/2029"; null when it isn't a month and a year. */
    fun parseExpiry(text: String): Pair<Int, Int>? {
        val d = text.filter { it in '0'..'9' }
        if (d.length != 4 && d.length != 6) return null
        val m = d.take(2).toInt()
        val y = d.drop(2).toInt().let { if (it < 100) 2000 + it else it }
        return if (m in 1..12) m to y else null
    }

    /** The year and month (1 to 12) of [millis], in UTC. */
    fun yearMonth(millis: Long): Pair<Int, Int> {
        // Civil-from-days (Howard Hinnant), so common code needs no date library.
        val z = millis.floorDiv(86_400_000L) + 719468
        val era = z.floorDiv(146097L)
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val m = if (mp < 10) mp + 3 else mp - 9
        val y = yoe + era * 400 + if (m <= 2) 1 else 0
        return y.toInt() to m.toInt()
    }
}

/** A bank account: what you need to receive money, and who to call about it. */
@Serializable
data class BankAccountItem(
    val id: String = "",
    /** Your own name for it ("Salary account"); blank shows the bank. */
    val name: String = "",
    val bank: String = "",
    val holder: String = "",
    val number: String = "",
    val ifsc: String = "",
    val branch: String = "",
    /** One of [AccountKinds]. */
    val kind: String = "savings",
    val upi: String = "",
    val customerId: String = "",
    val micr: String = "",
    val swift: String = "",
    /** The mobile number and the email the bank has for this account. */
    val phone: String = "",
    val email: String = "",
    /** Who to call: the branch, a relationship manager or the bank's helpline. */
    val contact: String = "",
    val notes: String = "",
    /** An uploaded picture or a picked logo shown in place of the bank's own: "" for none. */
    val iconId: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
) {
    val title: String get() = name.ifBlank { bank }.ifBlank { "Bank account" }
    val kindLabel: String get() = AccountKinds.label(kind)

    /** "•• 4321": enough to tell two accounts apart in a list without showing the number. */
    val tail: String get() = if (number.length > 4) "•• " + number.takeLast(4) else number

    /** "Savings · •• 4321": the one quiet line under the title. */
    fun line(): String = listOf(kindLabel, tail).filter { it.isNotBlank() }.joinToString(" · ")

    /**
     * What someone needs to send money here, as text to paste into a chat. Only what a payer is
     * asked for: never the customer ID, the phone or the email. The bank's name heads it, on a line
     * of its own, so the reader sees at once what the lines under it are.
     */
    fun details(): String {
        val lines = listOf(
            "Name" to holder, "Account number" to number, "IFSC" to ifsc, "Branch" to branch,
            "Account type" to kindLabel.takeIf { kind != "other" }.orEmpty(), "UPI" to upi, "SWIFT" to swift,
        ).filter { it.second.isNotBlank() }.joinToString("\n") { "${it.first}: ${it.second}" }
        return listOf(bank.trim(), lines).filter { it.isNotEmpty() }.joinToString("\n\n")
    }

    /** The same account: its number at the same bank or branch code. */
    fun sameAccountAs(o: BankAccountItem): Boolean =
        if (number.isEmpty() && o.number.isEmpty()) bank.equals(o.bank, true) && name.equals(o.name, true) && holder.equals(o.holder, true)
        else number == o.number && (ifsc.equals(o.ifsc, true) || bank.equals(o.bank, true))
}

object AccountKinds {
    val all = listOf(
        "savings" to "Savings", "current" to "Current", "salary" to "Salary", "nre" to "NRE", "nro" to "NRO",
        "deposit" to "Fixed deposit", "loan" to "Loan", "other" to "Other",
    )
    fun label(id: String) = all.firstOrNull { it.first == id }?.second ?: "Account"
}

/** India's branch codes: four letters for the bank, a zero, six for the branch. */
object Ifsc {
    /** What was typed, as a code is written: capitals and digits only, at most 11. */
    fun clean(text: String): String = text.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(11)

    fun valid(code: String): Boolean =
        code.length == 11 && code.take(4).all { it in 'A'..'Z' } && code[4] == '0' && code.drop(5).all { it in 'A'..'Z' || it in '0'..'9' }

    /** The bank a code belongs to, once its first four letters are typed and the app knows them. */
    fun bank(code: String): Bank? = clean(code).takeIf { it.length >= 4 }?.let { Banks.byIfsc(it.take(4)) }

    /** What to say under a code being typed: null while it is short, or once it is well formed. */
    fun problem(code: String): String? = if (code.length == 11 && !valid(code)) "An IFSC is 4 letters, a zero, then 6 letters or digits" else null
}

/**
 * A bank the app knows by name. [short] is what people call it; [hex] its colour (0 when the app
 * doesn't know one, and the kind's own colour is used); [ifsc] the four letters its branch codes
 * start with ("" for an issuer without accounts in India); [brand] its logo's name in the catalog.
 */
class Bank(val name: String, val short: String, val hex: Long, val ifsc: String, val aka: List<String> = emptyList(), val brand: String = "") {
    /** The letters on its disc when the app has no logo for it: the short name when it fits, else its first letter. */
    val mark: String get() = if (short.length <= 4) short else short.take(1)
    internal val keys: List<String> by lazy { (listOf(name, short) + aka).map(Banks::norm).filter { it.isNotEmpty() }.distinct() }
    /** Its full names only: what a longer typed name ("HDFC Bank Ltd") may start with. */
    internal val names: List<String> by lazy { (listOf(name) + aka).map(Banks::norm).filter { it.length >= 5 } }
}

/** Indian banks first, then the foreign banks with branches in India. Branch-code letters are the published ones. */
object Banks {
    val all: List<Bank> = listOf(
        // Public sector
        Bank("State Bank of India", "SBI", 0xFF1A8FD6, "SBIN", listOf("State Bank", "SBI Card", "YONO"), brand = "madesbi"),
        Bank("Punjab National Bank", "PNB", 0xFFA20E37, "PUNB", brand = "madepnb"),
        Bank("Bank of Baroda", "BoB", 0xFFF15A22, "BARB", listOf("Baroda"), brand = "madebankofbaroda"),
        Bank("Canara Bank", "Canara", 0xFF0073BC, "CNRB", brand = "madecanarabank"),
        Bank("Union Bank of India", "Union", 0xFFD81F26, "UBIN", listOf("Union Bank", "UBI"), brand = "madeunionbank"),
        Bank("Indian Bank", "Indian", 0xFF1B4E9B, "IDIB", brand = "madeindianbank"),
        Bank("Bank of India", "BoI", 0xFF0B4EA2, "BKID", brand = "madebankofindia"),
        Bank("Indian Overseas Bank", "IOB", 0xFF234A9F, "IOBA", brand = "madeiob"),
        Bank("UCO Bank", "UCO", 0xFF00508F, "UCBA", brand = "madeucobank"),
        Bank("Central Bank of India", "CBI", 0xFFB2181E, "CBIN", listOf("Central Bank"), brand = "madecentralbank"),
        Bank("Bank of Maharashtra", "BoM", 0xFF0067B1, "MAHB", listOf("Mahabank"), brand = "madebankofmaharashtra"),
        Bank("Punjab & Sind Bank", "PSB", 0xFF0B7A3E, "PSIB", listOf("Punjab and Sind Bank"), brand = "madepsb"),
        // Private
        Bank("HDFC Bank", "HDFC", 0xFF004C8F, "HDFC", brand = "hdfcbank"),
        Bank("ICICI Bank", "ICICI", 0xFFB02A30, "ICIC", brand = "icicibank"),
        Bank("Axis Bank", "Axis", 0xFF97144D, "UTIB", brand = "axisbank"),
        Bank("Kotak Mahindra Bank", "Kotak", 0xFFED1C24, "KKBK", listOf("Kotak Bank", "Kotak 811"), brand = "madekotak"),
        Bank("IndusInd Bank", "IndusInd", 0xFF98272A, "INDB", brand = "madeindusind"),
        Bank("Yes Bank", "YES", 0xFF00518F, "YESB", brand = "madeyesbank"),
        Bank("IDFC FIRST Bank", "IDFC", 0xFF9C1D26, "IDFB", listOf("IDFC First", "IDFC Bank"), brand = "madeidfcfirst"),
        Bank("IDBI Bank", "IDBI", 0xFF00836C, "IBKL", brand = "madeidbi"),
        Bank("Federal Bank", "Federal", 0xFF004A8F, "FDRL", brand = "madefederalbank"),
        Bank("RBL Bank", "RBL", 0xFF21409A, "RATN", listOf("Ratnakar Bank"), brand = "maderbl"),
        Bank("Bandhan Bank", "Bandhan", 0xFFD7282F, "BDBL", brand = "madebandhan"),
        Bank("South Indian Bank", "SIB", 0xFFC4161C, "SIBL", brand = "madesouthindianbank"),
        Bank("Karur Vysya Bank", "KVB", 0xFF007A4D, "KVBL", brand = "madekvb"),
        Bank("Karnataka Bank", "KBL", 0, "KARB", brand = "madekarnatakabank"),
        Bank("City Union Bank", "CUB", 0, "CIUB", brand = "madecityunion"),
        Bank("Tamilnad Mercantile Bank", "TMB", 0, "TMBL", brand = "madetmb"),
        Bank("DCB Bank", "DCB", 0, "DCBL", brand = "madedcb"),
        Bank("Jammu & Kashmir Bank", "J&K", 0, "JAKA", listOf("Jammu and Kashmir Bank", "JK Bank"), brand = "madejkbank"),
        Bank("CSB Bank", "CSB", 0, "CSBK", listOf("Catholic Syrian Bank"), brand = "madecsb"),
        Bank("Dhanlaxmi Bank", "DLB", 0, "DLXB", listOf("Dhanlakshmi Bank"), brand = "madedhanlaxmi"),
        Bank("Nainital Bank", "NTB", 0, "NTBL", brand = "madenainital"),
        // Small finance and payments banks
        Bank("AU Small Finance Bank", "AU", 0xFF6C2C8E, "AUBL", listOf("AU Bank"), brand = "madeaubank"),
        Bank("Ujjivan Small Finance Bank", "Ujjivan", 0xFF00A19B, "UJVN", listOf("Ujjivan Bank"), brand = "madeujjivan"),
        Bank("Equitas Small Finance Bank", "Equitas", 0, "ESFB", listOf("Equitas Bank"), brand = "madeequitas"),
        Bank("Jana Small Finance Bank", "Jana", 0, "JSFB", listOf("Jana Bank"), brand = "madejana"),
        Bank("ESAF Small Finance Bank", "ESAF", 0, "ESMF", listOf("ESAF Bank"), brand = "madeesaf"),
        Bank("Utkarsh Small Finance Bank", "Utkarsh", 0, "UTKS", listOf("Utkarsh Bank"), brand = "madeutkarsh"),
        Bank("Suryoday Small Finance Bank", "Suryoday", 0, "SURY", listOf("Suryoday Bank"), brand = "madesuryoday"),
        Bank("Capital Small Finance Bank", "Capital", 0, "CLBL", brand = "madecapitalsfb"),
        Bank("Unity Small Finance Bank", "Unity", 0, "UNBA", listOf("Unity Bank"), brand = "madeunitysfb"),
        Bank("Paytm Payments Bank", "Paytm", 0xFF00BAF2, "PYTM", listOf("Paytm Bank"), "paytm"),
        Bank("Airtel Payments Bank", "Airtel", 0xFFE40000, "AIRP", listOf("Airtel Bank"), "airtel"),
        Bank("India Post Payments Bank", "IPPB", 0xFFC8102E, "IPOS", listOf("India Post", "Post Office"), brand = "madeippb"),
        Bank("Jio Payments Bank", "Jio", 0xFF0F3CC9, "JIOP", listOf("Jio Bank"), "madejiofinance"),
        Bank("Fino Payments Bank", "Fino", 0, "FINO", listOf("Fino Bank"), brand = "madefino"),
        Bank("NSDL Payments Bank", "NSDL", 0, "NSPB", brand = "madensdl"),
        // Co-operative
        Bank("Saraswat Bank", "Saraswat", 0, "SRCB", listOf("Saraswat Co-operative Bank"), brand = "madesaraswat"),
        Bank("Cosmos Bank", "Cosmos", 0, "COSB", listOf("Cosmos Co-operative Bank"), brand = "madecosmos"),
        Bank("NKGSB Bank", "NKGSB", 0, "NKGS", listOf("NKGSB Co-operative Bank"), brand = "madenkgsb"),
        // Foreign banks with branches in India
        Bank("HSBC", "HSBC", 0xFFDB0011, "HSBC", listOf("HSBC India", "HSBC Bank", "Hongkong and Shanghai Banking Corporation"), "hsbc"),
        Bank("Standard Chartered", "SC", 0xFF0473EA, "SCBL", listOf("Standard Chartered Bank", "StanChart"), brand = "madestandardchartered"),
        Bank("Citibank", "Citi", 0xFF003B70, "CITI", listOf("Citi Bank"), brand = "madeciti"),
        Bank("DBS Bank", "DBS", 0xFFE1251B, "DBSS", listOf("DBS Bank India", "Digibank", "Development Bank of Singapore"), brand = "madedbs"),
        Bank("Deutsche Bank", "DB", 0xFF0018A8, "DEUT", brand = "deutschebank"),
        Bank("Barclays", "Barclays", 0xFF00AEEF, "BARC", listOf("Barclays Bank"), "barclays"),
        Bank("Bank of America", "BofA", 0xFF012169, "BOFA", brand = "bankofamerica"),
        Bank("JPMorgan Chase", "Chase", 0xFF117ACA, "CHAS", listOf("JP Morgan", "J.P. Morgan", "JP Morgan Chase Bank"), "chase"),
        Bank("BNP Paribas", "BNP", 0xFF00915A, "BNPA", brand = "madebnpparibas"),
        Bank("Societe Generale", "SG", 0xFFE9041E, "SOGE", listOf("SocGen"), brand = "madesocietegenerale"),
        Bank("ANZ", "ANZ", 0xFF007DBA, "ANZB", listOf("Australia and New Zealand Banking Group", "ANZ Bank"), brand = "madeanz"),
        Bank("MUFG Bank", "MUFG", 0, "BOTM", brand = "mademufg"),
        Bank("Mizuho Bank", "Mizuho", 0, "MHCB", brand = "mademizuho"),
        Bank("SMBC", "SMBC", 0, "SMBC", listOf("Sumitomo Mitsui Banking Corporation"), brand = "madesmbc"),
        Bank("Credit Agricole", "CA", 0, "CRLY", listOf("Credit Agricole CIB"), brand = "madecreditagricole"),
        Bank("Emirates NBD", "ENBD", 0, "EBIL", listOf("Emirates NBD Bank"), brand = "madeemiratesnbd"),
        Bank("Doha Bank", "Doha", 0, "DOHB", brand = "madedohabank"),
        Bank("Qatar National Bank", "QNB", 0, "QNBA", brand = "madeqnb"),
        Bank("Shinhan Bank", "Shinhan", 0, "SHBK", brand = "madeshinhan"),
        Bank("Woori Bank", "Woori", 0, "HVBK", brand = "madewoori"),
        Bank("SBM Bank India", "SBM", 0, "STCB", listOf("SBM Bank"), brand = "madesbm"),
        Bank("Bank of Ceylon", "BoC", 0, "BCEY", brand = "madebankofceylon"),
        // An issuer of cards in India, without accounts or branch codes.
        Bank("American Express", "Amex", 0xFF2E77BC, "", brand = "madeamexbank"),
    )

    /** The banks offered before anything is typed. */
    private val common = listOf("SBIN", "HDFC", "ICIC", "UTIB", "KKBK", "PUNB", "BARB", "CNRB", "IDFB", "INDB")

    private val byCode: Map<String, Bank> by lazy { all.filter { it.ifsc.isNotEmpty() }.associateBy { it.ifsc } }

    fun byIfsc(letters: String): Bank? = byCode[letters.uppercase()]

    internal fun norm(text: String) = text.lowercase().filter { it.isLetterOrDigit() }

    /** The bank a typed name means: its name, short name or another name for it, with or without "Ltd" and the like after. */
    fun find(name: String): Bank? {
        val n = norm(name)
        if (n.isEmpty()) return null
        all.firstOrNull { n in it.keys }?.let { return it }
        return all.flatMap { b -> b.names.filter { n.startsWith(it) }.map { it to b } }.maxByOrNull { it.first.length }?.second
    }

    /** Banks for a name being typed: those that start with it, then those that contain it. */
    fun search(query: String, limit: Int = 8): List<Bank> {
        val q = norm(query)
        if (q.isEmpty()) return common.mapNotNull(::byIfsc)
        val starts = all.filter { b -> b.keys.any { it.startsWith(q) } }
        val contains = all.filter { b -> b !in starts && b.keys.any { q in it } }
        return (starts + contains).take(limit)
    }
}
