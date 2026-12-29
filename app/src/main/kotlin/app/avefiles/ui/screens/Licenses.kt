package app.avefiles.ui.screens

import app.avefiles.ui.WordButton

import app.avefiles.R
import androidx.annotation.StringRes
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
private class Credit(@StringRes val group: Int, val name: String, @StringRes val use: Int, val owner: String, val licence: String)

private val credits = listOf(
    Credit(R.string.lic_g_foundations, "Jetpack Compose, AndroidX", R.string.lic_compose, "The Android Open Source Project", "Apache-2.0"),
    Credit(R.string.lic_g_foundations, "Kotlin, kotlinx.coroutines, kotlinx.serialization, JetBrains annotations", R.string.lic_kotlin, "JetBrains s.r.o. and contributors", "Apache-2.0"),
    Credit(R.string.lic_g_foundations, "Guava", R.string.lic_guava, "Copyright (C) The Guava Authors", "Apache-2.0"),
    Credit(R.string.lic_g_foundations, "JSpecify", R.string.lic_jspecify, "Copyright The JSpecify Authors", "Apache-2.0"),
    Credit(R.string.lic_g_video, "AndroidX Media3", R.string.lic_media3, "The Android Open Source Project", "Apache-2.0"),
    Credit(R.string.lic_g_documents, "PdfBox-Android", R.string.lic_pdfbox, "Tom Roush, The Apache Software Foundation", "Apache-2.0"),
    Credit(R.string.lic_g_documents, "Bouncy Castle", R.string.lic_bouncy, "Copyright (c) 2000-2023 The Legion of the Bouncy Castle Inc.", "MIT"),
    Credit(R.string.lic_g_documents, "commonmark-java", R.string.lic_markdown, "Copyright (c) 2015, Atlassian Pty Ltd", "BSD-2"),
    Credit(R.string.lic_g_documents, "autolink-java", R.string.lic_autolink, "Copyright (c) 2015 Robin Stocker", "MIT"),
    Credit(R.string.lic_g_fonts, "Liberation fonts", R.string.lic_liberation, "Digitized data copyright (c) 2010 Google Corporation with Reserved Font Names Arimo, Tinos and Cousine. Copyright (c) 2012 Red Hat, Inc. with Reserved Font Name Liberation.", "OFL-1.1"),
    Credit(R.string.lic_g_fonts, "Adobe CMaps, glyph list and font metrics", R.string.lic_adobe, "Copyright Adobe Systems Incorporated", "BSD-3"),
    Credit(R.string.lic_g_fonts, "Unicode data", R.string.lic_unicode, "Copyright (c) Unicode, Inc.", "Unicode"),
    Credit(R.string.lic_g_icons, "Lucide", R.string.lic_g_icons, "Copyright (c) Lucide Contributors", "ISC"),
    Credit(R.string.lic_g_icons, "Android robot", R.string.lic_android_robot, "The Android robot is reproduced or modified from work created and shared by Google and used according to terms described in the Creative Commons 3.0 Attribution License. Android is a trademark of Google LLC.", "CC-BY-3.0"),
    Credit(R.string.lic_g_icons, "Feather", R.string.lic_feather, "Copyright (c) 2013-2022 Cole Bemis", "MIT"),
) + if (Mp3.ready) listOf(Credit(R.string.lic_g_sound, "LAME 3.100", R.string.lic_lame, "The LAME Project", "LGPL-2")) else emptyList()

@Composable
internal fun Licenses(close: () -> Unit) {
    val context = LocalContext.current
    var shown by remember { mutableStateOf("") }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.safeDrawingPadding(), contentPadding = PaddingValues(bottom = 40.dp)) {
                item {
                    WordButton(close, Glyphs.Back, stringResource(R.string.s_0_back))
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                        Text(stringResource(R.string.ui_open_source), style = MaterialTheme.typography.headlineLarge)
                        Text(stringResource(R.string.ui_avefiles_stands_on_the_work_of_these_peop), color = MaterialTheme.colorScheme.primary)
                    }
                }
                credits.groupBy { it.group }.forEach { (group, members) ->
                    item {
                        Text(stringResource(group), Modifier.padding(start = 20.dp, top = 18.dp, bottom = 4.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
                        HorizontalDivider(Modifier.padding(horizontal = 20.dp))
                    }
                    items(members, key = { it.name }) { c ->
                    val open = shown == c.name
                    Column(Modifier.clickable { shown = if (open) "" else c.name }.padding(horizontal = 20.dp, vertical = 10.dp)) {
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) {
                                Icon(when (group) { R.string.lic_g_documents -> Glyphs.Document; R.string.lic_g_fonts -> Glyphs.Code; R.string.lic_g_icons -> Glyphs.Brush; R.string.lic_g_sound -> Glyphs.Audio; R.string.lic_g_video -> Glyphs.Video; else -> Glyphs.Grid }, null, Modifier.size(20.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(c.name, style = MaterialTheme.typography.titleMedium)
                                Text(stringResource(c.use), style = MaterialTheme.typography.bodySmall)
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
