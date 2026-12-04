package com.example.ui.screens

import android.net.Uri
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.components.VideoMetadataBanner
import com.example.ui.theme.LocalHighContrast
import com.example.video.VideoMetadataDetails
import com.example.video.VideoPlayerManager
import com.example.video.VideoToolSection

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoStudioScreen(
    videoPlayer: VideoPlayerManager,
    videoUri: Uri?,
    videoTitle: String,
    durationMs: Long,
    metadata: VideoMetadataDetails,
    modifier: Modifier = Modifier
) {
    val isHighContrast = LocalHighContrast.current
    var activeSection by remember { mutableStateOf(VideoToolSection.TIMELINE) }
    val aspect by videoPlayer.videoAspectRatio.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (isHighContrast) Color.Black else MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        VideoMetadataBanner(
            fileName = videoTitle,
            durationMs = durationMs,
            metadata = metadata
        )

        if (videoUri != null) {
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).apply {
                        holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                videoPlayer.attachSurface(holder)
                            }
                            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
                            override fun surfaceDestroyed(holder: SurfaceHolder) {
                                videoPlayer.detachSurface(holder)
                            }
                        })
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspect.coerceIn(0.6f, 2.2f))
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black)
            )
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            VideoToolSection.entries.forEach { sec ->
                FilterChip(
                    selected = activeSection == sec,
                    onClick = { activeSection = sec },
                    label = { Text(sec.title, fontWeight = FontWeight.Bold) }
                )
            }
        }
    }
}
