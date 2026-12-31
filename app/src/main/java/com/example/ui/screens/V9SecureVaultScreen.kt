package com.example.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.InventorIdea
import com.example.data.database.VaultItem
import com.example.ui.v9.LocalV9Palette
import com.example.ui.v9.V9ActionPill
import com.example.ui.v9.V9ChipShape
import com.example.ui.v9.V9EmptyState
import com.example.ui.v9.V9FilterChip
import com.example.ui.v9.V9Fonts
import com.example.ui.v9.V9GlassSurface
import com.example.ui.v9.V9GlassTextField
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9NoteCard
import com.example.ui.v9.V9NoteShape
import com.example.ui.v9.V9PageRowCard
import com.example.ui.v9.V9PageScaffold
import com.example.ui.v9.V9SectionLabel
import com.example.ui.viewmodel.DashboardViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val VAULT_IDLE_TIMEOUT_MS = 2L * 60L * 1000L
private const val VAULT_LOG_TAG = "A.SYRIA.Vault"

private enum class V9VaultSubView {
    MAIN, ADD_MENU, TEXT_EDITOR, IMPORT_CHOICE, PREVIEW, CONFIRM_DELETE, CONFIRM_WIPE, VIEW_IDEA,
    BACKUP_MENU, BACKUP_PASSWORD, RESTORE_PASSWORD
}

private enum class V9VaultFilter {
    ALL, NOTES, IMAGES, PDF, FILES
}

