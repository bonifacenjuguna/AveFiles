package app.avefiles.ui.screens

import app.avefiles.ui.WordButton

import app.avefiles.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.avefiles.ui.icons.Glyphs

/** Every outside work in the app. A new one gets a line here, in an existing category or a new one. */
private class Credit(val group: String, val name: String, val use: String, val owner: String, val licence: String)

private val credits = listOf(
    Credit("App foundations", "Jetpack Compose and AndroidX", "Screens and app foundations", "The Android Open Source Project", "Apache-2.0"),
    Credit("App foundations", "Kotlin and coroutines", "The language and background work", "JetBrains s.r.o. and contributors", "Apache-2.0"),
    Credit("App foundations", "Guava", "Shared tools used by Media3", "Copyright (C) The Guava Authors", "Apache-2.0"),
    Credit("App foundations", "JSpecify", "Code annotations used by the libraries", "Copyright The JSpecify Authors", "Apache-2.0"),
    Credit("Video", "AndroidX Media3", "Video editor preview and export", "The Android Open Source Project", "Apache-2.0"),
    Credit("Documents", "PdfBox-Android", "PDF handling, built on Apache PDFBox and FontBox", "Tom Roush, The Apache Software Foundation", "Apache-2.0"),
    Credit("Documents", "Bouncy Castle", "Cryptography used by PdfBox-Android", "Copyright (c) 2000-2023 The Legion of the Bouncy Castle Inc.", "MIT"),
    Credit("Documents", "commonmark-java", "Markdown", "Copyright (c) 2015, Atlassian Pty Ltd", "BSD-2"),
    Credit("Documents", "autolink-java", "Links in Markdown", "Copyright (c) 2015 Robin Stocker", "MIT"),
    Credit("Fonts and text data", "Liberation fonts", "Stand-in fonts for PDF files", "Copyright (c) 2010 Google Corporation. Copyright (c) 2012 Red Hat, Inc.", "OFL-1.1"),
    Credit("Fonts and text data", "Adobe CMaps, glyph list and font metrics", "Reading text in PDF files", "Copyright Adobe Systems Incorporated", "BSD-3"),
    Credit("Fonts and text data", "Unicode data", "Text direction and scripts in PDF files", "Copyright (c) Unicode, Inc.", "Unicode"),
    Credit("Icons", "Lucide", "Icons", "Copyright (c) Lucide Contributors", "ISC"),
    Credit("Icons", "Feather", "Icons that Lucide grew from", "Copyright (c) 2013-2022 Cole Bemis", "MIT"),
) + if (Mp3.ready) listOf(Credit("Sound", "LAME 3.100", "MP3 encoding, as a separate library. Source: lame.sourceforge.io", "The LAME Project", "LGPL-2")) else emptyList()

@Composable
internal fun Licenses(close: () -> Unit) {
    val context = LocalContext.current
    var shown by remember { mutableStateOf("") }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.safeDrawingPadding(), contentPadding = PaddingValues(bottom = 40.dp)) {
                item {
                    WordButton(close, Glyphs.Back, "Back")
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                        Text(stringResource(R.string.ui_open_source), style = MaterialTheme.typography.headlineLarge)
                        Text(stringResource(R.string.ui_avefiles_stands_on_the_work_of_these_peop), color = MaterialTheme.colorScheme.primary)
                    }
                }
                credits.groupBy { it.group }.forEach { (group, members) ->
                    item {
                        Text(group, Modifier.padding(start = 20.dp, top = 18.dp, bottom = 4.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
                        HorizontalDivider(Modifier.padding(horizontal = 20.dp))
                    }
                    items(members, key = { it.name }) { c ->
                    val open = shown == c.name
                    Column(Modifier.clickable { shown = if (open) "" else c.name }.padding(horizontal = 20.dp, vertical = 10.dp)) {
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) {
                                Icon(when (group) { "Documents" -> Glyphs.Document; "Fonts and text data" -> Glyphs.Code; "Icons" -> Glyphs.Brush; "Sound" -> Glyphs.Audio; "Video" -> Glyphs.Video; else -> Glyphs.Grid }, null, Modifier.size(20.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(c.name, style = MaterialTheme.typography.titleMedium)
                                Text(c.use, style = MaterialTheme.typography.bodySmall)
                                Text(if (open) stringResource(R.string.licence_hide) else stringResource(R.string.licence_read, c.licence), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                            }
                            Icon(Glyphs.Chevron, null, Modifier.rotate(if (open) -90f else 90f))
                        }
                        AnimatedVisibility(open) {
                            val text = remember { context.assets.open("licenses/${c.licence}.txt").bufferedReader().use { it.readText() } }
                            Text("${c.owner}\n\n$text", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    }
                }
            }
        }
    }
}
