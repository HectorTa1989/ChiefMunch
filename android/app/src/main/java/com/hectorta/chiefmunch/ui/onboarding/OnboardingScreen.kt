package com.hectorta.chiefmunch.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.*
import com.hectorta.chiefmunch.ui.theme.*

// Onboarding Colors Local holder for Choose Look live preview
data class OnboardingColors(
    val bgBase: Color,
    val bgSurface: Color,
    val bgSurface2: Color,
    val bgSurface3: Color,
    val bgOverlay: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentGlow: Color,
    val accentBg: Color
)

val LocalOnboardingColors = staticCompositionLocalOf {
    OnboardingColors(
        bgBase = Color(0xFF09090B),
        bgSurface = Color(0xFF0C0C0F),
        bgSurface2 = Color(0xFF141418),
        bgSurface3 = Color(0xFF1A1A1F),
        bgOverlay = Color(0xFF27272A),
        textPrimary = Color(0xFFFAFAFA),
        textSecondary = Color(0xFFA1A1AA),
        textMuted = Color(0xFF52525B),
        accent = Color(0xFF00D4D4),
        accentGlow = Color(0xFF00FFFF),
        accentBg = Color(0x1A00D4D4)
    )
}

@Composable
fun OnboardingScreen(container: AppContainer, onComplete: () -> Unit) {
    val vm: OnboardingViewModel = androidx.lifecycle.viewmodel.compose.viewModel {
        OnboardingViewModel(container)
    }
    val state by vm.state.collectAsState()

    val isDark = state.appearanceMode == "dark"
    val currentTheme = AppThemeColor.fromKey(state.selectedThemeKey)
    val colors = OnboardingColors(
        bgBase = if (isDark) Color(0xFF09090B) else Color(0xFFF4F4F5),
        bgSurface = if (isDark) Color(0xFF0C0C0F) else Color(0xFFFFFFFF),
        bgSurface2 = if (isDark) Color(0xFF141418) else Color(0xFFE4E4E7),
        bgSurface3 = if (isDark) Color(0xFF1A1A1F) else Color(0xFFD4D4D8),
        bgOverlay = if (isDark) Color(0xFF27272A) else Color(0xFFE4E4E7),
        textPrimary = if (isDark) Color(0xFFFAFAFA) else Color(0xFF18181B),
        textSecondary = if (isDark) Color(0xFFA1A1AA) else Color(0xFF71717A),
        textMuted = if (isDark) Color(0xFF52525B) else Color(0xFFA1A1AA),
        accent = currentTheme.start,
        accentGlow = currentTheme.end,
        accentBg = currentTheme.start.copy(alpha = 0.1f)
    )

    CompositionLocalProvider(LocalOnboardingColors provides colors) {
        val BgBase = colors.bgBase
        val CyanAccent = colors.accent
        val BgSurface2 = colors.bgSurface2

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BgBase)
        ) {
            AnimatedContent(targetState = state.step, label = "step") { step ->
                when (step) {
                    0 -> WelcomeStep(onNext = vm::nextStep)
                    1 -> RatingStep(onNext = vm::nextStep, onBack = vm::prevStep)
                    2 -> HeightWeightStep(state = state, vm = vm, onNext = vm::nextStep, onBack = vm::prevStep)
                    3 -> ActivityStep(state = state, vm = vm, onNext = vm::nextStep, onBack = vm::prevStep)
                    4 -> GoalStep(state = state, vm = vm, onNext = vm::nextStep, onBack = vm::prevStep)
                    5 -> PlanReadyStep(state = state, onNext = vm::nextStep, onBack = vm::prevStep)
                    6 -> ChooseYourLookStep(state = state, vm = vm, onNext = vm::nextStep, onBack = vm::prevStep)
                    7 -> ApiKeyStep(
                        state = state, vm = vm,
                        onComplete = {
                            vm.save()
                            onComplete()
                        },
                        onSkip = {
                            vm.save()
                            onComplete()
                        },
                        onBack = vm::prevStep
                    )
                }
            }

            // Step dots
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                (0..7).forEach { i ->
                    Box(
                        modifier = Modifier
                            .size(if (i == state.step) 20.dp else 8.dp, 8.dp)
                            .clip(CircleShape)
                            .background(if (i == state.step) CyanAccent else BgSurface2)
                    )
                }
            }
        }
    }
}

// ── Step 0: Welcome ──────────────────────────────────────────

