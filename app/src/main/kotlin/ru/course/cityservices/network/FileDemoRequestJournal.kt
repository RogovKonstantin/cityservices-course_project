package ru.course.cityservices.network

import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import kotlin.time.Instant

class FileDemoRequestJournal(file: File) : DemoRequestJournal {
    private val snapshot = AtomicFile(file)

    override fun load(): List<RequestDto>? {
        val bytes = try {
            snapshot.readFully()
        } catch (_: FileNotFoundException) {
            return null
        }
        try {
            val rows = JSONArray(bytes.toString(Charsets.UTF_8))
            return List(rows.length()) { index ->
                val row = rows.getJSONObject(index)
                RequestDto(
                    id = row.getLong("id"),
                    clientRequestId = row.getString("clientRequestId"),
                    userId = row.getLong("userId"),
                    serviceId = row.getLong("serviceId"),
                    status = row.getString("status"),
                    comment = row.getString("comment"),
                    address = row.getString("address"),
                    createdAt = Instant.fromEpochMilliseconds(row.getLong("createdAt")),
                )
            }
        } catch (failure: JSONException) {
            throw IOException("Не удалось прочитать данные демосервера", failure)
        }
    }

    override fun save(requests: List<RequestDto>) {
        val rows = JSONArray()
        requests.forEach { request ->
            rows.put(
                JSONObject()
                    .put("id", request.id)
                    .put("clientRequestId", request.clientRequestId)
                    .put("userId", request.userId)
                    .put("serviceId", request.serviceId)
                    .put("status", request.status)
                    .put("comment", request.comment)
                    .put("address", request.address)
                    .put("createdAt", request.createdAt.toEpochMilliseconds())
            )
        }
        val output = snapshot.startWrite()
        try {
            output.write(rows.toString().toByteArray(Charsets.UTF_8))
            snapshot.finishWrite(output)
        } catch (failure: IOException) {
            snapshot.failWrite(output)
            throw failure
        }
    }
}
