package com.example.ui.screens

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ads.AdManager
import com.example.core.AppLanguage
import com.example.core.localizedString
import com.example.data.FavoriteBackgroundEntity
import com.example.data.ProjectEntity
import com.example.data.UserSettings
import com.example.ui.components.CheckerboardBackground
import com.example.ui.theme.ThemeMode
import java.io.File

@Composable
fun ProjectsScreen(
    projects: List<ProjectEntity>,
    favorites: List<FavoriteBackgroundEntity>,
    onOpenProject: (ProjectEntity) -> Unit,
    onDeleteProject: (ProjectEntity) -> Unit,
    onRemoveFavorite: (FavoriteBackgroundEntity) -> Unit,
    onCreateNew: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(localizedString(R.string.nav_projects), style = MaterialTheme.typography.headlineMedium)

        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Saved Edits (${projects.size})") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Favorites (${favorites.size})") })
        }

        if (selectedTab == 0) {
            if (projects.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.Collections, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(54.dp))
                        Text("No Saved Projects Yet", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Every cutout or live video you process appears here for quick re-editing.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(onClick = onCreateNew) { Text("Create Cutout") }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(155.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(projects, key = { it.id }) { project ->
                        OutlinedCard(
                            onClick = { if (project.mediaType != "VIDEO") onOpenProject(project) },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(132.dp)
                                ) {
                                    CheckerboardBackground(modifier = Modifier.fillMaxSize())
                                    if (project.mediaType == "VIDEO") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Videocam, contentDescription = project.title, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
                                        }
                                    } else {
                                        AsyncImage(
                                            model = File(project.editedPath),
                                            contentDescription = project.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteProject(project) },
                                        modifier = Modifier.align(Alignment.TopEnd)
                                    ) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete project", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(project.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(project.subjectLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (favorites.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                        Text("No Favorite Backgrounds", style = MaterialTheme.typography.titleMedium)
                        Text("Tap the heart icon inside the Background Editor to bookmark backdrops.", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(140.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(favorites, key = { it.id }) { fav ->
                        OutlinedCard(shape = RoundedCornerShape(16.dp)) {
                            Column {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(100.dp)
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(fav.primaryColorHex), Color(fav.secondaryColorHex))
                                            )
                                        )
                                ) {
                                    IconButton(
                                        onClick = { onRemoveFavorite(fav) },
                                        modifier = Modifier.align(Alignment.TopEnd)
                                    ) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove favorite", tint = Color.White)
                                    }
                                }
                                Text(fav.label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(10.dp), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: UserSettings,
    onThemeChange: (ThemeMode) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onCloudConsentChange: (Boolean) -> Unit,
    onOpenPrivacySheet: () -> Unit,
    onOpenPremium: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(localizedString(R.string.settings_title), style = MaterialTheme.typography.headlineMedium)

        // Pro Status Banner
        Card(
            onClick = onOpenPremium,
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_premium_card")
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (settings.isPremium) "BG Remover Pro Active (${settings.activePlanName})"
                        else "Upgrade to BG Remover Pro",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (settings.isPremium) "Ad-free • Full HD 4K • All Templates Unlocked"
                        else "Remove ads, unlock 4K PNGs, Batch 12+ & Pro templates",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        // Theme Mode
        Text(localizedString(R.string.settings_theme), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { mode ->
                FilterChip(
                    selected = settings.themeMode == mode,
                    onClick = { onThemeChange(mode) },
                    label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) }
                )
            }
        }

        // Multi-language Switcher (English, Hindi, Marathi)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(localizedString(R.string.settings_language), style = MaterialTheme.typography.titleMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppLanguage.entries.forEach { lang ->
                FilterChip(
                    selected = settings.language == lang,
                    onClick = { onLanguageChange(lang) },
                    label = { Text("${lang.nativeName} (${lang.displayName})") },
                    modifier = Modifier.testTag("lang_${lang.code}")
                )
            }
        }

        // Cloud AI Consent
        Surface(
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(localizedString(R.string.settings_cloud_ai), style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Allow sending the active image to Gemini via Firebase AI Logic when you tap Cloud AI tools.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.cloudAiConsentGranted,
                    onCheckedChange = onCloudConsentChange,
                    modifier = Modifier.testTag("settings_cloud_consent_switch")
                )
            }
        }

        // Privacy Policy & Data Safety
        OutlinedCard(
            onClick = onOpenPrivacySheet,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_privacy_button")
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(localizedString(R.string.settings_privacy), style = MaterialTheme.typography.titleSmall)
                    Text(
                        "On-device processing, Photo Picker compliance & data disclosures",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun PremiumScreen(
    settings: UserSettings,
    onUnlockPlan: (String) -> Unit,
    onRestoreFree: () -> Unit,
    onRewardedCreditEarned: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var selectedPlan by remember { mutableStateOf("Pro Annual — $29.99/yr") }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val plans = listOf(
        "Pro Monthly" to "$4.99 / mo",
        "Pro Annual (Best Value)" to "$29.99 / yr",
        "Lifetime Studio" to "$59.99 once"
    )
    val perks = listOf(
        "100% Ad-free experience across all screens",
        "Unlimited Full HD & 4K transparent PNG exports",
        "Batch background removal up to 12+ photos at once",
        "All Pro Passport, Social, YouTube & Festival templates",
        "Priority Gemini Cloud AI background replacement"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = Color(0xFFFDE68A), modifier = Modifier.size(40.dp))
                Text(localizedString(R.string.premium_title), style = MaterialTheme.typography.headlineLarge, color = Color.White)
                Text(
                    "Studio-grade cutouts, zero ads, and unlimited 4K exports.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFEDE9FE)
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            perks.forEach { perk ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(perk, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            plans.forEach { (title, price) ->
                val full = "$title — $price"
                val chosen = selectedPlan == full
                OutlinedCard(
                    onClick = { selectedPlan = full },
                    border = BorderStroke(
                        width = if (chosen) 2.dp else 1.dp,
                        color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(price, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        if (settings.isPremium) {
            Surface(
                color = Color(0xFFD1FAE5),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Pro is active (${settings.activePlanName}). Enjoy ad-free editing & 4K exports!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF065F46),
                    modifier = Modifier.padding(14.dp)
                )
            }
            OutlinedButton(
                onClick = onRestoreFree,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Switch Back to Free Tier")
            }
        } else {
            Button(
                onClick = {
                    onUnlockPlan(selectedPlan)
                    statusMessage = "BG Remover Pro unlocked!"
                },
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("premium_activate_button")
            ) {
                Text("Unlock $selectedPlan", fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = {
                    AdManager.showRewardedAd(
                        activity = activity,
                        onRewardEarned = {
                            onRewardedCreditEarned()
                            statusMessage = "+1 Free 4K / Pro Template Credit Earned!"
                        },
                        onUnavailableOrClosed = { err ->
                            statusMessage = err ?: "Rewarded video closed before completion."
                        }
                    )
                },
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("premium_watch_rewarded_button")
            ) {
                Icon(Icons.Default.PlayCircle, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Watch Rewarded Ad (+1 Free 4K Credit)")
            }
        }

        statusMessage?.let { msg ->
            Text(msg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }

        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text("Continue Free")
        }
    }
}