@Composable
private fun WelcomeStep(onNext: () -> Unit) {
    val colors = LocalOnboardingColors.current
    val BgBase = colors.bgBase
    val BgSurface = colors.bgSurface
    val BgSurface2 = colors.bgSurface2
    val BgSurface3 = colors.bgSurface3
    val BgOverlay = colors.bgOverlay
    val TextPrimary = colors.textPrimary
    val TextSecondary = colors.textSecondary
    val TextMuted = colors.textMuted
    val CyanAccent = colors.accent
    val CyanGlow = colors.accentGlow
    val CyanAccentBg = colors.accentBg

    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(100.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(CyanAccent)
        ) {
            Text("CM", fontSize = 36.sp, fontWeight = FontWeight.Black, color = BgBase)
        }

        Spacer(Modifier.height(32.dp))

        Text(
            "ChiefMunch",
            style = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.ExtraBold, color = TextPrimary
            )
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "AI-powered food tracking.\nSnap, scan, or speak your meals.",
            style = MaterialTheme.typography.bodyLarge,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(48.dp))

        listOf(
            "📸  AI photo analysis",
            "🎙️  Voice food logging",
            "📊  Macro & calorie tracking",
            "🤖  Personal nutrition coach"
        ).forEach { feat ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(feat, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            }
        }

        Spacer(Modifier.height(48.dp))

        OnboardingCTA("Get Started", onNext)
    }
}

// ── Step 1: Give us a rating (Social Proof) ──────────────────

@Composable
private fun RatingStep(onNext: () -> Unit, onBack: () -> Unit) {
    val colors = LocalOnboardingColors.current
    val BgBase = colors.bgBase
    val BgSurface = colors.bgSurface
    val BgSurface2 = colors.bgSurface2
    val BgSurface3 = colors.bgSurface3
    val BgOverlay = colors.bgOverlay
    val TextPrimary = colors.textPrimary
    val TextSecondary = colors.textSecondary
    val TextMuted = colors.textMuted
    val CyanAccent = colors.accent
    val CyanGlow = colors.accentGlow
    val CyanAccentBg = colors.accentBg

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 48.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.offset(x = (-12).dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
        }
        
        Spacer(Modifier.height(16.dp))
        
        Text(
            "Give us a rating",
            fontSize = 32.sp,
            fontWeight = FontWeight.ExtraBold,
            color = TextPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        
        Spacer(Modifier.height(16.dp))
        
        // Large stars display
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            repeat(5) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = null,
                    tint = Color(0xFFFFB300),
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        
        Spacer(Modifier.height(24.dp))
        
        Text(
            "This app was designed for people like you.",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            "+ 50,000 people",
            fontSize = 16.sp,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
        )
        
        Spacer(Modifier.height(28.dp))
        
        // Testimonials
        listOf(
            Triple("Landon Moore", 5, "Finally a calorie tracker that uses AI. The photo scanner alone is worth it. I never miss a log anymore."),
            Triple("Konnor Jung", 5, "This app has been a game changer. The AI coach and barcode scanner have kept me incredibly consistent with my daily logging."),
            Triple("Ethan Levi", 5, "Simple, fast, and the design is beautiful. Makes calorie counting actually fun.")
        ).forEach { (user, rating, review) ->
            Card(
                colors = CardDefaults.cardColors(containerColor = BgSurface),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(0.5.dp, BgOverlay),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(user, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 16.sp)
                        Spacer(Modifier.width(8.dp))
                        Row {
                            repeat(rating) {
                                Icon(Icons.Filled.Star, null, tint = Color(0xFFFFB300), modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(review, color = TextSecondary, fontSize = 14.sp)
                }
            }
        }
        
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(16.dp))
        OnboardingCTA("Continue", onNext)
        Spacer(Modifier.height(16.dp)) // Avoid indicator overlap
    }
}

// ── Step 2: Height & Weight Pickers ──────────────────────────

@Composable
private fun HeightWeightStep(
    state: OnboardingState,
    vm: OnboardingViewModel,
    onNext: () -> Unit,
    onBack: () -> Unit
) {
    val colors = LocalOnboardingColors.current
    val BgBase = colors.bgBase
    val BgSurface = colors.bgSurface
    val BgSurface2 = colors.bgSurface2
    val BgSurface3 = colors.bgSurface3
    val BgOverlay = colors.bgOverlay
    val TextPrimary = colors.textPrimary
    val TextSecondary = colors.textSecondary
    val TextMuted = colors.textMuted
    val CyanAccent = colors.accent
    val CyanGlow = colors.accentGlow
    val CyanAccentBg = colors.accentBg

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 48.dp)
    ) {
        OnboardingHeader("Height & weight", "We use this to calculate your daily goals.", onBack)
        Spacer(Modifier.height(20.dp))

        // Metric/Imperial toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp)
                .background(BgSurface, RoundedCornerShape(10.dp))
                .border(1.dp, BgOverlay, RoundedCornerShape(10.dp))
                .padding(3.dp)
        ) {
            listOf("Imperial" to false, "Metric" to true).forEach { (label, isMetric) ->
                val selected = state.isMetric == isMetric
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) CyanAccent else Color.Transparent)
                        .clickable { vm.setIsMetric(isMetric) }
                        .padding(vertical = 8.dp)
                ) {
                    Text(
                        label,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) BgBase else TextSecondary,
                        fontSize = 14.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(28.dp))
        OnboardingLabel("How tall are you?")
        val heightRange = if (state.isMetric) 120..220 else 48..96 // Inches 4ft to 8ft
        val heightVal = state.heightCm.toIntOrNull() ?: (if (state.isMetric) 175 else 69)
        
        WheelPicker(
            value = heightVal,
            onValueChange = { vm.setHeight(it.toString()) },
            range = heightRange,
            label = if (state.isMetric) "cm" else "inches"
        )

        Spacer(Modifier.height(28.dp))
        OnboardingLabel("What's your weight?")
        val weightRange = if (state.isMetric) 40..200 else 80..400
        val weightVal = state.weightKg.toIntOrNull() ?: (if (state.isMetric) 70 else 154)

        WheelPicker(
            value = weightVal,
            onValueChange = { vm.setWeight(it.toString()) },
            range = weightRange,
            label = if (state.isMetric) "kg" else "lbs"
        )

        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(24.dp))
        OnboardingCTA("Continue", onNext)
        Spacer(Modifier.height(16.dp))
    }
}

