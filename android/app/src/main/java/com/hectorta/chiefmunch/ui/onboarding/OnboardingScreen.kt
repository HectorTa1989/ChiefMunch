package com.hectorta.chiefmunch.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.*
import com.hectorta.chiefmunch.ui.theme.*

// ─────────────────────────────────────────────────────────────
// Onboarding — 4 steps: Welcome · Profile · Goals · API key
// Obsidian Cyan theme throughout
// ─────────────────────────────────────────────────────────────

@Composable
fun OnboardingScreen(container: AppContainer, onComplete: () -> Unit) {
    val vm: OnboardingViewModel = androidx.lifecycle.viewmodel.compose.viewModel {
        OnboardingViewModel(container)
    }
    val state by vm.state.collectAsState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase)
    ) {
        AnimatedContent(targetState = state.step, label = "step") { step ->
            when (step) {
                0 -> WelcomeStep(onNext = vm::nextStep)
                1 -> ProfileStep(state = state, vm = vm, onNext = vm::nextStep, onBack = vm::prevStep)
                2 -> GoalStep(state = state, vm = vm, onNext = vm::nextStep, onBack = vm::prevStep)
                3 -> ApiKeyStep(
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
                .padding(bottom = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            (0..3).forEach { i ->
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

// ── Step 0: Welcome ──────────────────────────────────────────

@Composable
private fun WelcomeStep(onNext: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // App icon placeholder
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

// ── Step 1: Profile ──────────────────────────────────────────

@Composable
private fun ProfileStep(
    state: OnboardingState,
    vm: OnboardingViewModel,
    onNext: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 24.dp, vertical = 48.dp)
    ) {
        OnboardingHeader("Your Profile", "We use this to calculate your calorie and macro goals.", onBack)
        Spacer(Modifier.height(28.dp))

        // Name
        OnboardingTextField("Name (optional)", state.name) { vm.setName(it) }
        Spacer(Modifier.height(14.dp))

        // Gender
        OnboardingLabel("Gender")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Gender.entries.forEach { g ->
                val selected = state.gender == g
                OutlinedButton(
                    onClick = { vm.setGender(g) },
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 0.5.dp,
                        color = if (selected) CyanAccent else BgOverlay
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (selected) CyanAccentBg else BgSurface
                    )
                ) {
                    Text(g.name.replaceFirstChar { it.uppercase() },
                        color = if (selected) CyanAccent else TextSecondary)
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        // Weight + Height
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                OnboardingTextField("Weight (kg)", state.weightKg) { vm.setWeight(it) }
            }
            Column(Modifier.weight(1f)) {
                OnboardingTextField("Height (cm)", state.heightCm) { vm.setHeight(it) }
            }
        }
        Spacer(Modifier.height(14.dp))

        // Activity level
        OnboardingLabel("Activity Level")
        ActivityLevel.entries.forEach { level ->
            val selected = state.activityLevel == level
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) CyanAccentBg else BgSurface)
                    .border(
                        if (selected) 1.5.dp else 0.5.dp,
                        if (selected) CyanAccent else BgOverlay,
                        RoundedCornerShape(10.dp)
                    )
                    .clickable { vm.setActivity(level) }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(level.displayName, color = if (selected) CyanAccent else TextPrimary,
                    modifier = Modifier.weight(1f))
                if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = CyanAccent,
                    modifier = Modifier.size(16.dp))
            }
        }

        Spacer(Modifier.height(28.dp))
        OnboardingCTA("Continue", onNext)
    }
}

// ── Step 2: Goals ────────────────────────────────────────────

@Composable
private fun GoalStep(
    state: OnboardingState,
    vm: OnboardingViewModel,
    onNext: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 24.dp, vertical = 48.dp)
    ) {
        OnboardingHeader("Your Goal", "What are you working towards?", onBack)
        Spacer(Modifier.height(28.dp))

        WeightGoal.entries.forEach { goal ->
            val selected = state.goal == goal
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) CyanAccentBg else BgSurface)
                    .border(
                        if (selected) 2.dp else 1.dp,
                        if (selected) CyanAccent else BgOverlay,
                        RoundedCornerShape(14.dp)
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
        OnboardingTextField("Goal weight (kg, optional)", state.goalWeightKg) { vm.setGoalWeight(it) }

        Spacer(Modifier.weight(1f))
        OnboardingCTA("Continue", onNext)
    }
}

// ── Step 3: API Key ──────────────────────────────────────────

@Composable
private fun ApiKeyStep(
    state: OnboardingState,
    vm: OnboardingViewModel,
    onComplete: () -> Unit,
    onSkip: () -> Unit,
    onBack: () -> Unit
) {
    var showKey by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 24.dp, vertical = 48.dp)
    ) {
        OnboardingHeader("AI Provider", "Add a Gemini key for free AI food analysis, or skip to use ChiefMunch Plus.", onBack)
        Spacer(Modifier.height(28.dp))

        // Gemini recommended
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

        OnboardingCTA("Start ChiefMunching", onComplete)
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onSkip, modifier = Modifier.fillMaxWidth()) {
            Text("Skip for now", color = TextMuted)
        }
    }
}

// ── Reusable onboarding components ──────────────────────────

@Composable
private fun OnboardingHeader(title: String, subtitle: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        IconButton(onClick = onBack, modifier = Modifier.offset(x = (-12).dp)) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = TextPrimary)
        }
        Column {
            Text(title, style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.ExtraBold, color = TextPrimary
            ))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
    }
}

@Composable
private fun OnboardingCTA(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(54.dp),
        shape = RoundedCornerShape(100.dp),
        colors = ButtonDefaults.buttonColors(containerColor = CyanAccent)
    ) {
        Text(text, fontWeight = FontWeight.Bold, color = BgBase,
            style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun OnboardingLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = TextSecondary,
        modifier = Modifier.padding(bottom = 6.dp))
}

@Composable
private fun OnboardingTextField(label: String, value: String, onValue: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label, color = TextMuted) },
        modifier = Modifier.fillMaxWidth(),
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
}

private val CyanAccentBg = CyanAccent.copy(alpha = 0.1f)
