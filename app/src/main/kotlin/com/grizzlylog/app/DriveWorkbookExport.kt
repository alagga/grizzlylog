package com.grizzlylog.app

import com.grizzlylog.core.SpreadsheetLink
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.io.ByteArrayOutputStream

class DriveExportFailure(val status:Int):Exception("Drive export HTTP "+status)
class DuplicateWorkbookException:Exception("Workbook already imported")

/** Official Google export; only explicit, read-only requests, never token persistence,
 * redirects, archive reconstruction or remote mutation. */
object DriveWorkbookExport {
    const val SCOPE="https://www.googleapis.com/auth/drive.readonly"
    const val MIME="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    private const val LIMIT=10_000_000
    fun download(id:String,token:String):ByteArray {
        require(SpreadsheetLink.parse(id)==id && !WorkbookStore.isNative(id))
        val conn=URL("https://www.googleapis.com/drive/v3/files/"+id+"/export?mimeType="+URLEncoder.encode(MIME,"UTF-8")).openConnection() as HttpURLConnection
        conn.requestMethod="GET";conn.instanceFollowRedirects=false
        conn.connectTimeout=15000;conn.readTimeout=60000
        conn.setRequestProperty("Authorization","Bearer "+token)
        conn.setRequestProperty("Accept",MIME)
        try {
            val status=conn.responseCode
            if(status!=200) throw DriveExportFailure(status)
            require(conn.contentLength<=LIMIT)
            return conn.inputStream.use { input->
                val out=ByteArrayOutputStream();val buffer=ByteArray(8192)
                while(true) {
                    if(Thread.currentThread().isInterrupted) throw InterruptedException()
                    val n=input.read(buffer);if(n<0) break
                    require(out.size()+n<=LIMIT);out.write(buffer,0,n)
                }
                out.toByteArray().also { require(it.size in 1..LIMIT) }
            }
        } finally { conn.disconnect() }
    }
}