// ── Step 3: Tell us a bit about your daily routine ───────────

@Composable
private fun ActivityStep(
    state: OnboardingState,
    vm: OnboardingViewModel,
    onNext: () -> Unit,
    onBack: () -> Unit
) {
    val colors = LocalOnboardingColors.current
    val BgBase = colors.bgBase
    val BgSurface = colors.bgSurface
    val BgSurface2 = colors.bgSurface2
    val BgSurface3 = colors.bgSurface3
    val BgOverlay = colors.bgOverlay
    val TextPrimary = colors.textPrimary
    val TextSecondary = colors.textSecondary
    val TextMuted = colors.textMuted
    val CyanAccent = colors.accent
    val CyanGlow = colors.accentGlow
    val CyanAccentBg = colors.accentBg

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 48.dp)
    ) {
        OnboardingHeader("Tell us a bit about your daily routine.", "On most days you are...", onBack)
        Spacer(Modifier.height(28.dp))

        ActivityLevel.entries.filter { it != ActivityLevel.EXTRA_ACTIVE }.forEach { level ->
            val selected = state.activityLevel == level
            val (desc, sub) = when (level) {
                ActivityLevel.SEDENTARY -> "Sedentary" to "(mostly seated, little exercise)"
                ActivityLevel.LIGHT -> "Lightly Active" to "(some walking or light movement)"
                ActivityLevel.MODERATE -> "Active" to "(regular workouts or physical tasks)"
                else -> "Very Active" to "(intense exercise or very physical job)"
            }
            
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (selected) CyanAccentBg else BgSurface)
                    .border(
                        if (selected) 2.dp else 1.dp,
                        if (selected) CyanAccent else BgOverlay,
                        RoundedCornerShape(16.dp)
                    )
                    .clickable { vm.setActivity(level) }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        desc,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) CyanAccent else TextPrimary
                    )
                    Text(sub, fontSize = 14.sp, color = TextSecondary)
                }
                if (selected) {
                    Icon(Icons.Default.CheckCircle, null, tint = CyanAccent)
                }
            }
        }

        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(24.dp))
        OnboardingCTA("Continue", onNext)
        Spacer(Modifier.height(16.dp))
    }
}

// ── Step 4: Goals ────────────────────────────────────────────

