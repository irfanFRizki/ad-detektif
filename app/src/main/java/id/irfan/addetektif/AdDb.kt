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

    private fun ev(c: Cursor) = Ev(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3), c.getString(4), c.getString(5) ?: "", c.getInt(6))

    @Synchronized
    fun add(ts: Long, pkg: String, label: String, src: String, detail: String, dns: Int = 0): Boolean {
        val cv = ContentValues().apply {
            put("ts", ts); put("pkg", pkg); put("label", label); put("src", src); put("detail", detail.take(320)); put("dns", dns)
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
        readableDatabase.rawQuery("SELECT $COLS FROM ev $where ORDER BY ts DESC LIMIT ?", arrayOf(limit.toString())).use { c ->
            while (c.moveToNext()) out.add(ev(c))
        }
        return out
    }

    @Synchronized
    fun forPkg(pkg: String, limit: Int, onlySrc: String): List<Ev> {
        val out = ArrayList<Ev>()
        readableDatabase.rawQuery("SELECT $COLS FROM ev WHERE pkg=? AND src=? ORDER BY ts DESC LIMIT ?", arrayOf(pkg, onlySrc, limit.toString())).use { c ->
            while (c.moveToNext()) out.add(ev(c))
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

    /** Jumlah iklan SDK sejak [since]: indeks 0 = tanpa proteksi DNS, 1 = dengan proteksi. */
    @Synchronized
    fun sdkCounts(since: Long): IntArray {
        val r = IntArray(2)
        readableDatabase.rawQuery("SELECT dns, COUNT(*) FROM ev WHERE src='${Core.AD_SDK}' AND ts>=? GROUP BY dns", arrayOf(since.toString())).use { c ->
            while (c.moveToNext()) { val d = c.getInt(0); if (d in 0..1) r[d] = c.getInt(1) }
        }
        return r
    }

    /** Aplikasi yang tetap menampilkan iklan SDK saat proteksi DNS aktif. */
    @Synchronized
    fun dnsHits(): Map<String, Int> {
        val m = HashMap<String, Int>()
        readableDatabase.rawQuery("SELECT pkg, COUNT(*) FROM ev WHERE src='${Core.AD_SDK}' AND dns=1 GROUP BY pkg", null).use { c ->
            while (c.moveToNext()) m[c.getString(0)] = c.getInt(1)
        }
        return m
    }

    @Synchronized
    fun maxId(): Long = readableDatabase.rawQuery("SELECT IFNULL(MAX(id),0) FROM ev", null).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }

    @Synchronized
    fun clear() { writableDatabase.execSQL("DELETE FROM ev") }
}