private sealed class V9VaultPreviewState {
    data object Loading : V9VaultPreviewState()
    data class TextNote(val content: String) : V9VaultPreviewState()
    data class ImageBitmap(val bitmap: Bitmap) : V9VaultPreviewState()
    data class PdfDocument(val tempFile: File, val pageCount: Int) : V9VaultPreviewState()
    data class Unsupported(val mimeType: String) : V9VaultPreviewState()
    data class Error(val message: String) : V9VaultPreviewState()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun V9SecureVaultScreen(
    viewModel: DashboardViewModel,
    isArabic: Boolean,
    onClose: () -> Unit,
    onExternalPickerActiveChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()

    // Preserve FLAG_SECURE screenshot/recents protection while the vault is open.
    DisposableEffect(activity) {
        val window = activity?.window
        val wasSecure = (window?.attributes?.flags?.and(WindowManager.LayoutParams.FLAG_SECURE) ?: 0) != 0
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            viewModel.clearVaultPreviewCache()
            if (window != null && !wasSecure) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    val vaultItems by viewModel.vaultItems.collectAsState()
    val legacyIdeas by viewModel.savedIdeas.collectAsState()

    var subView by remember { mutableStateOf(V9VaultSubView.MAIN) }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(V9VaultFilter.ALL) }
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var pendingName by remember { mutableStateOf("") }
    var exportItem by remember { mutableStateOf<VaultItem?>(null) }
    var deleteItem by remember { mutableStateOf<VaultItem?>(null) }
    var previewItem by remember { mutableStateOf<VaultItem?>(null) }
    var editingNoteId by remember { mutableStateOf<String?>(null) }
    var selectedIdea by remember { mutableStateOf<InventorIdea?>(null) }
    var noteTitle by remember { mutableStateOf("") }
    var noteBody by remember { mutableStateOf("") }
    var loadedNoteText by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var backupPassword by remember { mutableStateOf("") }
    var backupConfirmPassword by remember { mutableStateOf("") }
    var showBackupPassword by remember { mutableStateOf(false) }
    var restorePassword by remember { mutableStateOf("") }
    var showRestorePassword by remember { mutableStateOf(false) }
    var restoreReplaceExisting by remember { mutableStateOf(false) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var pendingRestoreName by remember { mutableStateOf("") }

    // Idle auto-lock timer (paused while external system picker/export is active)
    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var isExternalLauncherActive by remember { mutableStateOf(false) }
    fun setExternalLauncherActive(active: Boolean) {
        isExternalLauncherActive = active
        onExternalPickerActiveChange(active)
    }
    DisposableEffect(Unit) {
        onDispose { onExternalPickerActiveChange(false) }
    }
    LaunchedEffect(lastInteractionMs, isExternalLauncherActive) {
        if (!isExternalLauncherActive) {
            delay(VAULT_IDLE_TIMEOUT_MS)
            viewModel.clearVaultPreviewCache()
            onClose()
        }
    }

    val deleteRequestLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        isExternalLauncherActive = false
        lastInteractionMs = System.currentTimeMillis()
        statusMessage = if (result.resultCode == Activity.RESULT_OK) {
            if (isArabic) "حُذفت الصورة الأصلية من المعرض." else "The original file was deleted from the gallery."
        } else {
            if (isArabic) "بقيت الصورة الأصلية كما هي في المعرض." else "The original remains in the gallery."
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        isExternalLauncherActive = false
        lastInteractionMs = System.currentTimeMillis()
        val item = exportItem
        val uri = result.data?.data
        exportItem = null
        if (item != null && uri != null) {
            scope.launch {
                busy = true
                try {
                    viewModel.exportVaultFile(item.id, uri)
                    statusMessage = if (isArabic) "تم تصدير نسخة إلى المكان المحدد." else "A decrypted copy was saved to the selected location."
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    statusMessage = (if (isArabic) "فشل التصدير: " else "Export failed: ") + (error.message ?: "")
                } finally {
                    busy = false
                }
            }
        }
    }

    val backupExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        isExternalLauncherActive = false
        lastInteractionMs = System.currentTimeMillis()
        val uri = result.data?.data
        val passChars = backupPassword.toCharArray()
        backupPassword = ""
        backupConfirmPassword = ""
        showBackupPassword = false
        if (uri == null || passChars.size < 6) {
            passChars.fill('\u0000')
            if (uri == null) {
                subView = V9VaultSubView.MAIN
            }
            return@rememberLauncherForActivityResult
        }
        subView = V9VaultSubView.MAIN
        scope.launch {
            busy = true
            statusMessage = null
            try {
                val count = viewModel.exportVaultBackup(uri, passChars)
                statusMessage = if (isArabic) {
                    "تم إنشاء نسخة احتياطية مشفّرة بالكامل ($count عناصر)."
                } else {
                    "Encrypted vault backup saved ($count items)."
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                statusMessage = (if (isArabic) "فشل النسخ الاحتياطي: " else "Backup failed: ") + (error.message ?: "")
            } finally {
                passChars.fill('\u0000')
                busy = false
            }
        }
    }

    var pendingGetContentForBackup by remember { mutableStateOf(false) }

    val handleBackupUriPicked: (Uri?) -> Unit = { uri ->
        setExternalLauncherActive(false)
        pendingGetContentForBackup = false
        lastInteractionMs = System.currentTimeMillis()
        if (uri != null) {
            pendingRestoreUri = uri
            pendingRestoreName = readV9VaultName(context, uri)
            restorePassword = ""
            showRestorePassword = false
            restoreReplaceExisting = false
            subView = V9VaultSubView.RESTORE_PASSWORD
        } else {
            subView = V9VaultSubView.MAIN
        }
    }

    val backupImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
        handleBackupUriPicked
    )

    val picked: (Uri?) -> Unit = { uri ->
        setExternalLauncherActive(false)
        lastInteractionMs = System.currentTimeMillis()
        if (uri != null) {
            pendingUri = uri
            pendingName = readV9VaultName(context, uri)
            subView = V9VaultSubView.IMPORT_CHOICE
        }
    }
    // Register all ActivityResult launchers directly at Composable top level with safe fallbacks for Android 13+.
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia(), picked)
    val imageDocPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), picked)
    val imageGetContentPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent(), picked)
    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), picked)
    val anyFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), picked)
    val fileGetContentPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (pendingGetContentForBackup) {
            handleBackupUriPicked(uri)
        } else {
            picked(uri)
        }
    }

    fun describeLauncherError(error: Throwable): String {
        val detail = error.localizedMessage?.takeIf { it.isNotBlank() }
        val kind = error.javaClass.simpleName
        return if (detail != null) "$kind: $detail" else kind
    }

    fun launchPickerSafely(action: () -> Unit) {
        setExternalLauncherActive(true)
        lastInteractionMs = System.currentTimeMillis()
        try {
            action()
        } catch (error: ActivityNotFoundException) {
            setExternalLauncherActive(false)
            pendingGetContentForBackup = false
            Log.e(VAULT_LOG_TAG, "No activity found to handle vault picker intent", error)
            val reason = describeLauncherError(error)
            statusMessage = if (isArabic) {
                "تعذّر فتح منتقي الملفات أو الصور ($reason)."
            } else {
                "Could not open the system picker ($reason)."
            }
        } catch (error: SecurityException) {
            setExternalLauncherActive(false)
            pendingGetContentForBackup = false
            Log.e(VAULT_LOG_TAG, "SecurityException while launching vault picker", error)
            val reason = describeLauncherError(error)
            statusMessage = if (isArabic) {
                "تم رفض صلاحية فتح المنتقي ($reason)."
            } else {
                "Permission denied while opening the picker ($reason)."
            }
        } catch (error: Exception) {
            setExternalLauncherActive(false)
            pendingGetContentForBackup = false
            Log.e(VAULT_LOG_TAG, "Unexpected error while launching vault picker", error)
            val reason = describeLauncherError(error)
            statusMessage = if (isArabic) {
                "تعذّر فتح منتقي الملفات أو الصور ($reason)."
            } else {
                "Could not open the system picker ($reason)."
            }
        }
    }

    fun launchPickerChain(label: String, vararg attempts: () -> Unit) {
        setExternalLauncherActive(true)
        lastInteractionMs = System.currentTimeMillis()
        var lastError: Throwable? = null
        for ((index, attempt) in attempts.withIndex()) {
            try {
                attempt()
                return
            } catch (error: ActivityNotFoundException) {
                lastError = error
                Log.w(VAULT_LOG_TAG, "$label attempt ${index + 1} unavailable (${error.javaClass.simpleName}), trying fallback", error)
            } catch (error: SecurityException) {
                lastError = error
                Log.w(VAULT_LOG_TAG, "$label attempt ${index + 1} denied (${error.javaClass.simpleName}), trying fallback", error)
            } catch (error: Exception) {
                lastError = error
                Log.w(VAULT_LOG_TAG, "$label attempt ${index + 1} failed (${error.javaClass.simpleName}), trying fallback", error)
            }
        }
        setExternalLauncherActive(false)
        pendingGetContentForBackup = false
        val reason = lastError?.let(::describeLauncherError) ?: "No compatible picker app"
        Log.e(VAULT_LOG_TAG, "$label: all picker attempts failed ($reason)", lastError)
        statusMessage = if (isArabic) {
            "تعذّر فتح منتقي الملفات أو الصور ($reason)."
        } else {
            "Could not open the system picker ($reason)."
        }
    }

    fun removeOriginal(uri: Uri) {
        try {
            val mediaUri = if (uri.authority == "media") uri else runCatching { MediaStore.getMediaUri(context, uri) }.getOrNull()
            if (mediaUri != null && mediaUri.authority == "media") {
                val request = MediaStore.createDeleteRequest(context.contentResolver, listOf(mediaUri))
                setExternalLauncherActive(true)
                statusMessage = if (isArabic) "بانتظار تأكيدك لحذف الملف الأصلي..." else "Waiting for your confirmation to delete the original..."
                deleteRequestLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
            } else if (DocumentsContract.isDocumentUri(context, uri)) {
                val deleted = DocumentsContract.deleteDocument(context.contentResolver, uri)
                statusMessage = if (deleted) {
                    if (isArabic) "حُفظت نسختك المشفّرة وحُذف الملف الأصلي." else "Encrypted copy saved and original removed."
                } else {
                    if (isArabic) "حُفظ الملف بأمان، لكن لم نتمكن من حذف النسخة الأصلية." else "File saved safely, but the original could not be deleted."
                }
            } else {
                statusMessage = if (isArabic) "حُفظت نسختك المشفّرة، ويمكنك حذف النسخة الأصلية يدوياً." else "Encrypted copy saved; you can remove the original manually."
            }
        } catch (_: Exception) {
            setExternalLauncherActive(false)
            statusMessage = if (isArabic) "حُفظ الملف بأمان، لكن تعذّر حذف النسخة الأصلية." else "Saved safely, but the original could not be deleted."
        }
    }

    fun importSelected(moveOriginal: Boolean) {
        val uri = pendingUri ?: return
        pendingUri = null
        subView = V9VaultSubView.MAIN
        scope.launch {
            busy = true
            statusMessage = null
            try {
                viewModel.importVaultFile(uri)
                statusMessage = if (isArabic) "حُفظ الملف داخل الخزينة بتشفير كامل." else "File encrypted and stored in the vault."
                if (moveOriginal) removeOriginal(uri)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                statusMessage = (if (isArabic) "فشل الحفظ: " else "Save failed: ") + (error.message ?: "")
            } finally {
                busy = false
            }
        }
    }

    fun exportSelected(item: VaultItem) {
        exportItem = item
        val mime = item.getMimeType().substringBefore(';').takeIf { '/' in it } ?: "*/*"
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mime
            putExtra(Intent.EXTRA_TITLE, safeV9ExportName(item.getDisplayName()))
        }
        launchPickerSafely { exportLauncher.launch(intent) }
    }

    fun resetToMain() {
        pendingUri = null
        deleteItem = null
        previewItem = null
        editingNoteId = null
        loadedNoteText = null
        selectedIdea = null
        pendingRestoreUri = null
        pendingRestoreName = ""
        backupPassword = ""
        backupConfirmPassword = ""
        showBackupPassword = false
        restorePassword = ""
        showRestorePassword = false
        viewModel.clearVaultPreviewCache()
        subView = V9VaultSubView.MAIN
    }

    val filteredItems = remember(vaultItems, searchQuery, activeFilter) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        vaultItems.filter { item ->
            val mime = cleanMimeOf(item)
            val matchesFilter = when (activeFilter) {
                V9VaultFilter.ALL -> true
                V9VaultFilter.NOTES -> mime.startsWith("text/")
                V9VaultFilter.IMAGES -> mime.startsWith("image/")
                V9VaultFilter.PDF -> mime == "application/pdf"
                V9VaultFilter.FILES -> !mime.startsWith("text/") && !mime.startsWith("image/") && mime != "application/pdf"
            }
            val matchesQuery = q.isEmpty() || item.getDisplayName().lowercase(Locale.ROOT).contains(q)
            matchesFilter && matchesQuery
        }
    }

    Box(
        modifier = Modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.any { it.pressed }) {
                        lastInteractionMs = System.currentTimeMillis()
                    }
                }
            }
        }
    ) {
        V9PageScaffold(
            title = if (isArabic) "الخزينة الآمنة" else "Secure Vault",
            subtitle = if (isArabic) "ملفاتك مشفّرة · تُقفل تلقائياً بعد دقيقتين" else "Encrypted files · Auto-locks after 2m idle",
            isArabic = isArabic,
            onBack = {
                if (subView != V9VaultSubView.MAIN) resetToMain() else onClose()
            },
            testTag = "v9_vault_screen"
        ) {
            when (subView) {
                V9VaultSubView.MAIN -> {
                    item(key = "vault_top_actions") {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            V9ActionPill(
                                label = if (isArabic) "إضافة للخزينة" else "Add to vault",
                                isActive = true,
                                enabled = !busy,
                                onClick = { subView = V9VaultSubView.ADD_MENU },
                                modifier = Modifier.testTag("v9_vault_add")
                            )
                            V9ActionPill(
                                label = if (isArabic) "نسخ احتياطي / استعادة" else "Backup & Restore",
                                enabled = !busy,
                                onClick = { subView = V9VaultSubView.BACKUP_MENU },
                                modifier = Modifier.testTag("v9_vault_backup_btn")
                            )
                            if (vaultItems.isNotEmpty() || legacyIdeas.isNotEmpty()) {
                                V9ActionPill(
                                    label = if (isArabic) "مسح الكل" else "Wipe all",
                                    enabled = !busy,
                                    onClick = { subView = V9VaultSubView.CONFIRM_WIPE },
                                    modifier = Modifier.testTag("v9_vault_wipe")
                                )
                            }
                        }
                    }
                    if (busy) {
                        item(key = "vault_busy") {
                            V9NoteCard(
                                icon = V9IconType.LOCK,
                                title = if (isArabic) "جارٍ تأمين البيانات..." else "Securing data...",
                                text = if (isArabic) "تشفير محلي والتحقق من سلامة الملف." else "Encrypting locally and verifying integrity."
                            )
                        }
                    }
                    if (!statusMessage.isNullOrBlank()) {
                        item(key = "vault_status") {
                            V9NoteCard(icon = V9IconType.CHECK, text = statusMessage.orEmpty())
                        }
                    }
                    if (vaultItems.isNotEmpty()) {
                        item(key = "vault_search") {
                            val palette = LocalV9Palette.current
                            V9GlassTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = if (isArabic) "ابحث في الخزينة..." else "Search vault items...",
                                trailing = if (searchQuery.isNotBlank()) {
                                    {
                                        Text(
                                            text = if (isArabic) "مسح" else "Clear",
                                            color = palette.t2,
                                            fontFamily = V9Fonts.Alexandria,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(V9ChipShape)
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null,
                                                    onClick = { searchQuery = "" }
                                                )
                                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                        )
                                    }
                                } else null,
                                modifier = Modifier.testTag("v9_vault_search")
                            )
                        }
                        item(key = "vault_filters") {
                            val filters = listOf(
                                V9VaultFilter.ALL to (if (isArabic) "الكل" else "All"),
                                V9VaultFilter.NOTES to (if (isArabic) "ملاحظات" else "Notes"),
                                V9VaultFilter.IMAGES to (if (isArabic) "صور" else "Images"),
                                V9VaultFilter.PDF to "PDF",
                                V9VaultFilter.FILES to (if (isArabic) "ملفات" else "Files")
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                filters.forEach { (filter, label) ->
                                    V9FilterChip(
                                        label = label,
                                        selected = activeFilter == filter,
                                        onClick = { activeFilter = filter },
                                        modifier = Modifier.testTag("v9_vault_filter_${filter.name.lowercase(Locale.ROOT)}")
                                    )
                                }
                            }
                        }
                    } else {
                        item(key = "vault_privacy") {
                            V9NoteCard(
                                text = if (isArabic) {
                                    "اضغط على أي عنصر لمعاينته بأمان داخل التطبيق. يستخدم التطبيق منتقي الصور والملفات الآمن في Android للوصول للعنصر الذي تختاره فقط."
                                } else {
                                    "Tap any item to preview it securely in-app. A.SYRIA uses Android's built-in Photo Picker and File Picker for per-item access only."
                                }
                            )
                        }
                    }

                    if (vaultItems.isEmpty() && legacyIdeas.isEmpty()) {
                        item(key = "vault_empty") {
                            V9EmptyState(
                                text = if (isArabic) "الخزينة فارغة. أضف صورة أو ملف PDF أو ملاحظة نصية."
                                else "The vault is empty. Add an image, PDF, or encrypted note."
                            )
                        }
                    } else {
                        if (vaultItems.isNotEmpty()) {
                            if (filteredItems.isEmpty()) {
                                item(key = "vault_no_matches") {
                                    V9EmptyState(
                                        text = if (isArabic) "لا توجد عناصر مطابقة للبحث أو التصنيف."
                                        else "No items match your search or filter."
                                    )
                                }
                            } else {
                                item(key = "vault_items_label") {
                                    V9SectionLabel(
                                        if (isArabic) "العناصر (${filteredItems.size})"
                                        else "Items (${filteredItems.size})"
                                    )
                                }
                                items(items = filteredItems, key = { "vault_${it.id}" }) { item ->
                                    val cleanMime = cleanMimeOf(item)
                                    val rowIcon = when {
                                        cleanMime.startsWith("text/") -> V9IconType.NOTE
                                        cleanMime.startsWith("image/") -> V9IconType.SPARK
                                        cleanMime == "application/pdf" -> V9IconType.BOOK
                                        else -> V9IconType.VAULT
                                    }
                                    V9PageRowCard(
                                        icon = rowIcon,
                                        title = item.getDisplayName(),
                                        subtitle = "${formatV9VaultBytes(item.sizeBytes)} · $cleanMime",
                                        badge = if (isArabic) "معاينة" else "Preview",
                                        onClick = {
                                            previewItem = item
                                            loadedNoteText = null
                                            subView = V9VaultSubView.PREVIEW
                                        },
                                        modifier = Modifier.testTag("v9_vault_item_${item.id}")
                                    )
                                }
                            }
                        }
                        if (legacyIdeas.isNotEmpty() && activeFilter == V9VaultFilter.ALL && searchQuery.isBlank()) {
                            item(key = "vault_ideas_label") {
                                V9SectionLabel(
                                    if (isArabic) "المخططات المحفوظة سابقاً" else "Legacy blueprints"
                                )
                            }
                            items(items = legacyIdeas, key = { "idea_${it.id}" }) { idea ->
                                V9PageRowCard(
                                    icon = V9IconType.BOOK,
                                    title = idea.getDecryptedTitle(),
                                    subtitle = if (isArabic) "اضغط للمعاينة أو الحذف" else "Tap to view or delete",
                                    onClick = {
                                        selectedIdea = idea
                                        subView = V9VaultSubView.VIEW_IDEA
                                    }
                                )
                            }
                        }
                    }
                }

                V9VaultSubView.PREVIEW -> {
                    val target = previewItem
                    if (target != null) {
                        val cleanMime = cleanMimeOf(target)
                        val isTextNote = cleanMime.startsWith("text/")
                        item(key = "vault_preview_header") {
                            V9NoteCard(
                                icon = when {
                                    isTextNote -> V9IconType.NOTE
                                    cleanMime.startsWith("image/") -> V9IconType.SPARK
                                    cleanMime == "application/pdf" -> V9IconType.BOOK
                                    else -> V9IconType.VAULT
                                },
                                title = target.getDisplayName(),
                                text = "${formatV9VaultBytes(target.sizeBytes)} · $cleanMime"
                            )
                        }
                        item(key = "vault_preview_body_${target.id}") {
                            V9VaultPreviewContent(
                                item = target,
                                viewModel = viewModel,
                                isArabic = isArabic,
                                onTextLoaded = { loadedNoteText = it }
                            )
                        }
                        item(key = "vault_preview_actions") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (isTextNote && loadedNoteText != null) {
                                    V9ActionPill(
                                        label = if (isArabic) "تحرير" else "Edit",
                                        isActive = true,
                                        onClick = {
                                            editingNoteId = target.id
                                            noteTitle = target.getDisplayName()
                                            noteBody = loadedNoteText.orEmpty()
                                            subView = V9VaultSubView.TEXT_EDITOR
                                        },
                                        modifier = Modifier.weight(1f).testTag("v9_vault_preview_edit")
                                    )
                                }
                                V9ActionPill(
                                    label = if (isArabic) "تصدير" else "Export",
                                    isActive = !isTextNote || loadedNoteText == null,
                                    onClick = { exportSelected(target) },
                                    modifier = Modifier.weight(1f).testTag("v9_vault_preview_export")
                                )
                                V9ActionPill(
                                    label = if (isArabic) "حذف" else "Delete",
                                    onClick = {
                                        viewModel.clearVaultPreviewCache()
                                        deleteItem = target
                                        previewItem = null
                                        subView = V9VaultSubView.CONFIRM_DELETE
                                    },
                                    modifier = Modifier.weight(1f).testTag("v9_vault_preview_delete")
                                )
                            }
                        }
                    }
                }

                V9VaultSubView.ADD_MENU -> {
                    item(key = "vault_add_label") {
                        V9SectionLabel(if (isArabic) "ماذا تريد حفظه؟" else "What would you like to save?")
                    }
                    item(key = "vault_pick_image") {
                        V9PageRowCard(
                            icon = V9IconType.SPARK,
                            title = if (isArabic) "اختيار صورة" else "Choose image",
                            subtitle = if (isArabic) "منتقي صور Android الآمن دون صلاحيات تخزين شاملة" else "Zero-permission Android Photo Picker",
                            onClick = {
                                pendingGetContentForBackup = false
                                launchPickerChain(
                                    "image_picker",
                                    {
                                        imagePicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    { imageDocPicker.launch(arrayOf("image/*")) },
                                    { imageGetContentPicker.launch("image/*") }
                                )
                            }
                        )
                    }
                    item(key = "vault_pick_pdf") {
                        V9PageRowCard(
                            icon = V9IconType.BOOK,
                            title = if (isArabic) "اختيار PDF أو مستند نصي" else "Choose PDF or text document",
                            subtitle = if (isArabic) "تشفير ومعاينة ملفات PDF والنصوص داخل التطبيق" else "Encrypt and preview PDFs or notes in-app",
                            onClick = {
                                pendingGetContentForBackup = false
                                launchPickerChain(
                                    "pdf_doc_picker",
                                    { docPicker.launch(arrayOf("application/pdf", "text/plain", "text/*")) },
                                    { fileGetContentPicker.launch("application/pdf") },
                                    { fileGetContentPicker.launch("*/*") }
                                )
                            }
                        )
                    }
                    item(key = "vault_pick_file") {
                        V9PageRowCard(
                            icon = V9IconType.VAULT,
                            title = if (isArabic) "اختيار أي ملف" else "Choose any file",
                            subtitle = if (isArabic) "تشفير أي ملف عبر مدير ملفات Android" else "Encrypt any file via Android file picker",
                            onClick = {
                                pendingGetContentForBackup = false
                                launchPickerChain(
                                    "any_file_picker",
                                    { anyFilePicker.launch(arrayOf("*/*")) },
                                    { fileGetContentPicker.launch("*/*") }
                                )
                            }
                        )
                    }
                    item(key = "vault_open_note") {
                        V9PageRowCard(
                            icon = V9IconType.NOTE,
                            title = if (isArabic) "كتابة نص أو ملاحظة" else "Write encrypted note",
                            subtitle = if (isArabic) "حفظ نص مشفّر داخل الخزينة" else "Save text encrypted in the vault",
                            onClick = {
                                editingNoteId = null
                                noteTitle = ""
                                noteBody = ""
                                subView = V9VaultSubView.TEXT_EDITOR
                            }
                        )
                    }
                }

                V9VaultSubView.TEXT_EDITOR -> {
                    val isEditing = editingNoteId != null
                    item(key = "vault_note_header") {
                        V9SectionLabel(
                            if (isEditing) {
                                if (isArabic) "تحرير الملاحظة المشفّرة" else "Edit Encrypted Note"
                            } else {
                                if (isArabic) "ملاحظة مشفّرة جديدة" else "New Encrypted Note"
                            }
                        )
                    }
                    item(key = "vault_note_title") {
                        V9GlassTextField(
                            value = noteTitle,
                            onValueChange = { noteTitle = it },
                            label = if (isArabic) "عنوان الملاحظة" else "Note title",
                            placeholder = if (isArabic) "اسم النص" else "Title"
                        )
                    }
                    item(key = "vault_note_body") {
                        V9GlassTextField(
                            value = noteBody,
                            onValueChange = { noteBody = it },
                            label = if (isArabic) "المحتوى" else "Content",
                            placeholder = if (isArabic) "اكتب النص المراد تشفيره..." else "Enter text to encrypt...",
                            singleLine = false,
                            minLines = 6
                        )
                    }
                    item(key = "vault_note_actions") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            V9ActionPill(
                                label = if (isArabic) "إلغاء" else "Cancel",
                                onClick = ::resetToMain,
                                modifier = Modifier.weight(1f)
                            )
                            V9ActionPill(
                                label = if (isEditing) {
                                    if (isArabic) "حفظ التعديل" else "Save changes"
                                } else {
                                    if (isArabic) "حفظ مشفّر" else "Save encrypted"
                                },
                                isActive = noteTitle.isNotBlank() && noteBody.isNotBlank() && !busy,
                                enabled = noteTitle.isNotBlank() && noteBody.isNotBlank() && !busy,
                                onClick = {
                                    val t = noteTitle.trim()
                                    val b = noteBody.trim()
                                    val editId = editingNoteId
                                    if (t.isNotEmpty() && b.isNotEmpty()) {
                                        editingNoteId = null
                                        previewItem = null
                                        loadedNoteText = null
                                        subView = V9VaultSubView.MAIN
                                        scope.launch {
                                            busy = true
                                            try {
                                                if (editId != null) {
                                                    viewModel.updateVaultText(editId, t, b)
                                                    statusMessage = if (isArabic) "تم تحديث الملاحظة وإعادة تشفيرها." else "Note updated and re-encrypted."
                                                } else {
                                                    viewModel.saveVaultText(t, b)
                                                    statusMessage = if (isArabic) "حُفظ النص مشفّراً داخل الخزينة." else "Text encrypted and saved."
                                                }
                                            } catch (cancelled: CancellationException) {
                                                throw cancelled
                                            } catch (error: Exception) {
                                                statusMessage = (if (isArabic) "فشل الحفظ: " else "Save failed: ") + (error.message ?: "")
                                            } finally {
                                                busy = false
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f).testTag("v9_vault_note_save")
                            )
                        }
                    }
                }

                V9VaultSubView.IMPORT_CHOICE -> {
                    item(key = "vault_import_note") {
                        V9NoteCard(
                            icon = V9IconType.LOCK,
                            title = pendingName,
                            text = if (isArabic) {
                                "يمكنك حفظ نسخة داخل الخزينة مع إبقاء الملف الأصلي، أو نقله وحذف الأصلي بعد الحفظ."
                            } else {
                                "Store a protected copy and keep the original, or move it and remove the original."
                            }
                        )
                    }
                    item(key = "vault_import_actions") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            V9ActionPill(
                                label = if (isArabic) "حفظ نسخة" else "Keep copy",
                                isActive = true,
                                onClick = { importSelected(false) },
                                modifier = Modifier.weight(1f)
                            )
                            V9ActionPill(
                                label = if (isArabic) "نقل الملف" else "Move file",
                                onClick = { importSelected(true) },
                                modifier = Modifier.weight(1f)
                            )
                            V9ActionPill(
                                label = if (isArabic) "إلغاء" else "Cancel",
                                onClick = ::resetToMain
                            )
                        }
                    }
                }

                V9VaultSubView.CONFIRM_DELETE -> {
                    item(key = "vault_delete_note") {
                        V9NoteCard(
                            icon = V9IconType.DELETE,
                            title = if (isArabic) "حذف من الخزينة؟" else "Delete from vault?",
                            text = deleteItem?.getDisplayName().orEmpty() + "\n" +
                                if (isArabic) "سيُحذف الملف المشفّر من التطبيق فقط."
                                else "Only the encrypted vault copy will be deleted."
                        )
                    }
                    item(key = "vault_delete_actions") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            V9ActionPill(
                                label = if (isArabic) "إلغاء" else "Cancel",
                                onClick = ::resetToMain,
                                modifier = Modifier.weight(1f)
                            )
                            V9ActionPill(
                                label = if (isArabic) "حذف" else "Delete",
                                isActive = true,
                                onClick = {
                                    val item = deleteItem
                                    resetToMain()
                                    if (item != null) scope.launch {
                                        busy = true
                                        try {
                                            viewModel.deleteVaultItem(item.id)
                                            statusMessage = if (isArabic) "حُذف العنصر من الخزينة." else "Item deleted from the vault."
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (error: Exception) {
                                            statusMessage = error.message ?: "Delete failed"
                                        } finally {
                                            busy = false
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                V9VaultSubView.CONFIRM_WIPE -> {
                    item(key = "vault_wipe_note") {
                        V9NoteCard(
                            icon = V9IconType.DELETE,
                            title = if (isArabic) "مسح الخزينة بالكامل؟" else "Wipe entire vault?",
                            text = if (isArabic) {
                                "سيُحذف كل المحتوى المشفّر والمخططات القديمة من هذا الجهاز ولا يمكن التراجع."
                            } else {
                                "All encrypted items and legacy blueprints will be permanently deleted."
                            }
                        )
                    }
                    item(key = "vault_wipe_actions") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            V9ActionPill(
                                label = if (isArabic) "إلغاء" else "Cancel",
                                onClick = ::resetToMain,
                                modifier = Modifier.weight(1f)
                            )
                            V9ActionPill(
                                label = if (isArabic) "تأكيد المسح" else "Confirm wipe",
                                isActive = true,
                                onClick = {
                                    resetToMain()
                                    scope.launch {
                                        busy = true
                                        try {
                                            viewModel.wipeVault()
                                            statusMessage = if (isArabic) "تم مسح محتويات الخزينة." else "The vault was cleared."
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (error: Exception) {
                                            statusMessage = error.message ?: "Vault wipe failed"
                                        } finally {
                                            busy = false
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                V9VaultSubView.VIEW_IDEA -> {
                    selectedIdea?.let { idea ->
                        item(key = "idea_head") {
                            V9NoteCard(
                                icon = V9IconType.BOOK,
                                title = idea.getDecryptedTitle(),
                                text = idea.getDecryptedCategory()
                            )
                        }
                        item(key = "idea_orig") {
                            V9NoteCard(text = idea.getDecryptedOriginalIdea())
                        }
                        item(key = "idea_bp") {
                            V9NoteCard(text = idea.getDecryptedGeminiBlueprint())
                        }
                        item(key = "idea_actions") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                V9ActionPill(
                                    label = if (isArabic) "إغلاق" else "Close",
                                    onClick = ::resetToMain,
                                    modifier = Modifier.weight(1f)
                                )
                                V9ActionPill(
                                    label = if (isArabic) "حذف" else "Delete",
                                    isActive = true,
                                    onClick = {
                                        viewModel.deleteIdea(idea.id)
                                        resetToMain()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                V9VaultSubView.BACKUP_MENU -> {
                    item(key = "vault_backup_info") {
                        V9NoteCard(
                            icon = V9IconType.LOCK,
                            title = if (isArabic) "نسخ احتياطي محمول ومشفّر" else "Portable Encrypted Backup",
                            text = if (isArabic) {
                                "يتم تجميع كل ملفات الخزينة في ملف واحد بحماية عالية بكلمة مرورك لتتمكن من استعادتها على أي جهاز."
                            } else {
                                "All vault items are bundled into one file protected by your password so you can restore them on any device."
                            }
                        )
                    }
                    item(key = "vault_backup_export_row") {
                        V9PageRowCard(
                            icon = V9IconType.VAULT,
                            title = if (isArabic) "إنشاء نسخة احتياطية مشفّرة" else "Create encrypted backup",
                            subtitle = if (vaultItems.isEmpty()) {
                                if (isArabic) "أضف عنصراً واحداً على الأقل أولاً" else "Add at least one vault item first"
                            } else {
                                if (isArabic) "حفظ نسخة احتياطية مشفّرة (${vaultItems.size} عناصر)" else "Save an encrypted backup (${vaultItems.size} items)"
                            },
                            badge = if (isArabic) "تصدير" else "Export",
                            onClick = if (vaultItems.isNotEmpty() && !busy) {
                                {
                                    backupPassword = ""
                                    backupConfirmPassword = ""
                                    showBackupPassword = false
                                    subView = V9VaultSubView.BACKUP_PASSWORD
                                }
                            } else null,
                            modifier = Modifier.testTag("v9_vault_backup_create")
                        )
                    }
                    item(key = "vault_backup_import_row") {
                        V9PageRowCard(
                            icon = V9IconType.KEY,
                            title = if (isArabic) "استعادة من نسخة احتياطية" else "Restore from backup",
                            subtitle = if (isArabic) "اختر ملف النسخة الاحتياطية وافتحه بكلمة المرور" else "Choose your backup file and unlock with its password",
                            badge = if (isArabic) "استيراد" else "Restore",
                            onClick = if (!busy) {
                                {
                                    launchPickerChain(
                                        "backup_import_picker",
                                        {
                                            pendingGetContentForBackup = false
                                            backupImportLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                                        },
                                        {
                                            pendingGetContentForBackup = true
                                            fileGetContentPicker.launch("*/*")
                                        }
                                    )
                                }
                            } else null,
                            modifier = Modifier.testTag("v9_vault_backup_restore")
                        )
                    }
                }

                V9VaultSubView.BACKUP_PASSWORD -> {
                    val lengthOk = backupPassword.length >= 6
                    val matchOk = backupPassword == backupConfirmPassword
                    val canSave = lengthOk && matchOk && !busy
                    item(key = "vault_backup_pwd_info") {
                        V9NoteCard(
                            icon = V9IconType.KEY,
                            title = if (isArabic) "تعيين كلمة مرور النسخة" else "Set backup password",
                            text = if (isArabic) {
                                "لا يمكن استعادة الملف دون هذه الكلمة؛ احفظها في مكان آمن (6 أحرف على الأقل)."
                            } else {
                                "You cannot recover this backup without this password (at least 6 characters)."
                            }
                        )
                    }
                    item(key = "vault_backup_pwd_field") {
                        val palette = LocalV9Palette.current
                        V9GlassTextField(
                            value = backupPassword,
                            onValueChange = { backupPassword = it },
                            label = if (isArabic) "كلمة المرور" else "Password",
                            placeholder = if (isArabic) "6 أحرف أو أكثر..." else "6+ characters...",
                            isPassword = !showBackupPassword,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailing = {
                                Text(
                                    text = if (showBackupPassword) {
                                        if (isArabic) "إخفاء" else "Hide"
                                    } else {
                                        if (isArabic) "إظهار" else "Show"
                                    },
                                    color = palette.t2,
                                    fontFamily = V9Fonts.Alexandria,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(V9ChipShape)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = { showBackupPassword = !showBackupPassword }
                                        )
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            },
                            modifier = Modifier.testTag("v9_vault_backup_pwd_input")
                        )
                    }
                    item(key = "vault_backup_pwd_confirm") {
                        V9GlassTextField(
                            value = backupConfirmPassword,
                            onValueChange = { backupConfirmPassword = it },
                            label = if (isArabic) "تأكيد كلمة المرور" else "Confirm password",
                            placeholder = if (isArabic) "أعد إدخال كلمة المرور" else "Re-enter password",
                            isPassword = !showBackupPassword,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.testTag("v9_vault_backup_pwd_confirm")
                        )
                    }
                    if (backupConfirmPassword.isNotEmpty() && !matchOk) {
                        item(key = "vault_backup_pwd_mismatch") {
                            V9NoteCard(
                                icon = V9IconType.ALERT,
                                text = if (isArabic) "كلمتا المرور غير متطابقتين." else "Passwords do not match."
                            )
                        }
                    }
                    item(key = "vault_backup_pwd_actions") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            V9ActionPill(
                                label = if (isArabic) "إلغاء" else "Cancel",
                                onClick = ::resetToMain,
                                modifier = Modifier.weight(1f)
                            )
                            V9ActionPill(
                                label = if (isArabic) "حفظ ملف النسخة" else "Create backup file",
                                isActive = canSave,
                                enabled = canSave,
                                onClick = {
                                    val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                                    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                        addCategory(Intent.CATEGORY_OPENABLE)
                                        type = "application/octet-stream"
                                        putExtra(Intent.EXTRA_TITLE, "asyria-vault-backup-$stamp.asvb")
                                    }
                                    launchPickerSafely { backupExportLauncher.launch(intent) }
                                },
                                modifier = Modifier.weight(1f).testTag("v9_vault_backup_save_btn")
                            )
                        }
                    }
                }

                V9VaultSubView.RESTORE_PASSWORD -> {
                    val targetUri = pendingRestoreUri
                    val canRestore = targetUri != null && restorePassword.isNotEmpty() && !busy
                    item(key = "vault_restore_info") {
                        V9NoteCard(
                            icon = V9IconType.LOCK,
                            title = pendingRestoreName.ifBlank {
                                if (isArabic) "ملف النسخة الاحتياطية" else "Backup archive"
                            },
                            text = if (isArabic) {
                                "أدخل كلمة المرور لفتح النسخة والتحقق منها قبل الاستعادة."
                            } else {
                                "Enter your password to unlock and verify this backup before restoring."
                            }
                        )
                    }
                    item(key = "vault_restore_pwd_field") {
                        val palette = LocalV9Palette.current
                        V9GlassTextField(
                            value = restorePassword,
                            onValueChange = { restorePassword = it },
                            label = if (isArabic) "كلمة مرور النسخة" else "Backup password",
                            placeholder = if (isArabic) "أدخل كلمة المرور..." else "Enter password...",
                            isPassword = !showRestorePassword,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailing = {
                                Text(
                                    text = if (showRestorePassword) {
                                        if (isArabic) "إخفاء" else "Hide"
                                    } else {
                                        if (isArabic) "إظهار" else "Show"
                                    },
                                    color = palette.t2,
                                    fontFamily = V9Fonts.Alexandria,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(V9ChipShape)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = { showRestorePassword = !showRestorePassword }
                                        )
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            },
                            modifier = Modifier.testTag("v9_vault_restore_pwd_input")
                        )
                    }
                    item(key = "vault_restore_mode") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            V9SectionLabel(if (isArabic) "طريقة الاستعادة" else "Restore mode")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                V9FilterChip(
                                    label = if (isArabic) "دمج مع الحالية" else "Merge with current",
                                    selected = !restoreReplaceExisting,
                                    onClick = { restoreReplaceExisting = false },
                                    modifier = Modifier.testTag("v9_vault_restore_merge")
                                )
                                V9FilterChip(
                                    label = if (isArabic) "استبدال الحالية" else "Replace current",
                                    selected = restoreReplaceExisting,
                                    onClick = { restoreReplaceExisting = true },
                                    modifier = Modifier.testTag("v9_vault_restore_replace")
                                )
                            }
                        }
                    }
                    item(key = "vault_restore_actions") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            V9ActionPill(
                                label = if (isArabic) "إلغاء" else "Cancel",
                                onClick = ::resetToMain,
                                modifier = Modifier.weight(1f)
                            )
                            V9ActionPill(
                                label = if (isArabic) "فتح واستعادة" else "Unlock & restore",
                                isActive = canRestore,
                                enabled = canRestore,
                                onClick = {
                                    val src = targetUri ?: return@V9ActionPill
                                    val passChars = restorePassword.toCharArray()
                                    val replace = restoreReplaceExisting
                                    resetToMain()
                                    scope.launch {
                                        busy = true
                                        statusMessage = null
                                        try {
                                            val count = viewModel.importVaultBackup(src, passChars, replace)
                                            statusMessage = if (isArabic) {
                                                "تمت استعادة $count عناصر بنجاح."
                                            } else {
                                                "Successfully restored $count items."
                                            }
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (error: Exception) {
                                            statusMessage = (if (isArabic) "فشلت الاستعادة: " else "Restore failed: ") + (error.message ?: "")
                                        } finally {
                                            passChars.fill('\u0000')
                                            busy = false
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f).testTag("v9_vault_restore_confirm_btn")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun V9VaultPreviewContent(
    item: VaultItem,
    viewModel: DashboardViewModel,
    isArabic: Boolean,
    onTextLoaded: (String) -> Unit
) {
    val palette = LocalV9Palette.current
    val cleanMime = remember(item.id) { cleanMimeOf(item) }
    var state by remember(item.id) { mutableStateOf<V9VaultPreviewState>(V9VaultPreviewState.Loading) }

    LaunchedEffect(item.id, cleanMime) {
        state = V9VaultPreviewState.Loading
        state = try {
            when {
                cleanMime.startsWith("text/") -> {
                    val (_, bytes) = viewModel.readVaultBytes(item.id)
                    val content = String(bytes, Charsets.UTF_8)
                    onTextLoaded(content)
                    V9VaultPreviewState.TextNote(content)
                }
                cleanMime.startsWith("image/") -> {
                    val (_, bytes) = viewModel.readVaultBytes(item.id)
                    val bitmap = withContext(Dispatchers.Default) {
                        decodeSampledBitmap(bytes, maxDimPx = 1800)
                    }
                    bytes.fill(0)
                    if (bitmap != null) V9VaultPreviewState.ImageBitmap(bitmap)
                    else V9VaultPreviewState.Error(
                        if (isArabic) "تعذّر فك ترميز الصورة." else "Unable to decode image."
                    )
                }
                cleanMime == "application/pdf" -> {
                    val (_, file) = viewModel.decryptVaultPdfForPreview(item.id)
                    val pages = withContext(Dispatchers.IO) {
                        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                            PdfRenderer(pfd).use { renderer -> renderer.pageCount }
                        }
                    }
                    if (pages > 0) V9VaultPreviewState.PdfDocument(file, pages)
                    else {
                        viewModel.clearVaultPreviewCache()
                        V9VaultPreviewState.Error(
                            if (isArabic) "ملف PDF فارغ أو تالف." else "PDF is empty or unreadable."
                        )
                    }
                }
                else -> V9VaultPreviewState.Unsupported(cleanMime)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            viewModel.clearVaultPreviewCache()
            V9VaultPreviewState.Error(
                error.message ?: if (isArabic) "تعذّر فتح المعاينة." else "Unable to preview this item."
            )
        }
    }

    DisposableEffect(item.id) {
        onDispose {
            val current = state
            if (current is V9VaultPreviewState.ImageBitmap && !current.bitmap.isRecycled) {
                current.bitmap.recycle()
            }
            viewModel.clearVaultPreviewCache()
        }
    }

    when (val current = state) {
        V9VaultPreviewState.Loading -> {
            V9NoteCard(
                icon = V9IconType.LOCK,
                title = if (isArabic) "جارٍ فتح الملف بأمان..." else "Opening securely...",
                text = if (isArabic) "يتم التحقق من سلامة الملف قبل العرض." else "Verifying the file before display."
            )
        }
        is V9VaultPreviewState.TextNote -> {
            V9GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("v9_vault_preview_text"),
                shape = V9NoteShape,
                borderWidth = 1.1.dp,
                contentAlignment = Alignment.TopStart
            ) {
                SelectionContainer {
                    Text(
                        text = current.content,
                        color = palette.ink,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Light,
                        fontSize = 14.sp,
                        lineHeight = 24.sp,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        }
        is V9VaultPreviewState.ImageBitmap -> {
            V9GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 200.dp, max = 520.dp)
                    .testTag("v9_vault_preview_image"),
                shape = V9NoteShape,
                borderWidth = 1.1.dp
            ) {
                V9ZoomableMediaBox(
                    isArabic = isArabic,
                    resetKey = item.id
                ) {
                    Image(
                        bitmap = current.bitmap.asImageBitmap(),
                        contentDescription = item.getDisplayName(),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp)
                    )
                }
            }
        }
        is V9VaultPreviewState.PdfDocument -> {
            V9VaultPdfViewer(
                tempFile = current.tempFile,
                pageCount = current.pageCount,
                displayName = item.getDisplayName(),
                isArabic = isArabic
            )
        }
        is V9VaultPreviewState.Unsupported -> {
            V9NoteCard(
                icon = V9IconType.INFO,
                title = if (isArabic) "لا تتوفر معاينة مباشرة" else "Direct preview unavailable",
                text = if (isArabic) {
                    "نوع الملف (${current.mimeType}) مدعوم للتخزين المشفّر. استخدم «تصدير» لفتحه بتطبيق مناسب."
                } else {
                    "File type (${current.mimeType}) is stored encrypted. Use Export to open it in an external viewer."
                }
            )
        }
        is V9VaultPreviewState.Error -> {
            V9NoteCard(
                icon = V9IconType.ALERT,
                title = if (isArabic) "تعذّرت المعاينة" else "Preview failed",
                text = current.message
            )
        }
    }
}

@Composable
private fun V9ZoomableMediaBox(
    isArabic: Boolean,
    resetKey: Any,
    content: @Composable () -> Unit
) {
    val palette = LocalV9Palette.current
    var scale by remember(resetKey) { mutableFloatStateOf(1f) }
    var offset by remember(resetKey) { mutableStateOf(Offset.Zero) }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds()
                .pointerInput(resetKey) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1.2f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2.4f
                            }
                        }
                    )
                }
                .pointerInput(resetKey) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = nextScale
                        offset = if (nextScale <= 1.01f) {
                            Offset.Zero
                        } else {
                            val maxX = size.width * (nextScale - 1f) * 0.5f
                            val maxY = size.height * (nextScale - 1f) * 0.5f
                            Offset(
                                x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                                y = (offset.y + pan.y).coerceIn(-maxY, maxY)
                            )
                        }
                    }
                }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
            contentAlignment = Alignment.Center
        ) {
            content()
        }
        Text(
            text = if (scale > 1.05f) {
                if (isArabic) "انقر مرتين لإعادة الحجم (${String.format(Locale.ROOT, "%.1fx", scale)})"
                else "Double-tap to reset (${String.format(Locale.ROOT, "%.1fx", scale)})"
            } else {
                if (isArabic) "اسحب بإصبعين للتكبير أو انقر مرتين"
                else "Pinch or double-tap to zoom"
            },
            color = palette.soft.copy(alpha = 0.78f),
            fontFamily = V9Fonts.Alexandria,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 6.dp, bottom = 8.dp)
        )
    }
}

@Composable
private fun V9VaultPdfViewer(
    tempFile: File,
    pageCount: Int,
    displayName: String,
    isArabic: Boolean
) {
    val palette = LocalV9Palette.current
    var pageIndex by remember(tempFile) { mutableIntStateOf(0) }
    var renderedBitmap by remember(tempFile) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(tempFile, pageIndex) {
        val nextBitmap = withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val safeIdx = pageIndex.coerceIn(0, renderer.pageCount - 1)
                        renderer.openPage(safeIdx).use { page ->
                            val targetWidth = 1280
                            val scale = targetWidth.toFloat() / page.width.coerceAtLeast(1)
                            val targetHeight = (page.height * scale).toInt().coerceIn(200, 2200)
                            val bmp = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bmp
                        }
                    }
                }
            }.getOrNull()
        }
        val previous = renderedBitmap
        renderedBitmap = nextBitmap
        if (previous != null && previous !== nextBitmap && !previous.isRecycled) {
            previous.recycle()
        }
    }

    DisposableEffect(tempFile) {
        onDispose {
            renderedBitmap?.let { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
            renderedBitmap = null
        }
    }

    V9GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("v9_vault_preview_pdf"),
        shape = V9NoteShape,
        borderWidth = 1.1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val bmp = renderedBitmap
            if (bmp != null && !bmp.isRecycled) {
                V9ZoomableMediaBox(
                    isArabic = isArabic,
                    resetKey = "${tempFile.name}_$pageIndex"
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.White)
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "$displayName ${pageIndex + 1}/$pageCount",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat())
                        )
                    }
                }
            } else {
                Text(
                    text = if (isArabic) "جارٍ عرض الصفحة..." else "Rendering page...",
                    color = palette.soft,
                    fontFamily = V9Fonts.Alexandria,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 32.dp)
                )
            }

            if (pageCount > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    V9ActionPill(
                        label = if (isArabic) "السابقة" else "Prev",
                        enabled = pageIndex > 0,
                        onClick = { if (pageIndex > 0) pageIndex -= 1 },
                        modifier = Modifier.testTag("v9_vault_pdf_prev")
                    )
                    Text(
                        text = "${pageIndex + 1} / $pageCount",
                        color = palette.t1,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp
                    )
                    V9ActionPill(
                        label = if (isArabic) "التالية" else "Next",
                        enabled = pageIndex < pageCount - 1,
                        onClick = { if (pageIndex < pageCount - 1) pageIndex += 1 },
                        modifier = Modifier.testTag("v9_vault_pdf_next")
                    )
                }
            }
        }
    }
}

