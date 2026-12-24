package com.portal.tv.extensions

import com.portal.tv.R
import com.portal.tv.text.str

/** What is known about an APK once it has been downloaded, read from the file itself and not from what anyone claims. */
data class ArchiveFacts(
    val packageName: String,
    val versionCode: Long,
    /** Who signed it, in the form [ExtensionAccess.combineSigners] gives; null if it can't be told. */
    val signer: String?,
    /** Every certificate in its signing history (a key it has rotated away from still counts), one hash each. */
    val signers: Set<String> = emptySet(),
    /** What its extension file asks for, or null if there is no extension file or it can't be read. */
    val capabilities: Set<String>?,
    /** Capabilities it asks for that this Portal doesn't know. */
    val unknownCapabilities: Set<String>
)

/** The same extension as it is installed on this TV now. */
data class InstalledFacts(val versionCode: Long, val signer: String?, val signers: Set<String> = emptySet())

/**
 * Every check made before a catalog extension is installed, without Android so each can be tested. Each returns the reason
 * in words for the person, or null when the check passes. Nothing here trusts the catalog alone: the catalog says what
 * the file should be, and the file is checked to be that.
 */
object CatalogInstallChecks {

    /** Before anything is downloaded: is there something to install, and is it allowed? */
    fun start(
        catalog: Catalog, entry: CatalogEntry, installed: InstalledFacts?, nowMs: Long = System.currentTimeMillis()
    ): Pair<CatalogVersion?, String?> {
        if (CatalogLabels.expired(catalog, nowMs)) {
            return null to str(R.string.catalog_hasnt_been_updated_for_while)
        }
        // Withdrawn by package, or by any key the listing or the installed app has ever been signed with.
        val keys = listOf(entry.signer) + installed?.signers.orEmpty() + listOfNotNull(installed?.signer)
        CatalogRules.revocationBySigners(catalog, entry.packageName, null, keys)?.let {
            return null to str(R.string.extension_has_been_withdrawn_from_catalog, it.reason)
        }
        val version = CatalogRules.best(catalog, entry)
            ?: return null to str(R.string.there_isnt_version_portal_can_install)
        if (installed != null) {
            // An installed app whose signer can't be read can't be shown to be the listed one: refuse rather than assume.
            if (installed.signer == null) return null to str(R.string.portal_cant_tell_who_signed_app_on_tv_2)
            if (installed.signer != entry.signer) {
                return null to str(R.string.app_on_tv_signed_by_someone_else_isnt)
            }
            if (installed.versionCode >= version.versionCode) return null to str(R.string.you_already_have_newest_version)
        }
        return version to null
    }

    /** The downloaded file is the size and has the checksum the catalog gives. */
    fun file(version: CatalogVersion, actualSize: Long, actualSha256: String): String? = when {
        actualSize != version.sizeBytes -> str(R.string.download_incomplete_or_isnt_file_listed)
        !actualSha256.equals(version.sha256, ignoreCase = true) -> str(R.string.download_didnt_match_its_checksum_thrown)
        else -> null
    }

    /** The file, opened, is the extension the catalog says, signed by who the catalog says, asking for no more than listed. */
    fun archive(catalog: Catalog, entry: CatalogEntry, version: CatalogVersion, archive: ArchiveFacts, installed: InstalledFacts?): String? {
        if (archive.packageName != entry.packageName) return str(R.string.download_different_app_from_one_listed)
        if (archive.versionCode != version.versionCode) return str(R.string.download_different_version_from_one)
        if (archive.signer == null) return str(R.string.download_isnt_signed)
        if (archive.signer != entry.signer) return str(R.string.download_isnt_signed_by_person_catalog)
        CatalogRules.revocationBySigners(catalog, archive.packageName, archive.versionCode, archive.signers + listOfNotNull(archive.signer))?.let {
            return str(R.string.version_has_been_withdrawn_from_catalog, it.reason)
        }
        if (installed != null) {
            if (installed.signer == null) return str(R.string.portal_cant_tell_who_signed_app_on_tv)
            if (installed.signer != archive.signer) return str(R.string.app_on_tv_signed_by_someone_else_cant)
            if (archive.versionCode <= installed.versionCode) return str(R.string.download_isnt_newer_than_what_installed)
        }
        val capabilities = archive.capabilities ?: return str(R.string.download_isnt_portal_extension_or_its)
        val extra = CatalogRules.undeclared(entry, capabilities) + archive.unknownCapabilities
        if (extra.isNotEmpty()) return str(R.string.download_asks_for_more_than_catalog_lists, extra.joinToString(", "))
        return null
    }
}
