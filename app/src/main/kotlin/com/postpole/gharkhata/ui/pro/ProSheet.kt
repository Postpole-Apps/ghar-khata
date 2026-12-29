package com.postpole.gharkhata.ui.pro

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CalendarViewMonth
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.annotation.StringRes
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.postpole.gharkhata.BuildConfig
import com.postpole.gharkhata.R
import com.postpole.gharkhata.billing.BillingMessage
import com.postpole.gharkhata.pro.ProDismissMethod
import com.postpole.gharkhata.pro.ProPromptTrigger
import com.postpole.gharkhata.ui.provider.BadgeShape
import com.postpole.gharkhata.ui.provider.FREE_ACTIVE_PROVIDER_LIMIT
import com.postpole.gharkhata.ui.theme.GharNumerals
import com.postpole.gharkhata.ui.theme.GharShapesExtra
import com.postpole.gharkhata.ui.theme.gharColors

/**
 * Why the Pro sheet was opened; shown under the price. [autoTrigger] is set for the automatic sheet only.
 * The hard gates (a locked feature was tapped) pause automatic prompts for 48 hours.
 */
enum class ProReason(val autoTrigger: ProPromptTrigger? = null) {
    GENERAL, PROVIDER_LIMIT, BILL_IMAGE, CSV, YEAR_SUMMARY, REMINDER,
    AUTO_BILL_MILESTONE(ProPromptTrigger.BILL_MILESTONE),
    ;

    val isHardGate: Boolean get() = this != GENERAL && autoTrigger == null
}

/** What was used to leave the sheet. */
internal enum class ProSheetExit { CLOSE_BUTTON, NOT_NOW_BUTTON, SCRIM_OR_BACK }

/** A scrim tap or the system back press is logged as `swipe`; the two buttons have their own values. */
internal fun dismissMethodFor(exit: ProSheetExit): ProDismissMethod = when (exit) {
    ProSheetExit.CLOSE_BUTTON -> ProDismissMethod.CLOSE
    ProSheetExit.NOT_NOW_BUTTON -> ProDismissMethod.NOT_NOW
    ProSheetExit.SCRIM_OR_BACK -> ProDismissMethod.SWIPE
}

/** What the sheet needs to draw itself; the screenshot tests build it directly. */
data class ProSheetState(
    val isPro: Boolean = false,
    val price: String? = null,
    val pending: Boolean = false,
    val unavailable: Boolean = false,
    val canBuy: Boolean = true,
    /** Show the "No ads" benefit: only in the ads-shipping build, and not to someone who already removed ads. */
    val showNoAds: Boolean = false,
)

