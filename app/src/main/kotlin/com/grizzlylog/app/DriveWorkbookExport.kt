package com.grizzlylog.app

import com.grizzlylog.core.SpreadsheetLink
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.io.ByteArrayOutputStream

enum class DriveExportReason(val code:String,val message:Int) {
    API_DISABLED("api_disabled",R.string.xlsx_drive_api_disabled),
    SCOPE("scope",R.string.xlsx_drive_scope),
    RESTRICTED("restricted",R.string.xlsx_drive_restricted),
    LIMIT("limit",R.string.xlsx_drive_limit),
    OTHER("other",R.string.xlsx_google_failed)
}
class DriveExportFailure(val status:Int,val reason:DriveExportReason=DriveExportReason.OTHER):Exception("Drive export HTTP "+status)
class ManualExportMismatch:Exception("Outgoing workbook does not match the connected plan")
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
            if(status!=200) {
                val reason=runCatching {
                    val bytes=conn.errorStream?.use { input->
                        val out=ByteArrayOutputStream();val buffer=ByteArray(1024)
                        while(out.size()<16_384) {
                            val n=input.read(buffer,0,minOf(buffer.size,16_384-out.size()));if(n<=0) break;out.write(buffer,0,n)
                        }
                        out.toByteArray()
                    } ?: byteArrayOf()
                    val error=org.json.JSONObject(bytes.toString(Charsets.UTF_8)).optJSONObject("error")
                    val reasons=mutableSetOf<String>()
                    for(key in listOf("errors","details")) {
                        val arr=error?.optJSONArray(key)
                        for(i in 0 until (arr?.length() ?: 0)) arr?.optJSONObject(i)?.optString("reason")?.let(reasons::add)
                    }
                    when {
                        reasons.any { it in setOf("SERVICE_DISABLED","accessNotConfigured") } -> DriveExportReason.API_DISABLED
                        reasons.any { it in setOf("ACCESS_TOKEN_SCOPE_INSUFFICIENT","insufficientPermissions","insufficientAuthenticationScopes") } -> DriveExportReason.SCOPE
                        reasons.any { it in setOf("downloadRestrictedForRevision","cannotDownloadFile","domainPolicy","fileNotDownloadable","download_restricted") } -> DriveExportReason.RESTRICTED
                        reasons.any { it in setOf("exportSizeLimitExceeded","downloadSizeLimitExceeded") } -> DriveExportReason.LIMIT
                        else -> DriveExportReason.OTHER
                    }
                }.getOrDefault(DriveExportReason.OTHER)
                throw DriveExportFailure(status,reason)
            }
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
