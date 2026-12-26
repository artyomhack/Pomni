package com.pomni.app.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.pomni.app.R
import com.pomni.app.data.db.CompletionVersion
import com.pomni.app.data.db.PomniDatabase
import com.pomni.app.data.db.Reminder
import com.pomni.app.data.db.Topic
import com.pomni.app.data.db.Urgency
import com.pomni.app.data.db.Recurrence
import com.pomni.app.data.db.resolvedCompletionPhotoPaths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.DayOfWeek
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupException(message: String) : Exception(message)

data class RestoreResult(
    val reminders: Int,
    val topics: Int,
    val files: Int,
)

/**
 * Резервная копия Pomni — ZIP-файл `.pomni`:
 * `manifest.json` (формат, версия, настройки, тематики и напоминания) + `files/<путь>` с фото,
 * голосовыми заметками и пользовательскими иконками тематик.
 */
class BackupManager(
    private val context: Context,
    private val database: PomniDatabase,
    private val settings: AppSettings,
    private val onRestored: suspend () -> Unit = {},
) {

    suspend fun exportTo(uri: Uri) = withContext(Dispatchers.IO) {
        val output = context.contentResolver.openOutputStream(uri)
            ?: throw BackupException(context.getString(R.string.backup_error_open))
        output.use { exportToStream(it) }
    }

    suspend fun restoreFrom(uri: Uri): RestoreResult = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw BackupException(context.getString(R.string.backup_error_open))
        input.use { restoreFromStream(it) }
    }

    internal suspend fun exportToStream(output: OutputStream) {
        val reminders = database.reminderDao().getAll()
        val topics = database.topicDao().getAll()
        val versions = database.completionVersionDao().getAll()
        val manifest = buildManifest(reminders, topics, versions)
        ZipOutputStream(BufferedOutputStream(output)).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
            zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            collectFilePaths(reminders, topics, versions).forEach { relativePath ->
                val file = safeFile(relativePath) ?: return@forEach
                if (!file.exists() || !file.isFile) return@forEach
                zip.putNextEntry(ZipEntry(FILE_PREFIX + relativePath))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    internal suspend fun restoreFromStream(input: InputStream): RestoreResult {
        val tempDir = File(context.cacheDir, "restore_${UUID.randomUUID()}")
        if (!tempDir.mkdirs()) {
            throw BackupException(context.getString(R.string.backup_error_restore))
        }
        try {
            var manifest: JSONObject? = null
            var extractedFiles = 0
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    when {
                        entry.name == MANIFEST_ENTRY -> {
                            val text = zip.readBytes().toString(Charsets.UTF_8)
                            manifest = try {
                                JSONObject(text)
                            } catch (_: Exception) {
                                throw BackupException(context.getString(R.string.backup_error_invalid))
                            }
                            validateManifest(manifest)
                        }
                        entry.name.startsWith(FILE_PREFIX) -> {
                            if (manifest == null) {
                                throw BackupException(context.getString(R.string.backup_error_invalid))
                            }
                            val relative = entry.name.removePrefix(FILE_PREFIX)
                            val target = safeRelativeFile(tempDir, relative)
                                ?: throw BackupException(context.getString(R.string.backup_error_invalid))
                            target.parentFile?.mkdirs()
                            target.outputStream().use { zip.copyTo(it) }
                            extractedFiles++
                        }
                    }
                    zip.closeEntry()
                }
            }
            val json = manifest ?: throw BackupException(context.getString(R.string.backup_error_invalid))
            val topics = parseTopics(json.optJSONArray("topics"))
            val reminders = parseReminders(json.optJSONArray("reminders"))
            val reminderIds = reminders.map { it.id }.toSet()
            val parsedVersions = parseVersions(json.optJSONArray("versions"))
                .filter { it.reminderId in reminderIds }
            // Старые копии (до версионирования) не содержат версий: создаём текущую
            // версию для каждого выполненного напоминания, чтобы результат не потерялся.
            val versions = parsedVersions.ifEmpty { seedCurrentVersions(reminders) }
            database.withTransaction {
                database.completionVersionDao().deleteAll()
                database.reminderDao().deleteAll()
                database.topicDao().deleteAll()
                database.topicDao().insertAll(topics)
                database.reminderDao().insertAll(reminders)
                database.completionVersionDao().insertAll(versions)
            }
            replaceManagedFiles(tempDir)
            json.optJSONObject("settings")?.let { settingsJson ->
                AppTheme.entries.firstOrNull { it.name == settingsJson.optString("theme") }
                    ?.let(settings::setTheme)
                TimeFormat.entries.firstOrNull { it.name == settingsJson.optString("timeFormat") }
                    ?.let(settings::setTimeFormat)
                if (settingsJson.has("defaultAdvanceReminderMinutes")) {
                    settings.setDefaultAdvanceReminderMinutes(
                        settingsJson.optJSONArray("defaultAdvanceReminderMinutes").toIntList(),
                    )
                }
            }
            TopicIconBitmapCache.clear()
            onRestored()
            return RestoreResult(reminders = reminders.size, topics = topics.size, files = extractedFiles)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun buildManifest(
        reminders: List<Reminder>,
        topics: List<Topic>,
        versions: List<CompletionVersion>,
    ): JSONObject =
        JSONObject().apply {
            put("format", FORMAT_NAME)
            put("formatVersion", FORMAT_VERSION)
            put("databaseVersion", DATABASE_VERSION)
            put("exportedAtUtc", System.currentTimeMillis())
            put(
                "settings",
                JSONObject().apply {
                    put("theme", settings.theme.value.name)
                    put("timeFormat", settings.timeFormat.value.name)
                    put(
                        "defaultAdvanceReminderMinutes",
                        JSONArray(settings.defaultAdvanceReminderMinutes.value),
                    )
                },
            )
            put("topics", JSONArray(topics.map(::topicToJson)))
            put("reminders", JSONArray(reminders.map(::reminderToJson)))
            put("versions", JSONArray(versions.map(::versionToJson)))
        }

    private fun validateManifest(json: JSONObject) {
        val dbVersion = json.optInt("databaseVersion", -1)
        if (json.optString("format") != FORMAT_NAME ||
            json.optInt("formatVersion", -1) != FORMAT_VERSION ||
            dbVersion !in LEGACY_DATABASE_VERSIONS
        ) {
            throw BackupException(context.getString(R.string.backup_error_unsupported))
        }
    }

    private fun versionToJson(version: CompletionVersion): JSONObject = JSONObject().apply {
        put("id", version.id)
        put("reminderId", version.reminderId)
        put("completedAtUtc", version.completedAtUtc)
        put("dueAtUtc", version.dueAtUtc)
        putNullable("completionComment", version.completionComment)
        put("completionPhotoPaths", JSONArray(version.completionPhotoPaths))
        put("isCurrent", version.isCurrent)
    }

    private fun parseVersions(array: JSONArray?): List<CompletionVersion> {
        if (array == null) return emptyList()
        return (0 until array.length()).map { index ->
            val obj = array.getJSONObject(index)
            CompletionVersion(
                id = obj.getLong("id"),
                reminderId = obj.getLong("reminderId"),
                completedAtUtc = obj.getLong("completedAtUtc"),
                dueAtUtc = obj.getLong("dueAtUtc"),
                completionComment = obj.optNullableString("completionComment"),
                completionPhotoPaths = obj.optJSONArray("completionPhotoPaths").toStringList(),
                isCurrent = obj.optBoolean("isCurrent", false),
            )
        }
    }

    private fun seedCurrentVersions(reminders: List<Reminder>): List<CompletionVersion> =
        reminders.filter { it.isCompleted }.mapIndexed { index, reminder ->
            CompletionVersion(
                id = index + 1L,
                reminderId = reminder.id,
                completedAtUtc = reminder.completedAtUtc ?: reminder.dueAtUtc,
                dueAtUtc = reminder.dueAtUtc,
                completionComment = reminder.completionComment,
                completionPhotoPaths = reminder.resolvedCompletionPhotoPaths,
                isCurrent = true,
            )
        }

    private fun topicToJson(topic: Topic): JSONObject = JSONObject().apply {
        put("id", topic.id)
        put("name", topic.name)
        put("createdAtUtc", topic.createdAtUtc)
        put("iconKey", topic.iconKey)
        put("colorKey", topic.colorKey)
        putNullable("customIconPath", topic.customIconPath)
    }

    private fun reminderToJson(reminder: Reminder): JSONObject = JSONObject().apply {
        put("id", reminder.id)
        put("text", reminder.text)
        put("dueAtUtc", reminder.dueAtUtc)
        put("urgency", reminder.urgency.name)
        putNullable("topicId", reminder.topicId)
        put("topicIds", JSONArray(reminder.topicIds))
        put("isCompleted", reminder.isCompleted)
        put("recurrence", reminder.recurrence.name)
        put("repeatDays", JSONArray(reminder.repeatDays.map { it.value }))
        put("requirePhotoConfirmation", reminder.requirePhotoConfirmation)
        put("alarmEnabled", reminder.alarmEnabled)
        putNullable("description", reminder.description)
        putNullable("descriptionVoicePath", reminder.descriptionVoicePath)
        putNullable("descriptionVoiceDurationMs", reminder.descriptionVoiceDurationMs)
        putNullable("completionPhotoPath", reminder.completionPhotoPath)
        put("completionPhotoPaths", JSONArray(reminder.completionPhotoPaths))
        put("createdAtUtc", reminder.createdAtUtc)
        putNullable("completedAtUtc", reminder.completedAtUtc)
        putNullable("completionComment", reminder.completionComment)
        putNullable("deletedAtUtc", reminder.deletedAtUtc)
        val advance = reminder.advanceReminderMinutes
        if (advance == null) put("advanceReminderMinutes", JSONObject.NULL) else put("advanceReminderMinutes", JSONArray(advance))
    }

    private fun parseTopics(array: JSONArray?): List<Topic> {
        if (array == null) return emptyList()
        return (0 until array.length()).map { index ->
            val obj = array.getJSONObject(index)
            Topic(
                id = obj.getLong("id"),
                name = obj.getString("name"),
                createdAtUtc = obj.optLong("createdAtUtc", 0L),
                iconKey = obj.optString("iconKey"),
                colorKey = obj.optString("colorKey"),
                customIconPath = obj.optNullableString("customIconPath"),
            )
        }
    }

    private fun parseReminders(array: JSONArray?): List<Reminder> {
        if (array == null) return emptyList()
        return (0 until array.length()).map { index ->
            val obj = array.getJSONObject(index)
            Reminder(
                id = obj.getLong("id"),
                text = obj.getString("text"),
                dueAtUtc = obj.getLong("dueAtUtc"),
                urgency = Urgency.entries.firstOrNull { it.name == obj.optString("urgency") } ?: Urgency.NORMAL,
                topicId = obj.optNullableLong("topicId"),
                topicIds = obj.optJSONArray("topicIds").toLongList(),
                isCompleted = obj.optBoolean("isCompleted", false),
                recurrence = Recurrence.entries.firstOrNull { it.name == obj.optString("recurrence") } ?: Recurrence.NONE,
                repeatDays = obj.optJSONArray("repeatDays").toIntList()
                    .mapNotNull { value -> DayOfWeek.entries.firstOrNull { it.value == value } }
                    .toSet(),
                requirePhotoConfirmation = obj.optBoolean("requirePhotoConfirmation", false),
                alarmEnabled = obj.optBoolean("alarmEnabled", false),
                description = obj.optNullableString("description"),
                descriptionVoicePath = obj.optNullableString("descriptionVoicePath"),
                descriptionVoiceDurationMs = obj.optNullableLong("descriptionVoiceDurationMs"),
                completionPhotoPath = obj.optNullableString("completionPhotoPath"),
                completionPhotoPaths = obj.optJSONArray("completionPhotoPaths").toStringList(),
                createdAtUtc = obj.optLong("createdAtUtc", 0L),
                completedAtUtc = obj.optNullableLong("completedAtUtc"),
                completionComment = obj.optNullableString("completionComment"),
                deletedAtUtc = obj.optNullableLong("deletedAtUtc"),
                advanceReminderMinutes = if (!obj.has("advanceReminderMinutes") || obj.isNull("advanceReminderMinutes")) {
                    null
                } else {
                    obj.optJSONArray("advanceReminderMinutes").toIntList()
                },
            )
        }
    }

    private fun collectFilePaths(
        reminders: List<Reminder>,
        topics: List<Topic>,
        versions: List<CompletionVersion>,
    ): List<String> {
        val paths = LinkedHashSet<String>()
        reminders.forEach { reminder ->
            reminder.completionPhotoPath?.let(paths::add)
            paths.addAll(reminder.completionPhotoPaths)
            reminder.descriptionVoicePath?.let(paths::add)
            decodeReminderDescription(reminder)
                .filterIsInstance<DescriptionBlock.VoiceNote>()
                .forEach { paths.add(it.relativePath) }
        }
        versions.forEach { version -> paths.addAll(version.completionPhotoPaths) }
        topics.forEach { topic -> topic.customIconPath?.let(paths::add) }
        return paths.filter { it.isNotBlank() }
    }

    private fun safeFile(relativePath: String): File? = try {
        val root = context.filesDir.canonicalFile
        val file = File(context.filesDir, relativePath).canonicalFile
        if (file.path.startsWith(root.path + File.separator)) file else null
    } catch (_: Exception) {
        null
    }

    private fun safeRelativeFile(root: File, relativePath: String): File? = try {
        val rootPath = root.canonicalFile
        val file = File(root, relativePath).canonicalFile
        if (file.path.startsWith(rootPath.path + File.separator)) file else null
    } catch (_: Exception) {
        null
    }

    private fun replaceManagedFiles(tempDir: File) {
        MANAGED_DIRS.forEach { dirName ->
            val dir = File(context.filesDir, dirName)
            if (dir.exists()) {
                dir.listFiles()?.forEach { child -> child.deleteRecursively() }
            } else {
                dir.mkdirs()
            }
        }
        tempDir.walkTopDown().filter { it.isFile }.forEach { source ->
            val relative = source.relativeTo(tempDir).invariantSeparatorsPath
            val target = safeFile(relative) ?: return@forEach
            target.parentFile?.mkdirs()
            if (!source.renameTo(target)) {
                source.copyTo(target, overwrite = true)
            }
        }
    }

    private fun JSONObject.putNullable(key: String, value: Any?) {
        put(key, value ?: JSONObject.NULL)
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key)

    private fun JSONObject.optNullableLong(key: String): Long? =
        if (!has(key) || isNull(key)) null else optLong(key)

    private fun JSONArray?.toLongList(): List<Long> {
        if (this == null) return emptyList()
        return (0 until length()).map { getLong(it) }
    }

    private fun JSONArray?.toIntList(): List<Int> {
        if (this == null) return emptyList()
        return (0 until length()).map { getInt(it) }
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).map { getString(it) }
    }

    companion object {
        const val FORMAT_NAME = "pomni-backup"
        const val FORMAT_VERSION = 1
        const val DATABASE_VERSION = 9
        private val LEGACY_DATABASE_VERSIONS = setOf(6, 7, 8, 9)
        const val FILE_EXTENSION = "pomni"
        private const val MANIFEST_ENTRY = "manifest.json"
        private const val FILE_PREFIX = "files/"
        private val MANAGED_DIRS = listOf(
            PhotoStore.PHOTOS_DIR,
            VoiceNoteStore.VOICE_NOTES_DIR,
            TopicIconStore.TOPIC_ICONS_DIR,
        )
    }
}