@Composable
private fun GoalStep(
    state: OnboardingState,
    vm: OnboardingViewModel,
    onNext: () -> Unit,
    onBack: () -> Unit
) {
    val colors = LocalOnboardingColors.current
    val BgBase = colors.bgBase
    val BgSurface = colors.bgSurface
    val BgSurface2 = colors.bgSurface2
    val BgSurface3 = colors.bgSurface3
    val BgOverlay = colors.bgOverlay
    val TextPrimary = colors.textPrimary
    val TextSecondary = colors.textSecondary
    val TextMuted = colors.textMuted
    val CyanAccent = colors.accent
    val CyanGlow = colors.accentGlow
    val CyanAccentBg = colors.accentBg

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 48.dp)
    ) {
        OnboardingHeader("Your Goal", "What are you working towards?", onBack)
        Spacer(Modifier.height(28.dp))

        WeightGoal.entries.forEach { goal ->
            val selected = state.goal == goal
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (selected) CyanAccentBg else BgSurface)
                    .border(
                        if (selected) 2.dp else 1.dp,
                        if (selected) CyanAccent else BgOverlay,
                        RoundedCornerShape(16.dp)
                    )
                    .clickable { vm.setGoal(goal) }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val icon = when (goal) {
                    WeightGoal.LOSE     -> "📉"
                    WeightGoal.MAINTAIN -> "⚖️"
                    WeightGoal.GAIN     -> "📈"
                }
                Text(icon, fontSize = 22.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(goal.displayName,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = if (selected) CyanAccent else TextPrimary
                    )
                }
                if (selected) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = CyanAccent,
                        modifier = Modifier.size(22.dp))
                }
            }
        }

        Spacer(Modifier.height(28.dp))

        // Goal weight
        val label = if (state.isMetric) "Goal weight (kg, optional)" else "Goal weight (lbs, optional)"
        OnboardingTextField(label, state.goalWeightKg) { vm.setGoalWeight(it) }

        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(24.dp))
        OnboardingCTA("Continue", onNext)
        Spacer(Modifier.height(16.dp))
    }
}

// ── Step 5: Your plan is ready ───────────────────────────────

@Composable
private fun PlanReadyStep(
    state: OnboardingState,
    onNext: () -> Unit,
    onBack: () -> Unit
) {
    val colors = LocalOnboardingColors.current
    val BgBase = colors.bgBase
    val BgSurface = colors.bgSurface
    val BgSurface2 = colors.bgSurface2
    val BgSurface3 = colors.bgSurface3
    val BgOverlay = colors.bgOverlay
    val TextPrimary = colors.textPrimary
    val TextSecondary = colors.textSecondary
    val TextMuted = colors.textMuted
    val CyanAccent = colors.accent
    val CyanGlow = colors.accentGlow
    val CyanAccentBg = colors.accentBg

    // Perform dynamic goal macro calculation based on input values
    val weight = (state.weightKg.toDoubleOrNull() ?: 70.0).let {
        if (state.isMetric) it else it * 0.453592
    }
    val height = (state.heightCm.toDoubleOrNull() ?: 175.0).let {
        if (state.isMetric) it else it * 2.54
    }
    
    val profile = UserProfile(
        weightKg = weight,
        heightCm = height,
        activityLevel = state.activityLevel,
        goal = state.goal
    )
    
    val kcal = profile.effectiveCalories
    val protein = profile.effectiveProtein
    val carbs = profile.effectiveCarbs
    val fat = profile.effectiveFat

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 48.dp)
    ) {
        OnboardingHeader("Your plan is ready", "Personalized daily targets, built to reach your goals.", onBack)
        
        Spacer(Modifier.height(28.dp))
        
        // Large Calorie display card
        Card(
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = BgSurface)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(CyanAccent, CyanGlow.copy(alpha = 0.8f))))
                    .padding(vertical = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("DAILY CALORIES", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = BgBase)
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text("%,d".format(kcal), fontSize = 48.sp, fontWeight = FontWeight.Black, color = BgBase)
                        Text(" kcal", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = BgBase, modifier = Modifier.padding(bottom = 10.dp))
                    }
                }
            }
        }
        
        Spacer(Modifier.height(16.dp))
        
        // Macro splits display
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                Triple("💪", "${protein}g", "Protein"),
                Triple("🌾", "${carbs}g", "Carbs"),
                Triple("💧", "${fat}g", "Fats")
            ).forEach { (emoji, amount, name) ->
                Card(
                    modifier = Modifier.weight(1f).border(1.dp, BgOverlay, RoundedCornerShape(16.dp)),
                    colors = CardDefaults.cardColors(containerColor = BgSurface),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(emoji, fontSize = 24.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(amount, fontSize = 18.sp, fontWeight = FontWeight.Black, color = TextPrimary)
                        Text(name, fontSize = 12.sp, color = TextSecondary)
                    }
                }
            }
        }
        
        Spacer(Modifier.height(20.dp))
        
        Text(
            "✓ Includes ${(protein * 0.25).toInt()}g of fiber daily - tuned to your body, goals, and activity.",
            fontSize = 14.sp,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        )
        
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(24.dp))
        OnboardingCTA("Import", onNext)
        Spacer(Modifier.height(16.dp))
    }
}

