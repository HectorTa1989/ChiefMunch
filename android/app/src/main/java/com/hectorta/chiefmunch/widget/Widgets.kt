package com.hectorta.chiefmunch.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.*
import androidx.glance.unit.ColorProvider
import com.hectorta.chiefmunch.MainActivity
import com.hectorta.chiefmunch.data.PreferencesStore
import com.hectorta.chiefmunch.models.WidgetSnapshot
import kotlinx.coroutines.flow.first

// ─────────────────────────────────────────────────────────────
// Calorie Widget
// ─────────────────────────────────────────────────────────────

class CalorieAppWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = PreferencesStore(context).widgetSnapshot.first() ?: WidgetSnapshot()
        provideContent { GlanceTheme { CalorieContent(snapshot) } }
    }

    companion object {
        val SMALL  = DpSize(140.dp, 140.dp)
        val MEDIUM = DpSize(280.dp, 140.dp)
    }
}

class CalorieWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CalorieAppWidget()
}

@Composable
private fun CalorieContent(snapshot: WidgetSnapshot) {
    val bg    = ColorProvider(androidx.compose.ui.graphics.Color(0xFF0C0C0F))
    val cyan  = ColorProvider(androidx.compose.ui.graphics.Color(0xFF00D4D4))
    val white = ColorProvider(androidx.compose.ui.graphics.Color(0xFFFAFAFA))
    val muted = ColorProvider(androidx.compose.ui.graphics.Color(0xFFA1A1AA))

    val pct = if (snapshot.calorieGoal > 0)
        (snapshot.caloriesToday.toFloat() / snapshot.calorieGoal).coerceIn(0f, 1f)
    else 0f

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(bg)
            .cornerRadius(16.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(14.dp),
        verticalAlignment = Alignment.Vertical.Top
    ) {
        Text("Calories", style = TextStyle(fontSize = 11.sp, color = muted))
        Spacer(GlanceModifier.height(4.dp))
        Text(
            "%,d".format(snapshot.caloriesToday),
            style = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, color = cyan)
        )
        Text(
            "of %,d kcal".format(snapshot.calorieGoal),
            style = TextStyle(fontSize = 11.sp, color = muted)
        )
        Spacer(GlanceModifier.height(8.dp))
        // Progress bar approximation with Box
        Box(
            modifier = GlanceModifier.fillMaxWidth().height(6.dp).background(
                ColorProvider(androidx.compose.ui.graphics.Color(0xFF1A1A1F))
            ).cornerRadius(100.dp)
        ) {
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .background(cyan)
                    .cornerRadius(100.dp)
            ) {}
        }
        Spacer(GlanceModifier.height(6.dp))
        Text(
            "%,d remaining".format(maxOf(0, snapshot.calorieGoal - snapshot.caloriesToday)),
            style = TextStyle(fontSize = 11.sp, color = muted)
        )
    }
}

// ─────────────────────────────────────────────────────────────
// Protein Widget
// ─────────────────────────────────────────────────────────────

class ProteinAppWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = PreferencesStore(context).widgetSnapshot.first() ?: WidgetSnapshot()
        provideContent { GlanceTheme { ProteinContent(snapshot) } }
    }

    companion object {
        val SMALL  = DpSize(140.dp, 140.dp)
        val MEDIUM = DpSize(280.dp, 140.dp)
    }
}

class ProteinWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ProteinAppWidget()
}

@Composable
private fun ProteinContent(snapshot: WidgetSnapshot) {
    val bg    = ColorProvider(androidx.compose.ui.graphics.Color(0xFF0C0C0F))
    val cyan  = ColorProvider(androidx.compose.ui.graphics.Color(0xFF00D4D4))
    val muted = ColorProvider(androidx.compose.ui.graphics.Color(0xFFA1A1AA))

    val prot = snapshot.proteinToday.toInt()
    val pct  = if (snapshot.proteinGoal > 0)
        (prot.toFloat() / snapshot.proteinGoal).coerceIn(0f, 1f) else 0f

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(bg)
            .cornerRadius(16.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(14.dp),
        verticalAlignment = Alignment.Vertical.Top
    ) {
        Text("Protein", style = TextStyle(fontSize = 11.sp, color = muted))
        Spacer(GlanceModifier.height(4.dp))
        Text(
            "${prot}g",
            style = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, color = cyan)
        )
        Text(
            "of ${snapshot.proteinGoal}g",
            style = TextStyle(fontSize = 11.sp, color = muted)
        )
        Spacer(GlanceModifier.height(8.dp))
        Box(
            modifier = GlanceModifier.fillMaxWidth().height(6.dp).background(
                ColorProvider(androidx.compose.ui.graphics.Color(0xFF1A1A1F))
            ).cornerRadius(100.dp)
        ) {
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .background(cyan)
                    .cornerRadius(100.dp)
            ) {}
        }
        Spacer(GlanceModifier.height(6.dp))
        Text(
            "${maxOf(0, snapshot.proteinGoal - prot)}g remaining",
            style = TextStyle(fontSize = 11.sp, color = muted)
        )
    }
}
