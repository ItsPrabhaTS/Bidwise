package com.prabh.ipotracker.domain.model

import java.time.Instant

/** The registrars that run Indian IPO allotment, and where each publishes its status page. */
enum class Registrar(
    val displayName: String,
    val portalUrl: String,
    private val pattern: Regex,
    /** Set when the app can fill in this registrar's page in-app and read the result. */
    val inAppPage: InAppPage? = null,
) {
    KFIN(
        displayName = "KFin Technologies",
        portalUrl = "https://ipostatus.kfintech.com/",
        pattern = Regex("(?i)kfin|karvy"),
    ),
    MUFG_INTIME(
        displayName = "MUFG Intime",
        portalUrl = "https://in.mpms.mufg.com/Initial_Offer/public-issues.html",
        pattern = Regex("(?i)link\\s*intime|mufg"),
        // The page shows a CAPTCHA box, but its search no longer checks it.
        inAppPage = InAppPage("https://in.mpms.mufg.com/Initial_Offer/public-issues.html", needsCaptcha = false),
    ),
    BIGSHARE(
        displayName = "Bigshare Services",
        portalUrl = "https://ipo.bigshareonline.com/IPO_Status.html",
        pattern = Regex("(?i)big\\s*share"),
    ),
    CAMEO(
        displayName = "Cameo Corporate Services",
        portalUrl = "https://ipo.cameoindia.com/",
        pattern = Regex("(?i)cameo"),
        inAppPage = InAppPage("https://ipostatus1.cameoindia.com/", needsCaptcha = true),
    ),
    MAASHITLA(
        displayName = "Maashitla Securities",
        portalUrl = "https://maashitla.com/allotment-status/public-issues",
        pattern = Regex("(?i)maashitla"),
    ),
    SKYLINE(
        displayName = "Skyline Financial Services",
        portalUrl = "https://www.skylinerta.com/ipo.php",
        pattern = Regex("(?i)skyline"),
        inAppPage = InAppPage("https://www.skylinerta.com/ipo.php", needsCaptcha = false),
    ),
    PURVA(
        displayName = "Purva Sharegistry",
        portalUrl = "https://www.purvashare.com/investor-service/ipo-query",
        pattern = Regex("(?i)purva"),
        inAppPage = InAppPage("https://www.purvashare.com/investor-service/ipo-query", needsCaptcha = false),
    ),
    INTEGRATED(
        displayName = "Integrated Registry",
        // No public allotment page at the moment; ipo.integratedregistry.in is a staff login.
        portalUrl = "https://www.integratedregistry.in/",
        pattern = Regex("(?i)integrated"),
    ),
    MAS_SERVICES(
        displayName = "MAS Services",
        // Shows whichever issue is currently open for checking, with a PAN search link.
        portalUrl = "https://www.masserv.com/opt.asp",
        // Matches "Mas Services Limited" without matching "Maashitla".
        pattern = Regex("(?i)\\bmas\\s+serv"),
        inAppPage = InAppPage("https://www.masserv.com/opt.asp", needsCaptcha = false),
    );

    companion object {
        /** Best-effort match of the exchange's registrar name; null when unrecognised. */
        fun identify(registrarName: String?): Registrar? {
            if (registrarName.isNullOrBlank()) return null
            return entries.firstOrNull { it.pattern.containsMatchIn(registrarName) }
        }
    }
}

/** A registrar status page the app opens in-app, fills in for each PAN and reads. */
data class InAppPage(
    val url: String,
    /** The user has to type a CAPTCHA before the page answers. */
    val needsCaptcha: Boolean,
)

/** Permanent Account Number rules. */
object PanNumber {

    /** Five letters, four digits, one letter. */
    private val FORMAT = Regex("^[A-Z]{3}[ABCFGHJLPT][A-Z][0-9]{4}[A-Z]$")

    const val LENGTH = 10

    fun normalize(raw: String): String = raw.filterNot(Char::isWhitespace).uppercase()

    fun isValid(pan: String): Boolean = FORMAT.matches(pan)

    /** `AB•••••34F` - enough to tell saved PANs apart without putting one on screen. */
    fun mask(pan: String): String =
        if (pan.length == LENGTH) pan.take(2) + "•".repeat(5) + pan.takeLast(3) else pan
}

/** A PAN the user checks allotment for - theirs or a family member's. */
data class SavedPan(
    val pan: String,
    /** Who the PAN belongs to ("Self", "Mom"). */
    val label: String,
    val addedAt: Instant,
) {
    val masked: String get() = PanNumber.mask(pan)
    val displayName: String get() = label.ifBlank { masked }
}

/** An issue as a registrar's status page knows it: its own id, and its own spelling. */
data class RegistrarIssue(
    val registrar: Registrar,
    val id: String,
    val name: String,
)

/** How allotment can be checked for one issue. */
sealed interface AllotmentLookup {

    /** The registrar answers PAN queries directly, so every saved PAN can be checked. */
    data class Automatic(val issue: RegistrarIssue) : AllotmentLookup

    /** The registrar can be queried, but does not list this issue. */
    data class NotYetPublished(val registrar: Registrar) : AllotmentLookup

    /**
     * The registrar's own page, opened in the app with the issue and each PAN filled in. The user
     * types the CAPTCHA where there is one, and the app reads the result off the page.
     */
    data class InApp(val registrar: Registrar, val page: InAppPage) : AllotmentLookup

    /** No way to check from the app: the registrar is unsupported, or not known at all. */
    data class PortalOnly(val registrar: Registrar?) : AllotmentLookup
}

/** One application on record with the registrar. */
data class AllotmentApplication(
    val applicantName: String?,
    val category: String?,
    val sharesApplied: Long?,
    /** Null when the registrar answered with something other than a share count. */
    val sharesAllotted: Long?,
    /** The registrar's own wording, kept when [sharesAllotted] could not be read. */
    val remark: String? = null,
)

sealed interface AllotmentResult {

    /** The registrar has no application under this PAN for the issue. */
    data object NoApplication : AllotmentResult

    /** One or more applications on record. */
    data class Applied(val applications: List<AllotmentApplication>) : AllotmentResult {

        val sharesAllotted: Long get() = applications.sumOf { it.sharesAllotted ?: 0L }

        val isAllotted: Boolean get() = sharesAllotted > 0

        /** True when no application's allotment could be read, so "not allotted" is unsafe. */
        val isUnclear: Boolean get() = !isAllotted && applications.all { it.sharesAllotted == null }
    }
}