// ── Step 6: Choose Your Look ─────────────────────────────────

@Composable
private fun ChooseYourLookStep(
    state: OnboardingState,
    vm: OnboardingViewModel,
    onNext: () -> Unit,
    onBack: () -> Unit
) {
    val colors = LocalOnboardingColors.current
    val BgBase = colors.bgBase
    val BgSurface = colors.bgSurface
    val BgSurface2 = colors.bgSurface2
    val BgSurface3 = colors.bgSurface3
    val BgOverlay = colors.bgOverlay
    val TextPrimary = colors.textPrimary
    val TextSecondary = colors.textSecondary
    val TextMuted = colors.textMuted
    val CyanAccent = colors.accent
    val CyanGlow = colors.accentGlow
    val CyanAccentBg = colors.accentBg

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 48.dp)
    ) {
        OnboardingHeader("Choose your look", "Select appearance and color theme.", onBack)
        Spacer(Modifier.height(28.dp))
        
        OnboardingLabel("DISPLAY MODE")
        
        // Display mode selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(BgSurface, RoundedCornerShape(12.dp))
                .border(0.5.dp, BgOverlay, RoundedCornerShape(12.dp))
                .padding(4.dp)
        ) {
            listOf("Light" to "light", "Dark" to "dark").forEach { (label, mode) ->
                val selected = state.appearanceMode == mode
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) BgSurface2 else Color.Transparent)
                        .border(if (selected) 1.dp else 0.dp, if (selected) CyanAccent else Color.Transparent, RoundedCornerShape(8.dp))
                        .clickable { vm.setAppearanceMode(mode) }
                        .padding(vertical = 12.dp)
                ) {
                    Text(
                        label,
                        color = if (selected) TextPrimary else TextSecondary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
        
        Spacer(Modifier.height(24.dp))
        OnboardingLabel("COLOR THEME")
        
        // Color theme grid (6 gradient themes)
        val themes = listOf(
            Triple("purple", "Aurora", listOf(Color(0xFF8B5CF6), Color(0xFF3B82F6))),
            Triple("cyan", "Cosmic Tide", listOf(Color(0xFF00D4D4), Color(0xFF00FFFF))),
            Triple("green", "Verdant", listOf(Color(0xFF10B981), Color(0xFF34D399))),
            Triple("amber", "Midas", listOf(Color(0xFFF59E0B), Color(0xFFFBBF24))),
            Triple("orange", "Inferno", listOf(Color(0xFFF97316), Color(0xFFEF4444))),
            Triple("teal", "Eclipse", listOf(Color(0xFF14B8A6), Color(0xFF0D9488)))
        )
        
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            themes.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { (key, name, grads) ->
                        val selected = state.selectedThemeKey == key
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(BgSurface)
                                .border(
                                    if (selected) 2.dp else 1.dp,
                                    if (selected) CyanAccent else BgOverlay,
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable { vm.setThemeKey(key) }
                                .padding(12.dp)
                        ) {
                            Column {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Brush.horizontalGradient(grads))
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(name, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 14.sp)
                                    RadioButton(
                                        selected = selected,
                                        onClick = { vm.setThemeKey(key) },
                                        colors = RadioButtonDefaults.colors(
                                            selectedColor = CyanAccent,
                                            unselectedColor = TextMuted
                                        ),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(24.dp))
        OnboardingCTA("Continue", onNext)
        Spacer(Modifier.height(16.dp))
    }
}

// ── Step 7: API Key ──────────────────────────────────────────

@Composable
private fun ApiKeyStep(
    state: OnboardingState,
    vm: OnboardingViewModel,
    onComplete: () -> Unit,
    onSkip: () -> Unit,
    onBack: () -> Unit
) {
    val colors = LocalOnboardingColors.current
    val BgBase = colors.bgBase
    val BgSurface = colors.bgSurface
    val BgSurface2 = colors.bgSurface2
    val BgSurface3 = colors.bgSurface3
    val BgOverlay = colors.bgOverlay
    val TextPrimary = colors.textPrimary
    val TextSecondary = colors.textSecondary
    val TextMuted = colors.textMuted
    val CyanAccent = colors.accent
    val CyanGlow = colors.accentGlow
    val CyanAccentBg = colors.accentBg

    var showKey by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 48.dp)
    ) {
        OnboardingHeader("AI Provider", "Add a Gemini key for free AI food analysis, or skip to use ChiefMunch Plus.", onBack)
        Spacer(Modifier.height(28.dp))

        Text("Recommended: Google Gemini (free tier)", style = MaterialTheme.typography.bodySmall, color = CyanAccent)
        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = state.geminiKey,
            onValueChange = vm::setGeminiKey,
            label = { Text("Gemini API Key", color = TextMuted) },
            modifier = Modifier.fillMaxWidth(),
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { showKey = !showKey }) {
                    Icon(
                        if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = null, tint = TextMuted
                    )
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor   = CyanAccent,
                unfocusedBorderColor = BgOverlay,
                focusedContainerColor   = BgSurface,
                unfocusedContainerColor = BgSurface,
                focusedTextColor  = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            shape = RoundedCornerShape(12.dp)
        )

        Spacer(Modifier.height(12.dp))
        Text(
            "Get a free Gemini key at aistudio.google.com. Your key is stored encrypted on-device only.",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted
        )

        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(24.dp))
        OnboardingCTA("Start ChiefMunching", onComplete)
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onSkip, modifier = Modifier.fillMaxWidth()) {
            Text("Skip for now", color = TextMuted)
        }
        Spacer(Modifier.height(16.dp))
    }
}

