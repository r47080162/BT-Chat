package com.btchat.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btchat.app.calling.ActiveCallState
import com.btchat.app.calling.CallPhase
import com.btchat.app.ui.components.AvatarBadge
import com.btchat.app.ui.components.GlassBackdrop
import com.btchat.app.ui.components.formatDuration
import com.btchat.app.ui.theme.BTColors

@Composable
fun CallScreen(
    callState: ActiveCallState,
    onAnswer: () -> Unit,
    onReject: () -> Unit,
    onEndCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit
) {
    GlassBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "BT CHAT VOICE CALL",
                    color = BTColors.CyanAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = callState.statusText,
                    color = BTColors.TextSecondary,
                    fontSize = 14.sp
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AvatarBadge(name = callState.peerName.ifBlank { "BT" }, size = 120.dp)
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = callState.peerName.ifBlank { callState.peerAddress },
                    color = BTColors.TextPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (callState.phase == CallPhase.ACTIVE) {
                    Text(
                        text = formatDuration(callState.durationSeconds),
                        color = BTColors.CyanAccent,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium
                    )
                } else {
                    Text(
                        text = callState.peerAddress,
                        color = BTColors.TextMuted,
                        fontSize = 12.sp
                    )
                }
            }

            if (callState.phase == CallPhase.INCOMING_RINGING) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    CallCircleButton(
                        icon = Icons.Filled.CallEnd,
                        background = BTColors.DangerRed,
                        label = "Decline",
                        onClick = onReject
                    )
                    CallCircleButton(
                        icon = Icons.Filled.Call,
                        background = BTColors.SuccessGreen,
                        label = "Answer",
                        iconTint = BTColors.DeepNavy,
                        onClick = onAnswer
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallCircleButton(
                        icon = if (callState.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                        background = if (callState.isMuted) BTColors.SkyBlue else BTColors.GlassSurfaceStrong,
                        label = if (callState.isMuted) "Unmute" else "Mute",
                        onClick = onToggleMute
                    )
                    CallCircleButton(
                        icon = Icons.Filled.CallEnd,
                        background = BTColors.DangerRed,
                        label = "End",
                        size = 72.dp,
                        onClick = onEndCall
                    )
                    CallCircleButton(
                        icon = if (callState.isSpeakerOn) Icons.Filled.VolumeUp else Icons.Outlined.VolumeUp,
                        background = if (callState.isSpeakerOn) BTColors.SkyBlue else BTColors.GlassSurfaceStrong,
                        label = "Speaker",
                        onClick = onToggleSpeaker
                    )
                }
            }
        }
    }
}

@Composable
private fun CallCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    background: Color,
    label: String,
    iconTint: Color = Color.White,
    size: androidx.compose.ui.unit.Dp = 64.dp,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(background),
            contentAlignment = Alignment.Center
        ) {
            IconButton(onClick = onClick, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = label, color = BTColors.TextSecondary, fontSize = 12.sp)
    }
}