/**
 * Pro upgrade as a modal bottom sheet. The only Pro surface in the app (there is no separate Pro route):
 * Today, Providers, the provider form, the bill preview, year summary and Settings all open this.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProSheet(
    onDismiss: () -> Unit,
    reason: ProReason = ProReason.PROVIDER_LIMIT,
    /** Auto prompt this sheet was opened from (the card's "See Pro"); carried into the purchase events. */
    attribution: ProPromptTrigger? = reason.autoTrigger,
    viewModel: ProViewModel = hiltViewModel(),
) {
    fun leave(exit: ProSheetExit) {
        viewModel.onDismissed(reason, dismissMethodFor(exit))
        onDismiss()
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val purchaseError = stringResource(R.string.pro_error_purchase)
    val launchError = stringResource(R.string.pro_error_launch)
    LaunchedEffect(viewModel) {
        viewModel.messages.collect {
            snackbarHostState.showSnackbar(
                when (it) {
                    BillingMessage.PURCHASE_ERROR -> purchaseError
                    BillingMessage.LAUNCH_FAILED -> launchError
                },
            )
        }
    }
    val restored = stringResource(R.string.pro_restore_done)
    val nothingToRestore = stringResource(R.string.pro_restore_nothing)
    val restoreError = stringResource(R.string.restore_failed)
    LaunchedEffect(viewModel) {
        viewModel.restoreResults.collect {
            snackbarHostState.showSnackbar(
                when (it) {
                    RestoreResult.RESTORED -> restored
                    RestoreResult.NOTHING_TO_RESTORE -> nothingToRestore
                    RestoreResult.ERROR -> restoreError
                },
            )
        }
    }
    val isPro by viewModel.isPro.collectAsStateWithLifecycle()
    val price by viewModel.price.collectAsStateWithLifecycle()
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    val unavailable by viewModel.productUnavailable.collectAsStateWithLifecycle()
    val hasRemoveAds by viewModel.hasRemoveAds.collectAsStateWithLifecycle()
    val activity = LocalContext.current.findActivity()
    LaunchedEffect(viewModel) { viewModel.onShown(reason, attribution) }
    // Once the purchase goes through the sheet has done its job.
    LaunchedEffect(isPro) { if (isPro) onDismiss() }

    ModalBottomSheet(
        onDismissRequest = { leave(ProSheetExit.SCRIM_OR_BACK) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = GharShapesExtra.SheetTop,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null,
    ) {
        Box {
            ProSheetContent(
                state = ProSheetState(
                    isPro, price, pending, unavailable,
                    canBuy = activity != null,
                    showNoAds = BuildConfig.ADS_SHIPPING && !hasRemoveAds && reason.autoTrigger == null,
                ),
                reason = reason,
                onBuy = { activity?.let { viewModel.buy(it, reason, attribution) } },
                onRestore = viewModel::restore,
                onClose = { leave(ProSheetExit.CLOSE_BUTTON) },
                onNotNow = { leave(ProSheetExit.NOT_NOW_BUTTON) },
            )
            SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
        }
    }
}

/** Stateless sheet body: gradient hero, benefit cards, always-free note, buy and restore. */
@Composable
internal fun ProSheetContent(
    state: ProSheetState,
    reason: ProReason,
    onBuy: () -> Unit,
    onRestore: () -> Unit,
    onClose: () -> Unit = {},
    onNotNow: () -> Unit = {},
) {
    val gk = MaterialTheme.gharColors
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        // Hero
        Box(Modifier.fillMaxWidth().clip(GharShapesExtra.SheetTop).background(Brush.verticalGradient(listOf(gk.heroVariant, gk.hero)))) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp)) {
            Box(
                Modifier.align(Alignment.CenterHorizontally).size(width = 32.dp, height = 4.dp)
                    .clip(CircleShape).background(gk.onHeroVariant.copy(alpha = 0.5f)),
            )
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(72.dp).clip(BadgeShape).background(gk.lime), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(52.dp).clip(CircleShape).background(gk.hero), contentAlignment = Alignment.Center) {
                        Icon(CrownIcon, contentDescription = null, tint = gk.saffron, modifier = Modifier.size(32.dp))
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(if (reason == ProReason.AUTO_BILL_MILESTONE) R.string.pro_prompt_sheet_title else R.string.pro_title),
                        style = MaterialTheme.typography.headlineSmall, color = gk.onHero,
                    )
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(state.price ?: "—", style = GharNumerals.L, color = gk.lime, maxLines = 1)
                        Text(
                            stringResource(R.string.pro_price_note),
                            style = MaterialTheme.typography.bodyMedium, color = gk.onHeroVariant,
                            modifier = Modifier.weight(1f, fill = false).padding(bottom = 8.dp),
                        )
                    }
                }
            }
            Text(
                reasonText(reason),
                style = MaterialTheme.typography.bodyLarge, color = gk.onHeroVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).size(48.dp)) {
            Icon(
                Icons.Filled.Close,
                contentDescription = stringResource(
                    if (reason.autoTrigger != null) R.string.pro_prompt_close_cd else R.string.pro_sheet_close,
                ),
                tint = gk.onHero,
            )
        }
        }

        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            proBenefitRows(proBenefits(showNoAds = state.showNoAds)).forEach { rowItems ->
                if (rowItems.size == 1 && rowItems[0].wide) {
                    BenefitCard(rowItems[0], Modifier.fillMaxWidth())
                } else {
                    Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowItems.forEach { BenefitCard(it, Modifier.weight(1f)) }
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(cs.primaryContainer).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = cs.onPrimaryContainer)
                Text(stringResource(R.string.pro_always_free), style = MaterialTheme.typography.bodyLarge, color = cs.onPrimaryContainer)
            }

            when {
                state.isPro -> Text(
                    stringResource(R.string.pro_active), style = MaterialTheme.typography.titleMedium,
                    color = cs.primary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                )
                state.pending -> Text(stringResource(R.string.pro_pending), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 8.dp))
                state.unavailable && state.price == null -> Text(stringResource(R.string.pro_unavailable), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 8.dp))
                else -> {
                    val enabled = state.price != null && state.canBuy
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(CircleShape)
                            .background(if (enabled) gk.hero else cs.surfaceContainerHigh)
                            .clickable(enabled = enabled, role = Role.Button, onClick = onBuy),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            state.price?.let { stringResource(R.string.pro_buy, it) } ?: stringResource(R.string.pro_loading),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (enabled) gk.lime else cs.onSurfaceVariant,
                        )
                    }
                }
            }
            TextButton(onClick = onNotNow, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.pro_prompt_not_now), style = MaterialTheme.typography.titleMedium)
            }
            Box(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onRestore),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.pro_restore), style = MaterialTheme.typography.titleMedium, color = cs.primary)
            }
        }
    }
}

