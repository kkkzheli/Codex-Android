// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

/**
 * A file the user attached in the composer. The file has already been copied into the engine's
 * workspace (`root/workspace/uploads`), so [localPath] points at the on-device copy (used to render
 * an image thumbnail) and [workspaceRef] is the `@uploads/<name>` reference the engine resolves.
 */
data class ComposerAttachment(
    val id: String,
    val displayName: String,
    val mimeType: String,
    val localPath: String,
    val workspaceRef: String,
) {
    val isImage: Boolean get() = mimeType.startsWith("image/")

    /** Short uppercase type badge shown for non-image attachments, e.g. "PDF", "DOCX", "FILE". */
    val extension: String
        get() = displayName.substringAfterLast('.', "").uppercase().take(5).ifBlank { "FILE" }
}

/** Builds the message text that carries attachment references to the engine for one turn. */
internal fun composeMessageText(text: String, attachments: List<ComposerAttachment>): String {
    if (attachments.isEmpty()) return text
    val refs = attachments.joinToString(" ") { it.workspaceRef }
    return if (text.isBlank()) refs else "$text\n$refs"
}
