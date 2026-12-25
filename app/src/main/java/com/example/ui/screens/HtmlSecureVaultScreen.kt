package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.data.database.InventorIdea
import com.example.data.database.VaultItem
import com.example.ui.viewmodel.DashboardViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private enum class VaultSubView {
    MAIN, ADD_MENU, TEXT_EDITOR, IMPORT_CHOICE, CONFIRM_DELETE, CONFIRM_WIPE, VIEW_IDEA
}

@Composable
fun HtmlSecureVaultScreen(
    viewModel: DashboardViewModel,
    isArabic: Boolean,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val isAmber = remember(context) { HtmlThemePrefs.isAmber(context) }

    // Preserve FLAG_SECURE screenshot/recents protection while the vault is open.
    DisposableEffect(activity) {
        val window = activity?.window
        val wasSecure = (window?.attributes?.flags?.and(WindowManager.LayoutParams.FLAG_SECURE) ?: 0) != 0
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            if (window != null && !wasSecure) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    val scope = rememberCoroutineScope()
    val vaultItems by viewModel.vaultItems.collectAsState()
    val legacyIdeas by viewModel.savedIdeas.collectAsState()

    var subView by remember { mutableStateOf(VaultSubView.MAIN) }
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var pendingName by remember { mutableStateOf("") }
    var exportItem by remember { mutableStateOf<VaultItem?>(null) }
    var deleteItem by remember { mutableStateOf<VaultItem?>(null) }
    var selectedIdea by remember { mutableStateOf<InventorIdea?>(null) }
    var busy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var clearDraftSignal by remember { mutableIntStateOf(0) }

    val deleteRequestLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        statusMessage = if (result.resultCode == Activity.RESULT_OK) {
            if (isArabic) "وافق Android على حذف الأصل من المعرض." else "Android approved deletion of the original media."
        } else {
            if (isArabic) "بقي الأصل في المعرض؛ لم تتم الموافقة على الحذف." else "The original remains in the gallery; deletion was not approved."
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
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

    val picked: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            pendingUri = uri
            pendingName = readVaultDisplayName(context, uri)
            subView = VaultSubView.IMPORT_CHOICE
        }
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), picked)
    val anyFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), picked)

    fun removeOriginal(uri: Uri) {
        try {
            val mediaUri = if (uri.authority == "media") uri else runCatching { MediaStore.getMediaUri(context, uri) }.getOrNull()
            if (mediaUri != null && mediaUri.authority == "media") {
                val request = MediaStore.createDeleteRequest(context.contentResolver, listOf(mediaUri))
                statusMessage = if (isArabic) "بانتظار تأكيد Android لحذف الأصل..." else "Waiting for Android approval to delete the original..."
                deleteRequestLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
            } else if (DocumentsContract.isDocumentUri(context, uri)) {
                val deleted = DocumentsContract.deleteDocument(context.contentResolver, uri)
                statusMessage = if (deleted) {
                    if (isArabic) "حُفظ الملف مشفّراً وأُزيل الأصل." else "Encrypted copy saved and original removed."
                } else {
                    if (isArabic) "حُفظ الملف، لكن مزوّد الملفات لم يسمح بحذف الأصل." else "File saved, but document provider did not remove the original."
                }
            } else {
                statusMessage = if (isArabic) "حُفظت النسخة المشفّرة، لكن مصدر الملف لا يدعم الحذف." else "Encrypted copy saved, but this source does not support deletion."
            }
        } catch (_: Exception) {
            statusMessage = if (isArabic) "تم الحفظ المشفّر، لكن تعذّر حذف الأصل." else "Encrypted copy saved, but original could not be deleted."
        }
    }

    fun importSelected(moveOriginal: Boolean) {
        val uri = pendingUri ?: return
        pendingUri = null
        subView = VaultSubView.MAIN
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
            putExtra(Intent.EXTRA_TITLE, safeVaultExportName(item.getDisplayName()))
        }
        exportLauncher.launch(intent)
    }

    val payload = remember(
        isArabic, subView, vaultItems, legacyIdeas, pendingName,
        deleteItem, selectedIdea, busy, statusMessage
    ) {
        val blocks = JSONArray()
        when (subView) {
            VaultSubView.MAIN -> {
                blocks.put(
                    pageBlock("actions") {
                        put("items", JSONArray().apply {
                            put(pageActionBtn(if (isArabic) "إضافة إلى الخزينة" else "Add to vault", "open_add", disabled = busy))
                            if (vaultItems.isNotEmpty() || legacyIdeas.isNotEmpty()) {
                                put(pageActionBtn(if (isArabic) "مسح الكل" else "Wipe all", "ask_wipe", disabled = busy))
                            }
                        })
                    }
                )
                if (busy) {
                    blocks.put(
                        pageBlock("note") {
                            put("icon", "shield")
                            put("title", if (isArabic) "جارٍ تأمين البيانات..." else "Securing data...")
                            put("text", if (isArabic) "تشفير محلي والتحقق من سلامة الملف." else "Encrypting locally and verifying integrity.")
                        }
                    )
                }
                if (!statusMessage.isNullOrBlank()) {
                    blocks.put(pageBlock("note") { put("icon", "shield"); put("text", statusMessage) })
                }
                blocks.put(
                    pageBlock("note") {
                        put(
                            "text",
                            if (isArabic) "تُخزّن البيانات محلياً ومشفّرة على هذا الجهاز فقط. صدّر نسخة خارجية عند الحاجة."
                            else "Vault data stays encrypted on this device only. Export a copy when needed."
                        )
                    }
                )
                if (vaultItems.isEmpty() && legacyIdeas.isEmpty()) {
                    blocks.put(
                        pageBlock("empty") {
                            put(
                                "text",
                                if (isArabic) "الخزينة فارغة. أضف صورة أو ملفاً أو ملاحظة نصية."
                                else "The vault is empty. Add an image, file, or encrypted note."
                            )
                        }
                    )
                } else {
                    if (vaultItems.isNotEmpty()) {
                        blocks.put(pageBlock("section") { put("text", if (isArabic) "الملفات والصور والنصوص (${vaultItems.size})" else "Files, images & text (${vaultItems.size})") })
                        vaultItems.forEach { item ->
                            blocks.put(
                                pageBlock("row") {
                                    put("icon", "shield")
                                    put("title", item.getDisplayName())
                                    put("subtitle", "${formatVaultBytes(item.sizeBytes)} · ${item.getMimeType()}")
                                    put("expanded", true)
                                    put("detail", if (isArabic) "مشفّر محلياً" else "Encrypted locally")
                                    put("detailAction", "export:${item.id}")
                                    put("detailActionLabel", if (isArabic) "تصدير نسخة" else "Export copy")
                                    put("action", "ask_delete:${item.id}")
                                }
                            )
                        }
                    }
                    if (legacyIdeas.isNotEmpty()) {
                        blocks.put(pageBlock("section") { put("text", if (isArabic) "المخططات المحفوظة سابقاً" else "Legacy blueprints") })
                        legacyIdeas.forEach { idea ->
                            blocks.put(
                                pageBlock("row") {
                                    put("icon", "book")
                                    put("title", idea.getDecryptedTitle())
                                    put("subtitle", if (isArabic) "اضغط للمعاينة أو الحذف" else "Tap to view or delete")
                                    put("action", "idea:${idea.id}")
                                }
                            )
                        }
                    }
                }
            }
            VaultSubView.ADD_MENU -> {
                blocks.put(pageBlock("section") { put("text", if (isArabic) "ماذا تريد حفظه؟" else "What would you like to save?") })
                blocks.put(pageBlock("row") { put("icon", "book"); put("title", if (isArabic) "اختيار صورة" else "Choose image"); put("subtitle", if (isArabic) "حفظ نسخة مشفّرة من المعرض" else "Encrypt an image from storage"); put("action", "pick_image") })
                blocks.put(pageBlock("row") { put("icon", "shield"); put("title", if (isArabic) "اختيار أي ملف" else "Choose any file"); put("subtitle", if (isArabic) "تشفير مستند أو ملف محلي" else "Encrypt any local document or file"); put("action", "pick_file") })
                blocks.put(pageBlock("row") { put("icon", "chat"); put("title", if (isArabic) "كتابة نص أو ملاحظة" else "Write encrypted note"); put("subtitle", if (isArabic) "حفظ نص مشفّر داخل الخزينة" else "Save text encrypted in the vault"); put("action", "open_note_editor") })
            }
            VaultSubView.TEXT_EDITOR -> {
                blocks.put(pageBlock("field") {
                    put("id", "vault_note_title")
                    put("inputType", "text")
                    put("label", if (isArabic) "عنوان الملاحظة" else "Note title")
                    put("placeholder", if (isArabic) "اسم النص" else "Title")
                })
                blocks.put(pageBlock("field") {
                    put("id", "vault_note_body")
                    put("multiline", true)
                    put("rows", 5)
                    put("label", if (isArabic) "المحتوى" else "Content")
                    put("placeholder", if (isArabic) "اكتب النص المراد تشفيره..." else "Enter text to encrypt...")
                })
                blocks.put(pageBlock("form_submit") {
                    put("action", "save_note")
                    put("label", if (isArabic) "حفظ مشفّر" else "Save encrypted")
                    put("fields", JSONArray().put("vault_note_title").put("vault_note_body"))
                    put("cancelAction", "back_main")
                    put("cancelLabel", if (isArabic) "إلغاء" else "Cancel")
                })
            }
            VaultSubView.IMPORT_CHOICE -> {
                blocks.put(pageBlock("note") {
                    put("icon", "shield")
                    put("title", pendingName)
                    put(
                        "text",
                        if (isArabic) "يمكنك حفظ نسخة مشفّرة مع إبقاء الأصل، أو نقل الأصل بعد نجاح التشفير."
                        else "Store an encrypted copy and keep the original, or remove the original after encryption."
                    )
                })
                blocks.put(pageBlock("actions") {
                    put("items", JSONArray().apply {
                        put(pageActionBtn(if (isArabic) "حفظ نسخة" else "Keep copy", "import_copy"))
                        put(pageActionBtn(if (isArabic) "نقل الأصل" else "Move original", "import_move"))
                        put(pageActionBtn(if (isArabic) "إلغاء" else "Cancel", "back_main"))
                    })
                })
            }
            VaultSubView.CONFIRM_DELETE -> {
                blocks.put(pageBlock("note") {
                    put("icon", "del")
                    put("title", if (isArabic) "حذف من الخزينة؟" else "Delete from vault?")
                    put(
                        "text",
                        deleteItem?.getDisplayName().orEmpty() + "\n" +
                            if (isArabic) "سيُحذف الملف المشفّر من التطبيق فقط."
                            else "Only the encrypted vault copy will be deleted."
                    )
                })
                blocks.put(pageBlock("actions") {
                    put("items", JSONArray().apply {
                        put(pageActionBtn(if (isArabic) "إلغاء" else "Cancel", "back_main"))
                        put(pageActionBtn(if (isArabic) "حذف" else "Delete", "confirm_delete"))
                    })
                })
            }
            VaultSubView.CONFIRM_WIPE -> {
                blocks.put(pageBlock("note") {
                    put("icon", "del")
                    put("title", if (isArabic) "مسح الخزينة بالكامل؟" else "Wipe entire vault?")
                    put(
                        "text",
                        if (isArabic) "سيُحذف كل المحتوى المشفّر والمخططات القديمة من هذا الجهاز ولا يمكن التراجع."
                        else "All encrypted items and legacy blueprints will be permanently deleted."
                    )
                })
                blocks.put(pageBlock("actions") {
                    put("items", JSONArray().apply {
                        put(pageActionBtn(if (isArabic) "إلغاء" else "Cancel", "back_main"))
                        put(pageActionBtn(if (isArabic) "تأكيد المسح" else "Confirm wipe", "confirm_wipe"))
                    })
                })
            }
            VaultSubView.VIEW_IDEA -> {
                selectedIdea?.let { idea ->
                    blocks.put(pageBlock("note") {
                        put("icon", "book")
                        put("title", idea.getDecryptedTitle())
                        put("text", idea.getDecryptedCategory())
                    })
                    blocks.put(pageBlock("note") { put("text", idea.getDecryptedOriginalIdea()) })
                    blocks.put(pageBlock("note") { put("text", idea.getDecryptedGeminiBlueprint()) })
                    blocks.put(pageBlock("actions") {
                        put("items", JSONArray().apply {
                            put(pageActionBtn(if (isArabic) "إغلاق" else "Close", "back_main"))
                            put(pageActionBtn(if (isArabic) "حذف" else "Delete", "delete_idea"))
                        })
                    })
                }
            }
        }
        blocksPage(
            isArabic = isArabic,
            title = if (isArabic) "الخزينة الآمنة" else "Secure Vault",
            subtitle = if (isArabic) "AES-GCM · محمي محلياً" else "AES-GCM · Local vault",
            blocks = blocks
        )
    }

    HtmlPageHost(
        payload = payload,
        isAmber = isAmber,
        testTag = "html_vault_webview",
        contentDescription = if (isArabic) "الخزينة الآمنة" else "Secure Vault",
        clearDraftSignal = clearDraftSignal,
        onBack = {
            if (subView != VaultSubView.MAIN) {
                pendingUri = null
                deleteItem = null
                selectedIdea = null
                subView = VaultSubView.MAIN
            } else {
                onClose()
            }
        },
        onForm = { action, json ->
            if (action == "save_note") {
                val title = json.optString("vault_note_title").trim()
                val body = json.optString("vault_note_body").trim()
                if (title.isNotEmpty() && body.isNotEmpty() && !busy) {
                    subView = VaultSubView.MAIN
                    clearDraftSignal++
                    scope.launch {
                        busy = true
                        try {
                            viewModel.saveVaultText(title, body)
                            statusMessage = if (isArabic) "حُفظ النص مشفّراً داخل الخزينة." else "Text encrypted and saved."
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            statusMessage = (if (isArabic) "فشل الحفظ: " else "Save failed: ") + (error.message ?: "")
                        } finally {
                            busy = false
                        }
                    }
                }
            }
        },
        onAction = { action ->
            when {
                action == "open_add" -> subView = VaultSubView.ADD_MENU
                action == "ask_wipe" -> subView = VaultSubView.CONFIRM_WIPE
                action == "back_main" -> {
                    pendingUri = null
                    deleteItem = null
                    selectedIdea = null
                    subView = VaultSubView.MAIN
                }
                action == "pick_image" -> {
                    subView = VaultSubView.MAIN
                    imagePicker.launch(arrayOf("image/*"))
                }
                action == "pick_file" -> {
                    subView = VaultSubView.MAIN
                    anyFilePicker.launch(arrayOf("*/*"))
                }
                action == "open_note_editor" -> {
                    clearDraftSignal++
                    subView = VaultSubView.TEXT_EDITOR
                }
                action == "import_copy" -> importSelected(false)
                action == "import_move" -> importSelected(true)
                action.startsWith("export:") -> {
                    val id = action.removePrefix("export:")
                    vaultItems.firstOrNull { it.id.toString() == id }?.let { exportSelected(it) }
                }
                action.startsWith("ask_delete:") -> {
                    val id = action.removePrefix("ask_delete:")
                    val item = vaultItems.firstOrNull { it.id.toString() == id }
                    if (item != null) {
                        deleteItem = item
                        subView = VaultSubView.CONFIRM_DELETE
                    }
                }
                action == "confirm_delete" -> {
                    val item = deleteItem
                    deleteItem = null
                    subView = VaultSubView.MAIN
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
                }
                action == "confirm_wipe" -> {
                    subView = VaultSubView.MAIN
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
                }
                action.startsWith("idea:") -> {
                    val id = action.removePrefix("idea:")
                    selectedIdea = legacyIdeas.firstOrNull { it.id.toString() == id }
                    if (selectedIdea != null) subView = VaultSubView.VIEW_IDEA
                }
                action == "delete_idea" -> {
                    selectedIdea?.let { viewModel.deleteIdea(it.id) }
                    selectedIdea = null
                    subView = VaultSubView.MAIN
                }
            }
        }
    )
}

private fun readVaultDisplayName(context: Context, uri: Uri): String {
    val name = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
        }
    }.getOrNull()
    return name?.takeIf { it.isNotBlank() }?.take(240) ?: "vault-item"
}

private fun safeVaultExportName(name: String): String =
    name.substringAfterLast('/').substringAfterLast('\\')
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        .take(120).ifBlank { "vault-export" }

private fun formatVaultBytes(bytes: Long): String = when {
    bytes < 1024L -> "${bytes} B"
    bytes < 1024L * 1024L -> String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0)
    bytes < 1024L * 1024L * 1024L -> String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0))
    else -> String.format(Locale.ROOT, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
}
