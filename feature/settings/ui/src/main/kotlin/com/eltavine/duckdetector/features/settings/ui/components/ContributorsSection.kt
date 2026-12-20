/*
 * Copyright 2026 Duck Apps Contributor
 * If you have any questions, suggestions, or other inquiries, please email Eltavine <me@eltavine.com>.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.eltavine.duckdetector.features.settings.ui.components

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eltavine.duckdetector.core.designsystem.components.DuckPanel
import com.eltavine.duckdetector.core.designsystem.theme.DuckTypography
import com.eltavine.duckdetector.core.ui.components.WrapSafeText
import com.eltavine.duckdetector.features.settings.ui.R
import io.github.xiaotong6666.uihelper.dialog.ExperimentalGlasmioSheetMipReuseProvider
import io.github.xiaotong6666.uihelper.dialog.GlasmioFittedSheetLayerPlacementProvider
import io.github.xiaotong6666.uihelper.dialog.rememberRetainedDialogPayload
import io.github.xiaotong6666.uihelper.dialog.supportsGlasmioSheetMipProfiling

private val ContributorSheetBackgroundFrost = 4.dp

@Composable
internal fun ContributorsSection(
    modifier: Modifier = Modifier,
    pageBackdropKey: (() -> Any?)? = null,
) {
    val context = LocalContext.current
    var trace by remember { mutableStateOf<ContributorTrace?>(null) }
    val perfetto = remember { mutableStateOf<ContributorPerfetto?>(null) }
    // On a local source build the press observer must already exist before the first
    // diagnostic tap. On published builds this branch is unavailable.
    val backdropContent = if (supportsGlasmioSheetMipProfiling && pageBackdropKey != null) {
        remember { ContributorBackdropContent() }
    } else null
    val contributorSnapshots = remember(context) { loadContributorSnapshots(context).shuffled() }
    val authors = contributorSnapshots.map { snapshot ->
        AuthorProfile(
            login = snapshot.login,
            name = snapshot.name,
            profileUrl = snapshot.profileUrl,
            avatarAssetPath = snapshot.avatarAssetPath,
            contributionSummary = stringResource(summaryResIdForKey(snapshot.summaryKey)),
            contributions = snapshot.contributionKeys.mapNotNull(::authorContributionForKey),
        )
    }
    if (authors.isEmpty()) return

    // Only the presenter reads selection. Opening a modal does not recompose the
    // sampled avatar wall or cause a new layout callback from its state.
    val selectedLogin = rememberSaveable { mutableStateOf<String?>(null) }

    SettingsSection(
        title = stringResource(R.string.author_wall_title),
        badge = authors.size.toString(),
        modifier = if (backdropContent == null) modifier else modifier.onGloballyPositioned {
            backdropContent.layoutChanged(it.positionInRoot() to it.size)
        },
    ) {
        DuckPanel(
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ContributorWallCanvas(
                authors = authors,
                onSelect = {
                    perfetto.value?.finish()
                    perfetto.value = ContributorPerfetto.start()
                    // Logging is optional and does not change the optimized UI.
                    trace = if (Log.isLoggable("DuckFrames", Log.DEBUG)) {
                        (trace ?: ContributorTrace()).also { trace -> trace.select(authors.size) }
                    } else null
                    selectedLogin.value = it.login
                },
                modifier = trace?.wallModifier ?: Modifier,
                backdropContent = backdropContent,
            )
            WrapSafeText(
                text = stringResource(R.string.author_wall_hint),
                style = DuckTypography.Footnote,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    ContributorDetailsPresenter(
        authors, selectedLogin, perfetto, trace, backdropContent, pageBackdropKey,
    )
}

@Composable
private fun ContributorDetailsPresenter(
    authors: List<AuthorProfile>,
    selection: MutableState<String?>,
    frameTrace: MutableState<ContributorPerfetto?>,
    trace: ContributorTrace?,
    backdropContent: ContributorBackdropContent?,
    pageBackdropKey: (() -> Any?)?,
) {
    var perfetto by frameTrace
    var selectedLogin by selection
    DisposableEffect(perfetto) {
        val session = perfetto
        onDispose { session?.finish() }
    }
    val selectedProfile = authors.firstOrNull { it.login == selectedLogin }
    val retainedProfile = rememberRetainedDialogPayload(value = selectedProfile)
    ExperimentalGlasmioSheetMipReuseProvider(
        // Do not prepare the old stock-frost mip budget for the tuned surface.
        eligible = backdropContent != null && !ContributorSheetBackgroundFrost.value.isFinite(),
        presented = retainedProfile.value != null,
        contentKey = { backdropContent?.key(pageBackdropKey?.invoke()) },
        transientContentChanging = { backdropContent?.hasActiveIndication() == true },
        transientBoundsInWindow = { backdropContent?.activeIndicationBounds() },
        enabled = { Log.isLoggable("DuckReuseSheetMip", Log.DEBUG) },
    ) {
        retainedProfile.value?.let { profile ->
            GlasmioFittedSheetLayerPlacementProvider(
                perfettoCookie = perfetto?.cookie ?: 0,
                backgroundFrost = ContributorSheetBackgroundFrost,
            ) {
                AuthorDetailsDialog(
                    show = selectedLogin != null,
                    profile = profile,
                    onDismiss = {
                        perfetto?.markDismiss()
                        trace?.mark("dismiss.request")
                        selectedLogin = null
                    },
                    onDismissFinished = {
                        perfetto?.finish()
                        perfetto = null
                        trace?.finish()
                        retainedProfile.onDismissFinished()
                    },
                    trace = trace,
                    perfetto = perfetto,
                )
            }
        }
    }
}
