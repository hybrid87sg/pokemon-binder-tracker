package com.hybrid87sg.bindertracker.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hybrid87sg.bindertracker.R
import com.hybrid87sg.bindertracker.data.Card
import com.hybrid87sg.bindertracker.ui.theme.AppColors

/**
 * "Find on Shopee": opens a Shopee Singapore search for a card you're missing.
 *
 * It's a search, not a saved listing, so it always shows what's for sale right
 * now (listings sell out fast) and needs no server or keys. Opens the Shopee app
 * if it's installed, otherwise the browser.
 */
object Shopee {
    /** Shopee's orange, so the button reads as "Shopee" at a glance. */
    val Orange = Color(0xFFEE4D2D)

    /** The search words, e.g. "pokemon Ho-Oh 012 30th Celebration". */
    fun searchWords(card: Card): String =
        listOf("pokemon", card.name, card.number, card.setName).filter { it.isNotBlank() }.joinToString(" ")

    fun searchUrl(card: Card): String =
        "https://shopee.sg/search?keyword=" + Uri.encode(searchWords(card))

    fun open(context: Context, card: Card) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(searchUrl(card))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // No app can open web links: nothing to do.
        }
    }
}

/** The orange "Find on Shopee" pill under "Scan it in" on a missing card. */
@Composable
fun FindOnShopeeButton(card: Card, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Button(
        onClick = { Shopee.open(context, card) },
        modifier = modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = RoundedCornerShape(50),
        elevation = null,
        colors = ButtonDefaults.buttonColors(containerColor = Shopee.Orange, contentColor = Color.White),
    ) {
        Icon(painterResource(R.drawable.ic_cart), contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text("Find on Shopee", style = MaterialTheme.typography.labelLarge)
    }
}

/** "Shop missing cards": every missing card in the list, tap one to search Shopee for it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopMissingSheet(cards: List<Card>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppColors.Surface,
    ) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.8f).padding(horizontal = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Shop missing cards", style = MaterialTheme.typography.titleLarge, color = AppColors.Ink)
            Text(
                "Tap a card to search Shopee for it. You'll see what's for sale right now.",
                style = MaterialTheme.typography.bodySmall,
                color = AppColors.Muted,
            )
            Spacer(Modifier.size(6.dp))
            LazyColumn(Modifier.fillMaxWidth()) {
                items(cards, key = { it.id }) { card ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp))
                            .clickable { Shopee.open(context, card) }.padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(card.name, fontWeight = FontWeight.SemiBold, color = AppColors.Ink)
                            Text("#${card.number} · ${card.setName}", style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                        }
                        Text(
                            "Shopee ›",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Shopee.Orange).padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                    HorizontalDivider(color = AppColors.Muted.copy(alpha = 0.15f))
                }
            }
        }
    }
}
