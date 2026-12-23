package pt.jindungo.radio

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.util.Locale

object LocalLibrary {
    data class Track(val uri: Uri,val name: String)
    private val extensions = setOf("mp3","m4a","aac","flac","ogg","opus","wav","amr","aiff")
    fun isAudio(name: String,mime: String?): Boolean =
        mime?.startsWith("audio/") == true || (mime == null || mime == "application/octet-stream") &&
            name.substringAfterLast('.', "").lowercase(Locale.ROOT) in extensions
    fun cleanTitle(name: String): String =
        if(name.substringAfterLast('.', "").lowercase(Locale.ROOT) in extensions) name.substringBeforeLast('.') else name
    fun compareNames(a: String,b: String): Int {
        val pattern = Regex("[0-9]+|[^0-9]+")
        val aa = pattern.findAll(a.lowercase(Locale.ROOT)).map { it.value }.toList()
        val bb = pattern.findAll(b.lowercase(Locale.ROOT)).map { it.value }.toList()
        for(i in 0 until minOf(aa.size,bb.size)) {
            val x = aa[i]; val y = bb[i]
            val nx = x.toLongOrNull(); val ny = y.toLongOrNull()
            val cmp = if(nx != null && ny != null) nx.compareTo(ny) else x.compareTo(y)
            if(cmp != 0) return cmp
        }
        return aa.size.compareTo(bb.size).takeIf { it != 0 } ?: a.compareTo(b)
    }
    fun fileTrack(resolver: ContentResolver,uri: Uri): Track? = runCatching {
        val name = resolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)
            ?.use { if(it.moveToFirst()) it.getString(0) else null } ?: return null
        if(isAudio(name,resolver.getType(uri))) Track(uri,name) else null
    }.getOrNull()
    fun folderTracks(resolver: ContentResolver,tree: Uri): List<Track> {
        val id = DocumentsContract.getTreeDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree,id)
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE)
        val result = mutableListOf<Track>()
        val cursor = resolver.query(children,columns,null,null,null) ?: error("No folder cursor")
        cursor.use {
            while(it.moveToNext()) {
                if(Thread.currentThread().isInterrupted) error("Scan cancelled")
                val name = it.getString(1) ?: continue
                val mime = it.getString(2)
                if(mime != DocumentsContract.Document.MIME_TYPE_DIR && isAudio(name,mime))
                    result.add(Track(DocumentsContract.buildDocumentUriUsingTree(tree,it.getString(0)),name))
            }
        }
        return result.distinctBy { it.uri }
    }
}