private fun cleanMimeOf(item: VaultItem): String =
    item.getMimeType().substringBefore(';').trim().lowercase(Locale.ROOT)

private fun decodeSampledBitmap(bytes: ByteArray, maxDimPx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / sample > maxDimPx || bounds.outHeight / sample > maxDimPx) {
        sample *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}

private fun readV9VaultName(context: Context, uri: Uri): String {
    val name = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else {
                null
            }
        }
    } catch (error: SecurityException) {
        Log.w(VAULT_LOG_TAG, "Cannot query display name for URI due to SecurityException", error)
        null
    } catch (error: Exception) {
        Log.w(VAULT_LOG_TAG, "Failed to query display name for URI", error)
        null
    }
    return name?.takeIf { it.isNotBlank() }?.take(240)
        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }?.take(240)
        ?: "vault-item"
}

private fun safeV9ExportName(name: String): String =
    name.substringAfterLast('/').substringAfterLast('\\')
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        .take(120).ifBlank { "vault-export" }

private fun formatV9VaultBytes(bytes: Long): String = when {
    bytes < 1024L -> "${bytes} B"
    bytes < 1024L * 1024L -> String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0)
    bytes < 1024L * 1024L * 1024L -> String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0))
    else -> String.format(Locale.ROOT, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
}
