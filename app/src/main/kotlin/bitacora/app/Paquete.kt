package bitacora.app

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

/** Le presta al instalador de Android la versión nueva ya bajada. Solo ese archivo, solo para leer y solo a quien recibe el permiso. */
class Paquete : ContentProvider() {
    private fun archivo() = File(context!!.cacheDir, Version.APK)
    override fun onCreate() = true
    override fun getType(uri: Uri) = TIPO
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (uri.path != "/${Version.APK}" || mode != "r") throw FileNotFoundException()
        return ParcelFileDescriptor.open(archivo(), ParcelFileDescriptor.MODE_READ_ONLY)
    }
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val cols = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(cols).apply { addRow(cols.map { when (it) { OpenableColumns.DISPLAY_NAME -> Version.APK; OpenableColumns.SIZE -> archivo().length(); else -> null } }) }
    }
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    companion object { const val TIPO = "application/vnd.android.package-archive"; fun uri(paquete: String): Uri = Uri.parse("content://$paquete.paquete/${Version.APK}") }
}