internal enum class ProBenefitTone { LIME, SAFFRON, TERTIARY, PRIMARY, HERO, SECONDARY }

/** One line of the Pro sheet's benefit list. Add a shipped Pro feature here and nowhere else. */
internal data class ProBenefit(
    val icon: ImageVector,
    val tone: ProBenefitTone,
    @StringRes val titleRes: Int,
    @StringRes val noteRes: Int? = null,
    val wide: Boolean = false,
)

/** Every feature gated behind Pro today, in display order. */
internal fun proBenefits(showNoAds: Boolean): List<ProBenefit> = buildList {
    add(ProBenefit(Icons.Outlined.PersonAdd, ProBenefitTone.LIME, R.string.pro_benefit_providers, R.string.pro_benefit_providers_note))
    add(ProBenefit(Icons.Outlined.Image, ProBenefitTone.SAFFRON, R.string.pro_benefit_image))
    add(ProBenefit(Icons.Outlined.TableChart, ProBenefitTone.TERTIARY, R.string.pro_benefit_csv))
    add(ProBenefit(Icons.Outlined.NotificationsActive, ProBenefitTone.PRIMARY, R.string.pro_benefit_reminder))
    add(ProBenefit(Icons.Outlined.CalendarViewMonth, ProBenefitTone.HERO, R.string.pro_benefit_year, wide = true))
    add(ProBenefit(Icons.Outlined.PictureAsPdf, ProBenefitTone.SAFFRON, R.string.pro_feature_household_pack, wide = true))
    add(ProBenefit(Icons.Outlined.Edit, ProBenefitTone.TERTIARY, R.string.pro_benefit_personal_bill, wide = true))
    if (showNoAds) add(ProBenefit(Icons.Outlined.Block, ProBenefitTone.SECONDARY, R.string.pro_benefit_no_ads, wide = true))
}

/** Narrow items sit two per row; wide items take a row each. */
private fun proBenefitRows(items: List<ProBenefit>): List<List<ProBenefit>> {
    val rows = mutableListOf<List<ProBenefit>>()
    val pending = mutableListOf<ProBenefit>()
    for (item in items) {
        if (item.wide) {
            if (pending.isNotEmpty()) { rows += pending.toList(); pending.clear() }
            rows += listOf(item)
        } else {
            pending += item
            if (pending.size == 2) { rows += pending.toList(); pending.clear() }
        }
    }
    if (pending.isNotEmpty()) rows += pending.toList()
    return rows
}

@Composable
private fun reasonText(reason: ProReason): String = when (reason) {
    ProReason.PROVIDER_LIMIT -> stringResource(R.string.pro_reason_provider_limit, FREE_ACTIVE_PROVIDER_LIMIT)
    ProReason.BILL_IMAGE -> stringResource(R.string.pro_reason_bill_image)
    ProReason.CSV -> stringResource(R.string.pro_reason_csv)
    ProReason.YEAR_SUMMARY -> stringResource(R.string.pro_reason_year_summary)
    ProReason.REMINDER -> stringResource(R.string.pro_reason_reminder)
    ProReason.GENERAL -> stringResource(R.string.pro_reason_general)
    ProReason.AUTO_BILL_MILESTONE -> stringResource(R.string.pro_prompt_sheet_subtitle)
}

@Composable
private fun BenefitCard(item: ProBenefit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val gk = MaterialTheme.gharColors
    val (badge, onBadge) = when (item.tone) {
        ProBenefitTone.LIME -> gk.lime to gk.onLime
        ProBenefitTone.SAFFRON -> gk.saffronContainer to gk.onSaffronContainer
        ProBenefitTone.TERTIARY -> cs.tertiaryContainer to cs.onTertiaryContainer
        ProBenefitTone.PRIMARY -> cs.primaryContainer to cs.onPrimaryContainer
        ProBenefitTone.HERO -> gk.hero to gk.lime
        ProBenefitTone.SECONDARY -> cs.secondaryContainer to cs.onSecondaryContainer
    }
    val icon = item.icon
    val wide = item.wide
    val title = stringResource(item.titleRes)
    val note = item.noteRes?.let { stringResource(it, FREE_ACTIVE_PROVIDER_LIMIT) }
    val content: @Composable () -> Unit = {
        Box(Modifier.size(40.dp).clip(BadgeShape).background(badge), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = onBadge, modifier = Modifier.size(22.dp))
        }
        Column {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium), color = cs.onSurface)
            if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp), color = cs.onSurfaceVariant)
        }
    }
    if (wide) {
        Row(
            modifier.clip(GharShapesExtra.Card).background(cs.surfaceContainerHigh).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) { content() }
    } else {
        Column(
            modifier.clip(GharShapesExtra.Card).background(cs.surfaceContainerHigh).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { content() }
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
