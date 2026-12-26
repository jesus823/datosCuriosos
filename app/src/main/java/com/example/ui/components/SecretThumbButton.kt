package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Stealth dual-action Thumbs-Up button ("manita arriba").
 * - Quick tap: behaves as an innocent "Me gusta" toggle.
 * - Press & hold for 2 full seconds: no visible progress ring or indicator;
 *   silently unlocks [onSecretHoldCompleted] with a subtle haptic cue.
 */
@Composable
fun SecretThumbButton(
    liked: Boolean,
    likeCount: Int,
    onQuickTap: () -> Unit,
    onSecretHoldCompleted: () -> Unit,
    modifier: Modifier = Modifier,
    holdDurationMillis: Long = 2000L,
    tagName: String = "secret_thumb_button"
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val currentOnQuickTap by rememberUpdatedState(onQuickTap)
    val currentOnUnlock by rememberUpdatedState(onSecretHoldCompleted)

    val tapScale = remember { Animatable(1f) }
    val activeColor = MaterialTheme.colorScheme.primary
    val idleTint = MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .testTag(tagName)
            .semantics {
                contentDescription = if (liked) "Te gusta este dato curioso" else "Dar me gusta a este dato curioso"
            }
            .pointerInput(holdDurationMillis) {
                detectTapGestures(
                    onPress = {
                        var unlocked = false
                        var holdThresholdPassed = false
                        val tapThreshold = 300L.coerceAtMost(holdDurationMillis)
                        val holdJob = scope.launch {
                            delay(tapThreshold)
                            holdThresholdPassed = true
                            val remaining = (holdDurationMillis - tapThreshold).coerceAtLeast(100L)
                            delay(remaining)
                            unlocked = true
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentOnUnlock()
                        }

                        val released = tryAwaitRelease()
                        if (!unlocked) {
                            holdJob.cancel()
                            if (released && !holdThresholdPassed) {
                                currentOnQuickTap()
                                scope.launch {
                                    tapScale.animateTo(1.22f, spring(stiffness = 600f))
                                    tapScale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 400f))
                                }
                            }
                        }
                    }
                )
            }
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(34.dp)
        ) {
            Icon(
                imageVector = if (liked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
                contentDescription = null,
                tint = if (liked) activeColor else idleTint,
                modifier = Modifier
                    .size(20.dp)
                    .scale(tapScale.value)
            )
        }
        Text(
            text = likeCount.toString(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (liked) FontWeight.SemiBold else FontWeight.Medium,
            color = if (liked) activeColor else idleTint
        )
    }
}
