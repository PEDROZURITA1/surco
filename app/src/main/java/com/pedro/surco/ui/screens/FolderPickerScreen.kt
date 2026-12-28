package com.pedro.surco.ui.screens

import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pedro.surco.data.LibraryScanner
import com.pedro.surco.ui.components.Overline
import com.pedro.surco.ui.components.PillButton
import com.pedro.surco.ui.components.PillStyle
import com.pedro.surco.ui.components.SurcoChip
import com.pedro.surco.ui.components.SurcoIconButton
import com.pedro.surco.ui.components.SurcoTopBar
import com.pedro.surco.ui.theme.Bg
import com.pedro.surco.ui.theme.Copper
import com.pedro.surco.ui.theme.Danger
import com.pedro.surco.ui.theme.Sage
import com.pedro.surco.ui.theme.Surface1
import com.pedro.surco.ui.theme.Surface2
import com.pedro.surco.ui.theme.TextMuted
import com.pedro.surco.ui.theme.TextPrimary
import com.pedro.surco.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private data class FolderShortcut(val label: String, val dir: File)

/**
 * Explorador de carpetas propio de Surco. Se apoya en el permiso de archivos que la app ya
 * necesita para escanear y editar etiquetas, así que la carpeta elegida se puede usar tal cual
 * como raíz de la biblioteca (rutas reales, portadas, .lrc y editor de etiquetas siguen funcionando).
 */
@Composable
fun FolderPickerScreen(
    musicFolder: String?,
    scanner: LibraryScanner,
    onSelect: (String?) -> Unit,
    onBack: () -> Unit,
) {
    val roots = remember(scanner) { scanner.storageRoots() }
    val shortcuts = remember(roots) { buildShortcuts(roots) }
    val initialDir = remember(musicFolder, roots) {
        val saved = musicFolder?.let { File(it) }
        when {
            saved != null && saved.isDirectory && saved.canRead() -> saved
            else -> defaultStartDir(roots)
        }
    }
    var currentDir by remember(musicFolder, roots) { mutableStateOf(initialDir) }
    val parentDir = remember(currentDir, roots) { parentWithinRoots(currentDir, roots) }
    val subfolders = remember(currentDir) { listSubfolders(currentDir) }
    val alreadySelected = remember(musicFolder, currentDir) {
        musicFolder != null && sameFolder(musicFolder, currentDir)
    }

    BackHandler(enabled = parentDir != null) {
        parentDir?.let { currentDir = it }
    }

    // Recuento de pistas de la carpeta que se está explorando
    var currentCount by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(currentDir) {
        currentCount = null
        currentCount = withContext(Dispatchers.IO) {
            LibraryScanner.countAudioFiles(currentDir, maxDirs = 1800, maxMillis = 600L)
        }
    }

    // Recuento aproximado de cada subcarpeta visible, en segundo plano
    var subCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    LaunchedEffect(currentDir) {
        subCounts = emptyMap()
        val dirs = subfolders
        val gate = Semaphore(4)
        val results = HashMap<String, Int>()
        coroutineScope {
            dirs.forEach { dir ->
                launch {
                    val count = gate.withPermit {
                        withContext(Dispatchers.IO) {
                            LibraryScanner.countAudioFiles(dir, maxDirs = 450, maxMillis = 220L)
                        }
                    }
                    results[dir.absolutePath] = count
                    subCounts = results.toMap()
                }
            }
        }
    }

    val count = currentCount
    val canSelect = roots.isNotEmpty() && count != 0 && !alreadySelected

    Column(Modifier.fillMaxSize()) {
        SurcoTopBar(
            title = "Carpeta de música",
            subtitle = "Elige de dónde sale tu biblioteca",
            onBack = onBack,
        )

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            item(key = "current") {
                CurrentSelectionCard(
                    musicFolder = musicFolder,
                    onUseAll = { onSelect(null) },
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            if (shortcuts.isNotEmpty()) {
                item(key = "shortcuts") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        shortcuts.forEach { shortcut ->
                            SurcoChip(
                                text = shortcut.label,
                                selected = musicFolder != null && sameFolder(musicFolder, shortcut.dir),
                                onClick = { currentDir = shortcut.dir },
                            )
                        }
                    }
                }
            }

            item(key = "explorer") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Overline("Explorando")
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = displayPath(currentDir, roots),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    SurcoIconButton(
                        icon = Icons.Rounded.ArrowUpward,
                        contentDescription = "Subir un nivel",
                        onClick = { parentDir?.let { currentDir = it } },
                        enabled = parentDir != null,
                        tint = Copper,
                    )
                }
            }

            if (subfolders.isEmpty()) {
                item(key = "no-subfolders") {
                    Text(
                        text = "No hay subcarpetas aquí. Puedes usar esta carpeta si contiene música.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                    )
                }
            } else {
                items(subfolders, key = { it.absolutePath }) { dir ->
                    FolderRow(
                        dir = dir,
                        count = subCounts[dir.absolutePath],
                        onClick = { currentDir = dir },
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Bg)
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (count != null && count > 0) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Copper,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                }
                val label = when {
                    count == null -> "Contando pistas de audio…"
                    count == 0 -> "No hay pistas de audio en esta carpeta ni en sus subcarpetas."
                    count > 0 -> "$count ${if (count == 1) "pista" else "pistas"} de audio en esta carpeta y sus subcarpetas."
                    else -> "Carpeta grande: se buscarán pistas de audio en ella y en sus subcarpetas."
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (count == 0) TextMuted else TextSecondary,
                )
            }
            Spacer(Modifier.height(8.dp))
            PillButton(
                text = if (alreadySelected) "Carpeta en uso" else "Usar esta carpeta",
                onClick = { onSelect(currentDir.absolutePath) },
                icon = if (alreadySelected) Icons.Rounded.CheckCircleOutline else Icons.Rounded.FolderOpen,
                enabled = canSelect,
                modifier = Modifier.fillMaxWidth(),
                height = 50.dp,
            )
        }
    }
}

