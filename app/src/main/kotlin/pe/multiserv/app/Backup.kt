package pe.multiserv.app

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Copia de seguridad: un .zip con la base de datos, las imágenes y los ajustes. */
object Backup {
    private const val DB_ENTRY = "multiserv.db"
    private const val PREFS_ENTRY = "ajustes.json"

    fun export(ctx: Context, target: Uri) {
        val db = Db.get(ctx)
        db.writableDatabase.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { it.moveToFirst() }
        val dbFile = ctx.getDatabasePath(Db.NAME)
        ctx.contentResolver.openOutputStream(target, "wt")!!.use { os ->
            ZipOutputStream(os).use { zip ->
                zip.putNextEntry(ZipEntry(DB_ENTRY))
                dbFile.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
                Images.dir(ctx).listFiles()?.forEach { f ->
                    zip.putNextEntry(ZipEntry("${Images.DIR}/${f.name}"))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
                zip.putNextEntry(ZipEntry(PREFS_ENTRY))
                zip.write(JSONObject(Prefs(ctx).export()).toString().toByteArray())
                zip.closeEntry()
            }
        }
    }

    /** Restaura una copia. Devuelve false si el archivo no es una copia de MultiServ. */
    fun import(ctx: Context, source: Uri): Boolean {
        val tmp = File(ctx.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        var hasDb = false
        ctx.contentResolver.openInputStream(source)!!.use { input ->
            ZipInputStream(input).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    val out = File(tmp, e.name).canonicalFile
                    // Evita rutas fuera de la carpeta temporal ("zip slip").
                    if (!out.path.startsWith(tmp.canonicalPath + File.separator) || e.isDirectory) continue
                    out.parentFile?.mkdirs()
                    out.outputStream().use { zip.copyTo(it) }
                    if (e.name == DB_ENTRY) hasDb = true
                }
            }
        }
        if (!hasDb || !isSqlite(File(tmp, DB_ENTRY))) {
            tmp.deleteRecursively(); return false
        }

        // Cancela las alarmas actuales antes de reemplazar los datos.
        Db.get(ctx).sales().forEach { Reminders.cancel(ctx, it.id); Reminders.dismissNotification(ctx, it.id) }
        val dbFile = ctx.getDatabasePath(Db.NAME)
        // Primero se copia a un archivo temporal: si falla, los datos actuales no se tocan.
        val staged = File(dbFile.path + ".restore")
        File(tmp, DB_ENTRY).copyTo(staged, overwrite = true)
        // Mientras se reemplaza el archivo nadie puede abrir la base (Db.get espera este bloqueo).
        synchronized(Db.Companion) {
            Db.closeForRestore()
            listOf("-wal", "-shm", "-journal").forEach { File(dbFile.path + it).delete() }
            if (!staged.renameTo(dbFile)) {
                staged.copyTo(dbFile, overwrite = true); staged.delete()
            }
        }

        val imgDir = Images.dir(ctx)
        imgDir.listFiles()?.forEach { it.delete() }
        File(tmp, Images.DIR).listFiles()?.forEach { it.copyTo(File(imgDir, it.name), overwrite = true) }

        File(tmp, PREFS_ENTRY).takeIf { it.exists() }?.let {
            runCatching {
                val j = JSONObject(it.readText())
                val p = Prefs(ctx)
                p.remindersEnabled = j.optBoolean("reminders_enabled", true)
                p.reminderHour = j.optInt("reminder_hour", 9)
                p.reminderMinute = j.optInt("reminder_minute", 0)
            }
        }
        tmp.deleteRecursively()
        // Se reinician los avisos para que se recalculen con los datos importados.
        val db = Db.get(ctx)
        db.sales().forEach { db.setReminder(it.id, 0) }
        Reminders.rescheduleAll(ctx)
        return true
    }

    private fun isSqlite(f: File): Boolean = runCatching {
        f.inputStream().use { val h = ByteArray(16); it.read(h) == 16 && String(h, 0, 15) == "SQLite format 3" }
    }.getOrDefault(false)
}
