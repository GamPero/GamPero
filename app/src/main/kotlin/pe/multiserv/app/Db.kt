package pe.multiserv.app

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class Db private constructor(private val ctx: Context) :
    SQLiteOpenHelper(ctx, NAME, null, VERSION) {

    companion object {
        const val NAME = "multiserv.db"
        private const val VERSION = 1

        @Volatile private var instance: Db? = null
        fun get(ctx: Context): Db = instance ?: synchronized(this) {
            instance ?: Db(ctx.applicationContext).also { instance = it }
        }

        /** Cierra la base para poder reemplazar el archivo (importar copia). */
        fun closeForRestore() = synchronized(this) {
            instance?.close()
            instance = null
        }

        val DEFAULT_PRODUCTS = listOf(
            "ChatGPT" to "ai",
            "Claude" to "spark",
            "Spotify" to "headphones",
            "Apple Music" to "music",
            "Netflix" to "video",
            "Disney+" to "star",
            "Prime Video" to "box",
            "YouTube Premium" to "play",
            "HBO Max" to "tv",
            "Crunchyroll" to "layers",
            "Canva" to "brush",
            "Guía streaming" to "book",
            "Recargas de videojuegos" to "game",
        )
    }

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE products(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, iconKey TEXT NOT NULL, sortOrder INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE templates(id INTEGER PRIMARY KEY AUTOINCREMENT, productId INTEGER NOT NULL REFERENCES products(id) ON DELETE CASCADE, title TEXT NOT NULL, body TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE template_images(id INTEGER PRIMARY KEY AUTOINCREMENT, templateId INTEGER NOT NULL REFERENCES templates(id) ON DELETE CASCADE, filePath TEXT NOT NULL, sortOrder INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE sales(id INTEGER PRIMARY KEY AUTOINCREMENT, clientName TEXT NOT NULL, productName TEXT NOT NULL, durationValue INTEGER NOT NULL, durationUnit TEXT NOT NULL, startDate INTEGER NOT NULL, endDate INTEGER NOT NULL, notes TEXT NOT NULL DEFAULT '', status TEXT NOT NULL, reminderAt INTEGER NOT NULL DEFAULT 0, notifiedAt INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE renewals(id INTEGER PRIMARY KEY AUTOINCREMENT, saleId INTEGER NOT NULL REFERENCES sales(id) ON DELETE CASCADE, previousEnd INTEGER NOT NULL, newEnd INTEGER NOT NULL, renewedAt INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX idx_templates_product ON templates(productId)")
        db.execSQL("CREATE INDEX idx_images_template ON template_images(templateId)")
        db.execSQL("CREATE INDEX idx_renewals_sale ON renewals(saleId)")

        val now = System.currentTimeMillis()
        DEFAULT_PRODUCTS.forEachIndexed { i, (name, icon) ->
            val pid = db.insert("products", null, ContentValues().apply {
                put("name", name); put("iconKey", icon); put("sortOrder", i)
            })
            db.insert("templates", null, ContentValues().apply {
                put("productId", pid); put("title", Vars.RENEWAL_TITLE); put("body", Vars.DEFAULT_RENEWAL)
                put("createdAt", now); put("updatedAt", now)
            })
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    // ---------- Productos ----------

    fun products(): List<Product> = readableDatabase.rawQuery(
        "SELECT id, name, iconKey, sortOrder FROM products ORDER BY sortOrder, id", null
    ).list { Product(getLong(0), getString(1), getString(2), getInt(3)) }

    fun product(id: Long): Product? = readableDatabase.rawQuery(
        "SELECT id, name, iconKey, sortOrder FROM products WHERE id=?", arrayOf(id.toString())
    ).list { Product(getLong(0), getString(1), getString(2), getInt(3)) }.firstOrNull()

    fun templateCounts(): Map<Long, Int> = readableDatabase.rawQuery(
        "SELECT productId, COUNT(*) FROM templates GROUP BY productId", null
    ).list { getLong(0) to getInt(1) }.toMap()

    fun addProduct(name: String, iconKey: String): Long {
        val order = readableDatabase.rawQuery("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM products", null)
            .list { getInt(0) }.first()
        return writableDatabase.insert("products", null, ContentValues().apply {
            put("name", name); put("iconKey", iconKey); put("sortOrder", order)
        })
    }

    fun updateProduct(id: Long, name: String, iconKey: String) {
        writableDatabase.update("products", ContentValues().apply {
            put("name", name); put("iconKey", iconKey)
        }, "id=?", arrayOf(id.toString()))
    }

    /** Elimina el producto con sus mensajes; devuelve las rutas de imágenes a borrar. */
    fun deleteProduct(id: Long): List<String> {
        val paths = readableDatabase.rawQuery(
            "SELECT i.filePath FROM template_images i JOIN templates t ON t.id=i.templateId WHERE t.productId=?",
            arrayOf(id.toString())
        ).list { getString(0) }
        writableDatabase.delete("products", "id=?", arrayOf(id.toString()))
        return paths
    }

    // ---------- Mensajes ----------

    private val templateCols = "id, productId, title, body, createdAt, updatedAt"
    private fun Cursor.template() = Template(getLong(0), getLong(1), getString(2), getString(3), getLong(4), getLong(5))

    fun templates(productId: Long): List<Template> = readableDatabase.rawQuery(
        "SELECT $templateCols FROM templates WHERE productId=? ORDER BY createdAt, id", arrayOf(productId.toString())
    ).list { template() }

    fun searchTemplates(query: String): List<Template> = readableDatabase.rawQuery(
        "SELECT $templateCols FROM templates WHERE title LIKE ? ORDER BY title COLLATE NOCASE",
        arrayOf("%${query.trim()}%")
    ).list { template() }

    fun template(id: Long): Template? = readableDatabase.rawQuery(
        "SELECT $templateCols FROM templates WHERE id=?", arrayOf(id.toString())
    ).list { template() }.firstOrNull()

    fun addTemplate(productId: Long, title: String, body: String): Long {
        val now = System.currentTimeMillis()
        return writableDatabase.insert("templates", null, ContentValues().apply {
            put("productId", productId); put("title", title); put("body", body)
            put("createdAt", now); put("updatedAt", now)
        })
    }

    fun updateTemplate(id: Long, title: String, body: String) {
        writableDatabase.update("templates", ContentValues().apply {
            put("title", title); put("body", body); put("updatedAt", System.currentTimeMillis())
        }, "id=?", arrayOf(id.toString()))
    }

    fun renameTemplate(id: Long, title: String) {
        writableDatabase.update("templates", ContentValues().apply {
            put("title", title); put("updatedAt", System.currentTimeMillis())
        }, "id=?", arrayOf(id.toString()))
    }

    fun deleteTemplate(id: Long): List<String> {
        val paths = images(id).map { it.filePath }
        writableDatabase.delete("templates", "id=?", arrayOf(id.toString()))
        return paths
    }

    /** Mensaje "Renovación" del producto (por nombre, sin distinguir mayúsculas). */
    fun renewalTemplate(productName: String): Template? = readableDatabase.rawQuery(
        "SELECT t.id, t.productId, t.title, t.body, t.createdAt, t.updatedAt FROM templates t JOIN products p ON p.id=t.productId " +
            "WHERE LOWER(TRIM(p.name))=LOWER(TRIM(?)) ORDER BY (LOWER(t.title) LIKE 'renova%') DESC, t.id LIMIT 1",
        arrayOf(productName)
    ).list { template() }.firstOrNull()?.takeIf { it.title.lowercase().startsWith("renova") }

    // ---------- Imágenes ----------

    fun images(templateId: Long): List<TemplateImage> = readableDatabase.rawQuery(
        "SELECT id, templateId, filePath, sortOrder FROM template_images WHERE templateId=? ORDER BY sortOrder, id",
        arrayOf(templateId.toString())
    ).list { TemplateImage(getLong(0), getLong(1), getString(2), getInt(3)) }

    fun image(id: Long): TemplateImage? = readableDatabase.rawQuery(
        "SELECT id, templateId, filePath, sortOrder FROM template_images WHERE id=?", arrayOf(id.toString())
    ).list { TemplateImage(getLong(0), getLong(1), getString(2), getInt(3)) }.firstOrNull()

    fun addImage(templateId: Long, path: String): Long {
        val order = readableDatabase.rawQuery(
            "SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM template_images WHERE templateId=?", arrayOf(templateId.toString())
        ).list { getInt(0) }.first()
        return writableDatabase.insert("template_images", null, ContentValues().apply {
            put("templateId", templateId); put("filePath", path); put("sortOrder", order)
        })
    }

    fun replaceImagePath(id: Long, path: String) {
        writableDatabase.update("template_images", ContentValues().apply { put("filePath", path) }, "id=?", arrayOf(id.toString()))
    }

    fun deleteImage(id: Long) {
        writableDatabase.delete("template_images", "id=?", arrayOf(id.toString()))
    }

    // ---------- Ventas ----------

    private val saleCols = "id, clientName, productName, durationValue, durationUnit, startDate, endDate, notes, status, reminderAt, notifiedAt"
    private fun Cursor.sale() = Sale(
        getLong(0), getString(1), getString(2), getInt(3), DurationUnit.of(getString(4)),
        getLong(5), getLong(6), getString(7), getString(8), getLong(9), getLong(10)
    )

    fun sales(): List<Sale> = readableDatabase.rawQuery(
        "SELECT $saleCols FROM sales ORDER BY endDate, id", null
    ).list { sale() }

    fun sale(id: Long): Sale? = readableDatabase.rawQuery(
        "SELECT $saleCols FROM sales WHERE id=?", arrayOf(id.toString())
    ).list { sale() }.firstOrNull()

    private fun Sale.values() = ContentValues().apply {
        put("clientName", clientName); put("productName", productName)
        put("durationValue", durationValue); put("durationUnit", durationUnit.key)
        put("startDate", startDate); put("endDate", endDate); put("notes", notes)
        put("status", status); put("reminderAt", reminderAt); put("notifiedAt", notifiedAt)
    }

    fun insertSale(s: Sale): Long = writableDatabase.insert("sales", null, s.values())

    fun updateSale(s: Sale) {
        writableDatabase.update("sales", s.values(), "id=?", arrayOf(s.id.toString()))
    }

    fun setReminder(id: Long, reminderAt: Long) {
        writableDatabase.update("sales", ContentValues().apply { put("reminderAt", reminderAt) }, "id=?", arrayOf(id.toString()))
    }

    fun setNotified(id: Long, notifiedAt: Long) {
        writableDatabase.update("sales", ContentValues().apply { put("notifiedAt", notifiedAt) }, "id=?", arrayOf(id.toString()))
    }

    fun deleteSale(id: Long) {
        writableDatabase.delete("sales", "id=?", arrayOf(id.toString()))
    }

    fun renewals(saleId: Long): List<Renewal> = readableDatabase.rawQuery(
        "SELECT id, saleId, previousEnd, newEnd, renewedAt FROM renewals WHERE saleId=? ORDER BY renewedAt DESC",
        arrayOf(saleId.toString())
    ).list { Renewal(getLong(0), getLong(1), getLong(2), getLong(3), getLong(4)) }

    /** Renueva la venta: nueva duración y fecha de fin, historial y avisos reiniciados. */
    fun renew(sale: Sale, value: Int, unit: DurationUnit, from: Long): Sale {
        val newEnd = Dates.addDuration(from, value, unit)
        val updated = sale.copy(
            durationValue = value, durationUnit = unit, startDate = from, endDate = newEnd,
            status = Sale.STATUS_ACTIVA, reminderAt = 0, notifiedAt = 0
        )
        writableDatabase.beginTransaction()
        try {
            updateSale(updated)
            writableDatabase.insert("renewals", null, ContentValues().apply {
                put("saleId", sale.id); put("previousEnd", sale.endDate); put("newEnd", newEnd)
                put("renewedAt", System.currentTimeMillis())
            })
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
        return updated
    }

    private inline fun <T> Cursor.list(map: Cursor.() -> T): List<T> = use {
        val out = ArrayList<T>(count)
        while (moveToNext()) out.add(map())
        out
    }
}
