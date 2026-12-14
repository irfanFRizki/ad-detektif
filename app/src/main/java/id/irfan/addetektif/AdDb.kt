package id.irfan.addetektif

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Ev(val id: Long, val ts: Long, val pkg: String, val label: String, val src: String, val detail: String, val dns: Int)
data class Sum(val pkg: String, val label: String, val src: String, val n: Int, val last: Long)

class AdDb private constructor(ctx: Context) : SQLiteOpenHelper(ctx.applicationContext, "ad.db", null, 2) {
    companion object {
        private const val COLS = "id,ts,pkg,label,src,detail,dns"
        @Volatile private var inst: AdDb? = null
        fun get(ctx: Context): AdDb = inst ?: synchronized(this) {
            inst ?: AdDb(ctx).also { inst = it }
        }
    }

    private var inserts = 0

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE ev(id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER, pkg TEXT, label TEXT, src TEXT, detail TEXT, dns INTEGER DEFAULT 0)")
        db.execSQL("CREATE UNIQUE INDEX ux ON ev(ts, pkg, src)")
    }

    override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {
        if (o < 2) db.execSQL("ALTER TABLE ev ADD COLUMN dns INTEGER DEFAULT 0")
    }

    private fun ev(c: Cursor) = Ev(
        c.getLong(0),
        c.getLong(1),
        c.getString(2),
        c.getString(3),
        c.getString(4),
        c.getString(5) ?: "",
        c.getInt(6)
    )

    @Synchronized
    fun add(ts: Long, pkg: String, label: String, src: String, detail: String, dns: Int = 0): Boolean {
        val cv = ContentValues().apply {
            put("ts", ts)
            put("pkg", pkg)
            put("label", label)
            put("src", src)
            put("detail", detail.take(320))
            put("dns", 0)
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
        val sql = if (onlySrc != null) {
            "SELECT $COLS FROM ev WHERE src=? ORDER BY ts DESC LIMIT ?"
        } else {
            "SELECT $COLS FROM ev ORDER BY ts DESC LIMIT ?"
        }
        val args = if (onlySrc != null) arrayOf(onlySrc, limit.toString()) else arrayOf(limit.toString())
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) out.add(ev(c))
        }
        return out
    }

    @Synchronized
    fun forPkg(pkg: String, limit: Int, onlySrc: String): List<Ev> {
        val out = ArrayList<Ev>()
        readableDatabase.rawQuery(
            "SELECT $COLS FROM ev WHERE pkg=? AND src=? ORDER BY ts DESC LIMIT ?",
            arrayOf(pkg, onlySrc, limit.toString())
        ).use { c ->
            while (c.moveToNext()) out.add(ev(c))
        }
        return out
    }

    @Synchronized
    fun summary(): List<Sum> {
        val out = ArrayList<Sum>()
        readableDatabase.rawQuery(
            "SELECT pkg, MAX(label), src, COUNT(*), MAX(ts) FROM ev GROUP BY pkg, src",
            null
        ).use { c ->
            while (c.moveToNext()) out.add(Sum(c.getString(0), c.getString(1), c.getString(2), c.getInt(3), c.getLong(4)))
        }
        return out
    }

    @Synchronized
    fun maxId(): Long = readableDatabase.rawQuery("SELECT IFNULL(MAX(id),0) FROM ev", null).use { c ->
        if (c.moveToFirst()) c.getLong(0) else 0L
    }

    @Synchronized
    fun clear() {
        writableDatabase.execSQL("DELETE FROM ev")
    }

    /** Hapus semua kejadian milik satu paket (untuk aksi cepat di kartu tersangka). */
    @Synchronized
    fun deletePkg(pkg: String): Int =
        writableDatabase.delete("ev", "pkg=?", arrayOf(pkg))

    /** Semua kejadian AD_SDK sejak [sinceMs] — dipakai heatmap & statistik. */
    @Synchronized
    fun since(sinceMs: Long, onlySrc: String? = null): List<Ev> {
        val out = ArrayList<Ev>()
        val sql = if (onlySrc != null)
            "SELECT $COLS FROM ev WHERE ts>=? AND src=? ORDER BY ts ASC"
        else
            "SELECT $COLS FROM ev WHERE ts>=? ORDER BY ts ASC"
        val args = if (onlySrc != null) arrayOf(sinceMs.toString(), onlySrc) else arrayOf(sinceMs.toString())
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) out.add(ev(c))
        }
        return out
    }
}
