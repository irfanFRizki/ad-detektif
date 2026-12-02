package id.irfan.addetektif

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Ev(val id: Long, val ts: Long, val pkg: String, val label: String, val src: String, val detail: String)
data class Sum(val pkg: String, val label: String, val src: String, val n: Int, val last: Long)

class AdDb private constructor(ctx: Context) : SQLiteOpenHelper(ctx.applicationContext, "ad.db", null, 1) {
    companion object {
        @Volatile private var inst: AdDb? = null
        fun get(ctx: Context): AdDb = inst ?: synchronized(this) {
            inst ?: AdDb(ctx).also { inst = it }
        }
    }

    private var inserts = 0

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE ev(id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER, pkg TEXT, label TEXT, src TEXT, detail TEXT)")
        db.execSQL("CREATE UNIQUE INDEX ux ON ev(ts, pkg, src)")
    }

    override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {}

    @Synchronized
    fun add(ts: Long, pkg: String, label: String, src: String, detail: String): Boolean {
        val cv = ContentValues().apply {
            put("ts", ts); put("pkg", pkg); put("label", label); put("src", src); put("detail", detail.take(320))
        }
        val db = writableDatabase
        val id = db.insertWithOnConflict("ev", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        if (id != -1L && ++inserts % 200 == 0) {
            db.execSQL("DELETE FROM ev WHERE id <= (SELECT MAX(id) FROM ev) - 3000")
        }
        return id != -1L
    }

    @Synchronized
    fun recent(limit: Int, onlySrc: String? = null): List<Ev> {
        val out = ArrayList<Ev>()
        val where = if (onlySrc != null) "WHERE src='$onlySrc'" else ""
        readableDatabase.rawQuery("SELECT id,ts,pkg,label,src,detail FROM ev $where ORDER BY ts DESC LIMIT ?", arrayOf(limit.toString())).use { c ->
            while (c.moveToNext()) out.add(Ev(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3), c.getString(4), c.getString(5) ?: ""))
        }
        return out
    }

    @Synchronized
    fun forPkg(pkg: String, limit: Int, onlySrc: String): List<Ev> {
        val out = ArrayList<Ev>()
        readableDatabase.rawQuery("SELECT id,ts,pkg,label,src,detail FROM ev WHERE pkg=? AND src=? ORDER BY ts DESC LIMIT ?", arrayOf(pkg, onlySrc, limit.toString())).use { c ->
            while (c.moveToNext()) out.add(Ev(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3), c.getString(4), c.getString(5) ?: ""))
        }
        return out
    }

    @Synchronized
    fun summary(): List<Sum> {
        val out = ArrayList<Sum>()
        readableDatabase.rawQuery("SELECT pkg, MAX(label), src, COUNT(*), MAX(ts) FROM ev GROUP BY pkg, src", null).use { c ->
            while (c.moveToNext()) out.add(Sum(c.getString(0), c.getString(1), c.getString(2), c.getInt(3), c.getLong(4)))
        }
        return out
    }

    @Synchronized
    fun maxId(): Long = readableDatabase.rawQuery("SELECT IFNULL(MAX(id),0) FROM ev", null).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }

    @Synchronized
    fun clear() { writableDatabase.execSQL("DELETE FROM ev") }
}
