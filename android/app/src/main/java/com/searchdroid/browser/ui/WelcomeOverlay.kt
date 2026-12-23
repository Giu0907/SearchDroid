package com.searchdroid.browser.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.searchdroid.browser.model.LookMode

@Composable
fun WelcomeOverlay(
    state: BrowserState,
    isDefaultBrowser: Boolean,
    onRequestDefaultBrowser: () -> Unit,
    onPickImportFile: () -> Unit,
    onFinish: () -> Unit
) {
    val p = LocalSearchPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.ground)
            .windowInsetsPadding(WindowInsets.systemBars)
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Minimal Search emblem
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = 26.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(p.ink),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "S",
                        color = p.ground,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    "Search v1.1.0",
                    color = p.muted,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Welcome to Search",
                    color = p.ink,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "A quiet, fast, monochrome browser — built to feel just like Search on Mac.",
                    color = p.muted,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp
                )
            }

            // Feature Overview cards
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OverviewCard(
                    title = "Nothing in the way",
                    body = "Monochrome Mac Search UI, swipeable omnibox, Spaces & Profiles, Split View, and Tab Sleep."
                )
                OverviewCard(
                    title = "Private by default",
                    body = "Shield ad & tracker blocker, Curtain element hider, GPC/DNT headers, and encrypted Passwords Vault."
                )
                OverviewCard(
                    title = "Built-in power tools",
                    body = "Reading Mode with Listen (TTS), Offline MHTML archive, Translate Page, Low-Data Mode, and .user.js Extensions."
                )
                OverviewCard(
                    title = "Bring things over from Mac",
                    body = "Restore Settings, Spaces, Tabs, Bookmarks, History & Passwords in one step from Search on macOS."
                )
            }

            // Quick Look Picker
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Look", color = p.muted, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(end = 4.dp))
                LookMode.entries.forEach { mode ->
                    val selected = state.settings.look == mode
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) p.ink else p.wash)
                            .border(0.5.dp, if (selected) p.ink else p.hairline, RoundedCornerShape(8.dp))
                            .clickable { state.updateSettings { it.copy(look = mode) } }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            mode.rawValue.replaceFirstChar { it.uppercase() },
                            color = if (selected) p.ground else p.ink,
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                        )
                    }
                }
            }

            // Quick Actions: Default Browser & Import from Mac
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onRequestDefaultBrowser,
                    enabled = !isDefaultBrowser,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (isDefaultBrowser) "Search is your default browser" else "Make Search Default Browser",
                        color = if (isDefaultBrowser) p.safe else p.ink,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                OutlinedButton(
                    onClick = onPickImportFile,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Import from Mac",
                        color = p.ink,
                        fontSize = 13.5.sp
                    )
                }

                state.lastTransferMessage?.let { msg ->
                    Text(
                        msg,
                        color = p.safe,
                        fontSize = 12.5.sp
                    )
                }
            }
        }

        // Primary CTA
        Button(
            onClick = onFinish,
            colors = ButtonDefaults.buttonColors(containerColor = p.ink, contentColor = p.ground),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .height(48.dp)
        ) {
            Text("Start Browsing", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun OverviewCard(title: String, body: String) {
    val p = LocalSearchPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(p.wash)
            .border(0.5.dp, p.hairline, RoundedCornerShape(11.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(title, color = p.ink, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        Text(body, color = p.muted, fontSize = 12.sp, lineHeight = 16.5.sp)
    }
}
