package com.cleanersms.blocklist

/** Where an import list came from. */
enum class ImportSource { PHONE, PASTE, FILE }

/** Why an import source couldn't be read. */
enum class ImportFailure { NOT_DEFAULT_SMS, PERMISSION, UNAVAILABLE, FILE_UNREADABLE, FILE_TOO_LARGE }

/** The import sheet's current page. */
sealed interface BlockListImportUi {
    data object Hidden : BlockListImportUi
    data object Options : BlockListImportUi
    data class Paste(
        val text: String = "",
        val plan: BlockListImport.Plan = BlockListImport.Plan(emptyList(), 0, 0, 0),
    ) : BlockListImportUi

    data class Review(
        val source: ImportSource,
        val loading: Boolean = false,
        val parsed: ParsedBlockList? = null,
        val plan: BlockListImport.Plan? = null,
        val failure: ImportFailure? = null,
    ) : BlockListImportUi
}
