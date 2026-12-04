package com.carlink.app.duke.garage

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import com.carlink.app.R
import java.io.File
import java.io.IOException
import java.util.UUID

internal enum class GarageKind(val label: Int) {
    PRESSURE(R.string.carlink_duke_pressure), RAIN(R.string.carlink_duke_rain),
    WASH(R.string.carlink_duke_wash), CHAIN_DONE(R.string.carlink_duke_chain_done),
    PART(R.string.carlink_duke_parts), WARNING(R.string.carlink_duke_warnings)
}

internal data class GarageEntry(
    val kind: GarageKind,
    val id: String = UUID.randomUUID().toString(),
    val time: Long = System.currentTimeMillis(),
    val title: String = "",
    val reference: String = "",
    val size: String = "",
    val note: String = "",
    val front: Double? = null,
    val rear: Double? = null,
    val photoMime: String? = null,
    val frontBle: Boolean = false,
    val rearBle: Boolean = false,
)

internal fun coldBar(input: String): Double? =
    input.trim().replace(',', '.').takeIf { it.matches(Regex("""\d{1,2}(\.\d{1,3})?""")) }?.toDoubleOrNull()

/** Records arrive newest first. One completed service acknowledges all preceding wet events. */
internal fun pendingChain(entries: List<GarageEntry>): GarageEntry? =
    entries.firstOrNull { it.kind == GarageKind.RAIN || it.kind == GarageKind.WASH || it.kind == GarageKind.CHAIN_DONE }
        ?.takeUnless { it.kind == GarageKind.CHAIN_DONE }

/** Main-process store. Only app-private copies of selected photos are ever changed. */
internal class GarageStore(private val app: Context) : SQLiteOpenHelper(app, "duke-garage.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE entry (
            id TEXT NOT NULL UNIQUE, kind TEXT NOT NULL, time INTEGER NOT NULL,
            title TEXT NOT NULL, reference TEXT NOT NULL, size TEXT NOT NULL, note TEXT NOT NULL,
            front REAL, rear REAL, photoMime TEXT, frontBle INTEGER NOT NULL, rearBle INTEGER NOT NULL
        )""")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) =
        error("Unsupported garage schema upgrade: $oldVersion to $newVersion")

    fun entries(): List<GarageEntry> =
        readableDatabase.rawQuery("""SELECT kind,id,time,title,reference,size,note,front,rear,photoMime,frontBle,rearBle
            FROM entry ORDER BY time DESC, rowid DESC""", null).use { c ->
            buildList {
                while (c.moveToNext()) add(GarageEntry(
                    kind = GarageKind.valueOf(c.getString(0)), id = c.getString(1), time = c.getLong(2),
                    title = c.getString(3), reference = c.getString(4), size = c.getString(5), note = c.getString(6),
                    front = if (c.isNull(7)) null else c.getDouble(7), rear = if (c.isNull(8)) null else c.getDouble(8),
                    photoMime = c.getString(9), frontBle = c.getInt(10) != 0, rearBle = c.getInt(11) != 0,
                ))
            }
        }

    fun photo(id: String): File = File(File(app.filesDir, "duke-photos"), UUID.fromString(id).toString())

    fun add(entry: GarageEntry, source: Uri? = null) {
        if (entry.kind == GarageKind.PRESSURE) require(listOf(entry.front, entry.rear).all { it != null && it.isFinite() && it >= 0 })
        val destination = photo(entry.id)
        val db = writableDatabase
        db.beginTransaction()
        var copied = false
        try {
            // A restored form can retry the same submission after Android recreates the activity.
            if (db.rawQuery("SELECT 1 FROM entry WHERE id=?", arrayOf(entry.id)).use { it.moveToFirst() }) return
            val resolver = app.contentResolver
            val mime = source?.let {
                require(it.scheme == "content")
                val type = resolver.getType(it) ?: "image/*"
                require(type.startsWith("image/"))
                destination.parentFile?.mkdirs()
                val input = resolver.openInputStream(it) ?: throw IOException("Photo unavailable")
                copied = true
                input.use { from -> destination.outputStream().use { to -> check(from.copyTo(to) > 0) } }
                type
            }
            db.insertOrThrow("entry", null, ContentValues().apply {
                put("kind", entry.kind.name)
                put("id", entry.id)
                put("time", entry.time)
                put("title", entry.title)
                put("reference", entry.reference)
                put("size", entry.size)
                put("note", entry.note)
                put("front", entry.front)
                put("rear", entry.rear)
                put("photoMime", mime)
                put("frontBle", entry.frontBle)
                put("rearBle", entry.rearBle)
            })
            db.setTransactionSuccessful()
        } catch (e: Exception) {
            if (copied) destination.delete()
            throw e
        } finally {
            db.endTransaction()
        }
    }

    fun remove(entry: GarageEntry) {
        writableDatabase.delete("entry", "id=?", arrayOf(entry.id))
        photo(entry.id).delete()
    }
}