@Composable
private fun CurrentSelectionCard(
    musicFolder: String?,
    onUseAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dir = musicFolder?.let { File(it) }
    val available = dir != null && dir.isDirectory
    val customActive = musicFolder != null && available
    val accent = if (customActive) Sage else Copper

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.16f), Surface1)))
            .border(1.dp, accent.copy(alpha = 0.26f), RoundedCornerShape(24.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (customActive) Icons.Rounded.FolderOpen else Icons.Rounded.Storage,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Overline(
                text = if (musicFolder == null) "Biblioteca actual" else "Carpeta de música actual",
                color = accent,
            )
            Spacer(Modifier.height(3.dp))
            when {
                musicFolder == null -> {
                    Text("Todo el almacenamiento", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Surco busca música en el almacenamiento interno y en tarjetas SD.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                !available -> {
                    Text("Carpeta no disponible", style = MaterialTheme.typography.titleMedium, color = Danger)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = musicFolder,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "La carpeta guardada ya no existe o no se puede leer. Elige otra o vuelve a usar todo el almacenamiento.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                else -> {
                    Text(
                        text = dir?.name?.ifBlank { musicFolder } ?: musicFolder,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = musicFolder,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Solo se escanea esta carpeta y sus subcarpetas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
            if (musicFolder != null) {
                Spacer(Modifier.height(10.dp))
                PillButton(
                    text = "Usar todo el almacenamiento",
                    onClick = onUseAll,
                    icon = Icons.Rounded.Storage,
                    style = PillStyle.Tonal,
                    height = 42.dp,
                )
            }
        }
    }
}

@Composable
private fun FolderRow(dir: File, count: Int?, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(Surface2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Folder, contentDescription = null, tint = Copper, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = dir.name,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            when {
                count == null -> Text(
                    text = "Contando…",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
                count == 0 -> Text(
                    text = "Sin audio",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
                count > 0 -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Sage,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "$count ${if (count == 1) "pista" else "pistas"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                else -> Text(
                    text = "Carpeta grande",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextMuted, modifier = Modifier.size(22.dp))
    }
}

// ---------------------------------------------------------------------------
// Utilidades de navegación entre carpetas
// ---------------------------------------------------------------------------

private fun buildShortcuts(roots: List<File>): List<FolderShortcut> {
    val list = mutableListOf<FolderShortcut>()
    val primary = Environment.getExternalStorageDirectory()
    val music = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
    if (music.isDirectory && isWithinRoots(music, roots)) {
        list.add(FolderShortcut("Música", music))
    }
    roots.firstOrNull { it.absolutePath == primary.absolutePath }?.let {
        list.add(FolderShortcut("Almacenamiento interno", it))
    }
    roots.filter { it.absolutePath != primary.absolutePath }.forEach {
        list.add(FolderShortcut("Tarjeta SD", it))
    }
    val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    if (downloads.isDirectory && isWithinRoots(downloads, roots)) {
        list.add(FolderShortcut("Descargas", downloads))
    }
    return list.distinctBy { it.dir.absolutePath }
}

private fun defaultStartDir(roots: List<File>): File {
    val music = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
    if (music.isDirectory && isWithinRoots(music, roots)) return music
    val primary = Environment.getExternalStorageDirectory()
    return roots.firstOrNull { it.absolutePath == primary.absolutePath }
        ?: roots.firstOrNull()
        ?: music
}

private fun isWithinRoots(dir: File, roots: List<File>): Boolean {
    val path = dir.absolutePath
    return roots.any { root ->
        val rootPath = root.absolutePath
        path == rootPath || path.startsWith(rootPath.trimEnd(File.separatorChar) + File.separator)
    }
}

private fun parentWithinRoots(dir: File, roots: List<File>): File? {
    val parent = dir.parentFile ?: return null
    return parent.takeIf { it.absolutePath != dir.absolutePath && isWithinRoots(it, roots) }
}

private fun listSubfolders(dir: File): List<File> = runCatching {
    dir.listFiles()
        ?.filter { child ->
            child.isDirectory &&
                !child.name.startsWith(".") &&
                !child.name.equals("Android", ignoreCase = true)
        }
        ?.sortedBy { it.name.lowercase(Locale.ROOT) }
}.getOrNull().orEmpty()

private fun sameFolder(path: String, dir: File): Boolean {
    val saved = File(path)
    return runCatching { saved.canonicalPath == dir.canonicalPath }
        .getOrDefault(saved.absolutePath == dir.absolutePath)
}

private fun displayPath(dir: File, roots: List<File>): String {
    val primary = Environment.getExternalStorageDirectory().absolutePath
    val path = dir.absolutePath
    val root = roots
        .filter { root ->
            val rootPath = root.absolutePath
            path == rootPath || path.startsWith(rootPath.trimEnd(File.separatorChar) + File.separator)
        }
        .maxByOrNull { it.absolutePath.length }
        ?: return path
    val rootLabel = if (root.absolutePath == primary) "Almacenamiento interno" else "Tarjeta SD"
    val relative = path.removePrefix(root.absolutePath)
        .trim(File.separatorChar)
        .replace(File.separatorChar, '/')
    return if (relative.isEmpty()) rootLabel else "$rootLabel/$relative"
}
