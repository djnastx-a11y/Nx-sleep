package com.nx.sleep.export

import android.content.Context
import android.net.Uri
import com.nx.sleep.data.NxDatabase
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Sauvegarde locale complète (base de données, réglages, extraits audio en option) dans un fichier choisi par l'utilisateur.
 * Rien n'est envoyé automatiquement : c'est l'utilisateur qui décide où ranger le fichier.
 */
object Backup {
    private const val MAGIC = "nxsleep-backup-v1"

    fun export(context: Context, db: NxDatabase, target: Uri, includeAudio: Boolean): Int {
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
        var files = 0
        context.contentResolver.openOutputStream(target)!!.use { os ->
            ZipOutputStream(os.buffered()).use { zip ->
                zip.putNextEntry(ZipEntry("MAGIC")); zip.write(MAGIC.toByteArray()); zip.closeEntry()
                fun add(f: File, name: String) {
                    if (!f.exists() || !f.isFile) return
                    zip.putNextEntry(ZipEntry(name)); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry(); files++
                }
                add(context.getDatabasePath(NxDatabase.NAME), "db/${NxDatabase.NAME}")
                File(context.filesDir, "datastore").listFiles()?.forEach { add(it, "datastore/${it.name}") }
                if (includeAudio) {
                    File(context.filesDir, "clips").listFiles()?.forEach { add(it, "clips/${it.name}") }
                    File(context.filesDir, "nights").listFiles()?.forEach { add(it, "nights/${it.name}") }
                }
            }
        }
        return files
    }

    /** Vérifie puis restaure une sauvegarde. L'application doit être relancée ensuite. */
    fun restore(context: Context, db: NxDatabase, source: Uri): Int {
        val staging = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        var valid = false; var files = 0
        context.contentResolver.openInputStream(source)!!.use { ins ->
            ZipInputStream(ins.buffered()).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    val name = e.name
                    if (name.contains("..")) continue
                    if (name == "MAGIC") { valid = zip.readBytes().decodeToString() == MAGIC; continue }
                    val out = File(staging, name); out.parentFile?.mkdirs()
                    out.outputStream().use { zip.copyTo(it) }; files++
                }
            }
        }
        require(valid) { "Ce fichier n'est pas une sauvegarde NX Sleep." }
        db.close()
        val dbFile = context.getDatabasePath(NxDatabase.NAME)
        listOf(dbFile, File(dbFile.path + "-wal"), File(dbFile.path + "-shm")).forEach { it.delete() }
        File(staging, "db/${NxDatabase.NAME}").copyTo(dbFile, overwrite = true)
        File(staging, "datastore").listFiles()?.forEach { it.copyTo(File(context.filesDir, "datastore/${it.name}"), overwrite = true) }
        for (dir in listOf("clips", "nights")) File(staging, dir).listFiles()?.forEach { it.copyTo(File(context.filesDir, "$dir/${it.name}"), overwrite = true) }
        staging.deleteRecursively()
        return files
    }
}