// ── Reusable onboarding components ──────────────────────────

@Composable
private fun OnboardingHeader(title: String, subtitle: String, onBack: () -> Unit) {
    val colors = LocalOnboardingColors.current
    Row(verticalAlignment = Alignment.Top) {
        IconButton(onClick = onBack, modifier = Modifier.offset(x = (-12).dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
        }
        Column {
            Text(title, style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.ExtraBold, color = colors.textPrimary
            ))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
        }
    }
}

@Composable
private fun OnboardingCTA(text: String, onClick: () -> Unit) {
    val colors = LocalOnboardingColors.current
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(54.dp),
        shape = RoundedCornerShape(100.dp),
        colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
    ) {
        Text(text, fontWeight = FontWeight.Bold, color = colors.bgBase,
            style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun OnboardingLabel(text: String) {
    val colors = LocalOnboardingColors.current
    Text(text, style = MaterialTheme.typography.labelLarge, color = colors.textSecondary,
        modifier = Modifier.padding(bottom = 6.dp))
}

@Composable
private fun OnboardingTextField(label: String, value: String, onValue: (String) -> Unit) {
    val colors = LocalOnboardingColors.current
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label, color = colors.textMuted) },
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor   = colors.accent,
            unfocusedBorderColor = colors.bgOverlay,
            focusedContainerColor   = colors.bgSurface,
            unfocusedContainerColor = colors.bgSurface,
            focusedTextColor  = colors.textPrimary,
            unfocusedTextColor = colors.textPrimary
        ),
        shape = RoundedCornerShape(12.dp)
    )
}

@Composable
private fun WheelPicker(
    value: Int,
    onValueChange: (Int) -> Unit,
    range: IntRange,
    label: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalOnboardingColors.current
    val rangeList = range.toList()
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = rangeList.indexOf(value).coerceAtLeast(0))
    val coroutineScope = rememberCoroutineScope()
    val snapBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }.collect { index ->
            val newVal = rangeList.getOrNull(index + 1)
            if (newVal != null && newVal != value) {
                onValueChange(newVal)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(110.dp)
            .background(colors.bgSurface, RoundedCornerShape(12.dp))
            .border(0.5.dp, colors.bgOverlay, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        // Selection indicator lines
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(colors.accent.copy(alpha = 0.08f))
                .border(0.5.dp, colors.accent.copy(alpha = 0.5f))
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                flingBehavior = snapBehavior,
                modifier = Modifier
                    .width(80.dp)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top spacing
                item { Box(modifier = Modifier.height(34.dp)) }
                
                items(rangeList.size) { index ->
                    val valItem = rangeList[index]
                    val isSelected = valItem == value
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = valItem.toString(),
                            color = if (isSelected) colors.accent else colors.textMuted,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            fontSize = if (isSelected) 18.sp else 14.sp
                        )
                    }
                }
                
                // Bottom spacing
                item { Box(modifier = Modifier.height(34.dp)) }
            }
            
            Text(
                text = label,
                fontSize = 14.sp,
                color = colors.textSecondary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
    }
}
