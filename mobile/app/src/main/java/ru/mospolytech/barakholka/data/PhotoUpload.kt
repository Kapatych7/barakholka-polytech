package ru.mospolytech.barakholka.data

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream

private const val MAX_PHOTO_BYTES = 10 * 1024 * 1024

internal suspend fun photoPart(resolver: ContentResolver, uri: Uri): MultipartBody.Part =
    withContext(Dispatchers.IO) {
        val contents = resolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (output.size() + count > MAX_PHOTO_BYTES) throw InputError("Фотография больше 10 МБ.")
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        } ?: throw InputError("Не удалось открыть выбранную фотографию.")
        val type = when {
            contents.size >= 3 && contents[0] == 0xff.toByte() &&
                contents[1] == 0xd8.toByte() && contents[2] == 0xff.toByte() -> "jpeg"
            contents.size >= 8 && contents.copyOfRange(0, 8).contentEquals(
                byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a),
            ) -> "png"
            contents.size >= 12 && String(contents, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                String(contents, 8, 4, Charsets.US_ASCII) == "WEBP" -> "webp"
            else -> throw InputError("Выберите фотографию в формате JPEG, PNG или WebP.")
        }
        MultipartBody.Part.createFormData("file", "image.$type", contents.toRequestBody("image/$type".toMediaType()))
    }
