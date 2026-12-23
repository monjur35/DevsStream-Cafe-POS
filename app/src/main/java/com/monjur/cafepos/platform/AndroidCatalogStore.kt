package com.monjur.cafepos.platform

import android.content.Context
import android.util.AtomicFile
import com.monjur.cafepos.data.catalog.CatalogStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileNotFoundException
import javax.inject.Inject

class AndroidCatalogStore @Inject constructor(@ApplicationContext context: Context) : CatalogStore {
    private val file = AtomicFile(File(context.noBackupFilesDir, "catalog-v1.json"))

    override fun read(): String? = try {
        file.openRead().bufferedReader().use { it.readText() }
    } catch (_: FileNotFoundException) {
        null
    }

    override fun write(value: String) {
        val output = file.startWrite()
        try {
            output.write(value.toByteArray())
            file.finishWrite(output)
        } catch (error: Exception) {
            file.failWrite(output)
            throw error
        }
    }
}
