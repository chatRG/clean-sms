package com.cleanersms.blocklist

import android.content.Context
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.provider.BlockedNumberContract
import android.util.Log
import com.cleanersms.DefaultSmsHelper
import java.io.IOException

/** Why the phone's shared blocked-number list couldn't be read. */
enum class SystemListFailure { NOT_DEFAULT_SMS, PERMISSION, UNAVAILABLE }

sealed interface SystemListResult {
    data class Read(val entries: List<String>) : SystemListResult
    data class Failed(val reason: SystemListFailure) : SystemListResult
}

/**
 * Reads Android's shared blocked-number list, where apps that use [BlockedNumberContract] keep the
 * numbers they block. Only the default SMS app can read it. This never writes to the provider:
 * importing here only adds the numbers to Cleaner SMS's own blocked rules.
 */
object SystemBlockList {
    private const val TAG = "BlockListImport"
    private val projection = arrayOf(
        BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER,
        BlockedNumberContract.BlockedNumbers.COLUMN_E164_NUMBER,
    )

    /** Blocking: call off the main thread. */
    fun read(context: Context): SystemListResult {
        if (!DefaultSmsHelper.isDefaultSmsApp(context)) return SystemListResult.Failed(SystemListFailure.NOT_DEFAULT_SMS)
        return try {
            val entries = ArrayList<String>()
            val cursor = context.contentResolver.query(
                BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                projection,
                null,
                null,
                null,
            ) ?: return SystemListResult.Failed(SystemListFailure.UNAVAILABLE)
            cursor.use { c ->
                val original = c.getColumnIndex(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER)
                val e164 = c.getColumnIndex(BlockedNumberContract.BlockedNumbers.COLUMN_E164_NUMBER)
                while (c.moveToNext()) {
                    val number = (if (e164 >= 0) c.getString(e164) else null)?.takeIf { it.isNotBlank() }
                        ?: (if (original >= 0) c.getString(original) else null)
                    if (!number.isNullOrBlank()) entries += number
                }
            }
            SystemListResult.Read(entries)
        } catch (e: SecurityException) {
            Log.w(TAG, "Blocked numbers not readable: ${e.javaClass.simpleName}")
            SystemListResult.Failed(SystemListFailure.PERMISSION)
        } catch (e: SQLiteException) {
            Log.w(TAG, "Blocked numbers unavailable: ${e.javaClass.simpleName}")
            SystemListResult.Failed(SystemListFailure.UNAVAILABLE)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Blocked numbers unavailable: ${e.javaClass.simpleName}")
            SystemListResult.Failed(SystemListFailure.UNAVAILABLE)
        } catch (e: UnsupportedOperationException) {
            Log.w(TAG, "Blocked numbers unavailable: ${e.javaClass.simpleName}")
            SystemListResult.Failed(SystemListFailure.UNAVAILABLE)
        }
    }
}

enum class FileReadFailure { UNREADABLE, TOO_LARGE }

sealed interface FileReadResult {
    data class Text(val text: String) : FileReadResult
    data class Failed(val reason: FileReadFailure) : FileReadResult
}

/** Reads a text or CSV file picked through the system file picker. */
object BlockListFile {
    const val MAX_BYTES = 1_048_576

    /** Reads at most [MAX_BYTES] as UTF-8; larger files are refused rather than cut mid-entry. Blocking. */
    fun read(context: Context, uri: Uri): FileReadResult {
        return try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return FileReadResult.Failed(FileReadFailure.UNREADABLE)
            stream.use { input ->
                val buffer = ByteArray(MAX_BYTES + 1)
                var total = 0
                while (total < buffer.size) {
                    val read = input.read(buffer, total, buffer.size - total)
                    if (read < 0) break
                    total += read
                }
                if (total > MAX_BYTES) FileReadResult.Failed(FileReadFailure.TOO_LARGE)
                else FileReadResult.Text(String(buffer, 0, total, Charsets.UTF_8))
            }
        } catch (e: IOException) {
            Log.w("BlockListImport", "File not readable: ${e.javaClass.simpleName}")
            FileReadResult.Failed(FileReadFailure.UNREADABLE)
        } catch (e: SecurityException) {
            Log.w("BlockListImport", "File not readable: ${e.javaClass.simpleName}")
            FileReadResult.Failed(FileReadFailure.UNREADABLE)
        } catch (e: IllegalArgumentException) {
            Log.w("BlockListImport", "File not readable: ${e.javaClass.simpleName}")
            FileReadResult.Failed(FileReadFailure.UNREADABLE)
        } catch (e: UnsupportedOperationException) {
            Log.w("BlockListImport", "File not readable: ${e.javaClass.simpleName}")
            FileReadResult.Failed(FileReadFailure.UNREADABLE)
        }
    }
}
