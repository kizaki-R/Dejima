// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The very first page: who this is, and one way on. */
@Composable
fun WelcomePage(slogan: String, start: Act) = BoxWithConstraints(Modifier.fillMaxSize().padding(WindowInsets.safeDrawing.asPaddingValues()), Alignment.TopCenter) {
    val high = maxHeight
    Column(
        Modifier.verticalScroll(rememberScrollState()).heightIn(min = high).widthIn(max = MAX_WIDTH).fillMaxWidth().padding(24.dp),
        Arrangement.SpaceBetween, Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(high * .16f))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.brand_icon), null, Modifier.size(112.dp).clip(RoundedCornerShape(26.dp)))
            Wordmark(58.dp, Modifier.padding(top = 26.dp))
            Label(slogan, Modifier.padding(top = 14.dp), 17.sp, FontWeight.Medium, LocalPalette.current.sub, align = TextAlign.Center)
        }
        LookButton(start.label, start.run, Modifier.fillMaxWidth().padding(top = 40.dp), ButtonKind.MAIN, height = 54.dp, size = 17.sp)
    }
}

/** @param body what to do, shown only while it is this step's turn */
class StepUi(val title: String, val note: String, val done: Boolean, val body: @Composable ColumnScope.() -> Unit)

/** Steps that finish by themselves. Only the first open one is spelled out. */
@Composable
fun StepList(steps: List<StepUi>) {
    val p = LocalPalette.current
    val flat = LocalStyle.current.geek
    val now = steps.indexOfFirst { !it.done }
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 10.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
        Label(stringResource(R.string.guide_progress, now + 1, steps.size), Modifier.padding(end = 8.dp), 14.sp, FontWeight.Bold)
        steps.forEachIndexed { i, s ->
            Box(Modifier.weight(1f).height(4.dp).background(if (s.done) p.goodMark else if (i == now) p.accent else p.track, if (flat) RoundedCornerShape(1.dp) else Pill))
        }
    }
    val shape = RoundedCornerShape(if (flat) 4.dp else 22.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(p.panel).then(if (flat) Modifier.border(1.dp, p.edge, shape) else Modifier).padding(horizontal = 16.dp, vertical = 4.dp)) {
        steps.forEachIndexed { i, s ->
            if (i > 0) Line()
            Row(Modifier.fillMaxWidth().padding(vertical = 13.dp), Arrangement.spacedBy(12.dp), if (i == now) Alignment.CenterVertically else Alignment.Top) {
                if (s.done) Disc(Tone.GOOD) else Number(i + 1, i == now)
                Column(Modifier.weight(1f)) {
                    Heading(s.title, size = if (i == now) 18.sp else 16.sp, weight = if (i == now) FontWeight.ExtraBold else FontWeight.SemiBold)
                    if (i != now) Label(s.note, size = 13.5.sp, color = p.sub)
                }
            }
            if (i == now) Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), Arrangement.spacedBy(12.dp), content = s.body)
        }
    }
}

@Composable
private fun Number(n: Int, now: Boolean) {
    val p = LocalPalette.current
    val shape = if (LocalStyle.current.geek) RoundedCornerShape(3.dp) else Pill
    Box(Modifier.size(26.dp).then(if (now) Modifier.background(p.accent, shape) else Modifier.border(1.5.dp, p.off, shape)), Alignment.Center) {
        Capped(1.2f) { Label("$n", size = 14.sp, weight = FontWeight.Bold, color = if (now) p.onAccent else p.sub, line = 16.sp) }
    }
}

/** What to do outside the app, in order, each with a way there if there is one. */
@Composable
fun Instructions(lines: List<Pair<String, Act?>>) {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        lines.forEachIndexed { i, (text, act) ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Label("${i + 1}.", Modifier.widthIn(min = 18.dp).align(Alignment.Top).padding(top = if (act == null) 0.dp else 4.dp), 14.5.sp, FontWeight.Bold)
                Label(text, Modifier.weight(1f), 14.5.sp, line = 21.sp)
                act?.let { LookButton(it.label, it.run, enabled = it.enabled, height = 40.dp) }
            }
        }
    }
}

@Composable
fun Waiting(text: String) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
    CircularProgressIndicator(Modifier.size(15.dp), LocalPalette.current.link, 2.dp)
    Label(text, Modifier.weight(1f), 13.5.sp, color = LocalPalette.current.sub)
}

@Composable
fun ReadyHead(title: String, text: String) = Row(Modifier.fillMaxWidth().padding(4.dp, 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    Disc(Tone.GOOD, 46.dp)
    Column(Modifier.weight(1f)) {
        Heading(title, size = 26.sp, weight = FontWeight.ExtraBold)
        Label(text, size = 14.5.sp, color = LocalPalette.current.sub)
    }
}

@Composable
fun SwitchLine(title: String, text: String, flip: Flip) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        Label(title, size = 16.sp, weight = FontWeight.SemiBold)
        Label(text, size = 13.5.sp, color = LocalPalette.current.sub)
    }
    Toggle(flip, title)
}
