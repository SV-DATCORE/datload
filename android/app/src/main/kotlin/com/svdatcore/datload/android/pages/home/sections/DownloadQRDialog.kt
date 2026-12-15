package com.svdatcore.datload.android.pages.home.sections

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.svdatcore.datload.android.ui.SheetHeader
import com.svdatcore.datload.android.ui.SheetTitle
import com.svdatcore.datload.android.ui.SheetUI
import com.svdatcore.datload.resources.Res
import com.svdatcore.datload.shared.pages.home.CopyDownloadAsQRCode
import com.svdatcore.datload.shared.ui.widget.IconActionButton
import com.svdatcore.datload.shared.ui.widget.PrimaryMainActionButton
import com.svdatcore.datload.shared.ui.widget.TransparentIconActionButton
import com.svdatcore.datload.shared.util.ClipboardUtil
import com.svdatcore.datload.shared.util.OnFullyDismissed
import com.svdatcore.datload.shared.util.ResponsiveDialog
import com.svdatcore.datload.shared.util.div
import com.svdatcore.datload.shared.util.qrcode.QRCodeCreator
import com.svdatcore.datload.shared.util.qrcode.QRCodePlayer
import com.svdatcore.datload.shared.util.qrcode.QRCodeRenderController
import com.svdatcore.datload.shared.util.rememberResponsiveDialogState
import com.svdatcore.datload.shared.util.ui.icon.MyIcons
import com.svdatcore.datload.shared.util.ui.myColors
import com.svdatcore.datload.shared.util.ui.theme.myShapes
import com.svdatcore.datload.shared.util.ui.theme.mySpacings
import io.github.alexzhirkevich.qrose.options.QrBrush
import io.github.alexzhirkevich.qrose.options.QrColors
import io.github.alexzhirkevich.qrose.options.solid
import io.github.alexzhirkevich.qrose.rememberQrCodePainter
import com.svdatcore.core.util.compose.asStringSource
import com.svdatcore.core.util.compose.resources.myStringResource

@Composable
fun DownloadQRDialog(
    data: CopyDownloadAsQRCode,
    onClose: () -> Unit,
) {
    val state = rememberResponsiveDialogState(false)
    LaunchedEffect(Unit) {
        state.show()
    }
    state.OnFullyDismissed(onClose)
    val closeDialog = state::hide
    ResponsiveDialog(
        rememberResponsiveDialogState(true),
        onDismiss = closeDialog
    ) {
        SheetUI(
            header = {
                SheetHeader(
                    headerTitle = {
                        SheetTitle(
                            data.title.rememberString()
                        )
                    },
                    headerActions = {
                        TransparentIconActionButton(
                            MyIcons.close,
                            contentDescription = Res.string.close.asStringSource(),
                            onClick = closeDialog,
                        )
                    }
                )
            },
            content = {
                DownloadQRPage(data)
            }
        )
    }
}

@Composable
private fun DownloadQRPage(
    state: CopyDownloadAsQRCode,
) {
    val data = remember(state.qrCode) {
        QRCodeCreator.createQRCode(state.qrCode)
    }
    val qrCodeController = remember(data) {
        QRCodeRenderController(data.asList())
    }
    val scope = rememberCoroutineScope()
    val qrCodePlayer = remember(qrCodeController, scope) {
        QRCodePlayer(qrCodeController, scope)
    }
    val isPlaying = qrCodePlayer.isPlaying
    DisposableEffect(qrCodePlayer) {
        qrCodePlayer.play()
        onDispose {
            qrCodePlayer.close()
        }
    }
    val currentItem = qrCodeController.currentIndex
    val totalItems = qrCodeController.total
    val painter = rememberQrCodePainter(
        data = qrCodeController.currentQRCode,
        colors = QrColors(
            dark = QrBrush.solid(Color.Black),
            light = QrBrush.solid(Color.White),
        ),
    )
    Column {
        Column(
            Modifier
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 16.dp)
        ) {
            Image(
                painter = painter,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentWidth()
                    .aspectRatio(1f)
                    .weight(1f, fill = false)
                    .clip(myShapes.defaultRounded)
                    .background(Color.White)
                    .padding(12.dp)
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 16.dp)
        ) {
            if (!qrCodeController.isSingle()) {
                val shape = CircleShape
                RenderParts(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(mySpacings.thumbSize / 2)
                        .clip(shape)
                        .border(Dp.Hairline, myColors.onSurface / 0.15f, shape)
                        .background(myColors.background, shape),
                    total = totalItems,
                    current = currentItem,
                    onItemSelected = { selectedIndex ->
                        qrCodeController.selectCurrentIndex(selectedIndex)
                    },
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            // player controls
            if (!qrCodeController.isSingle()) {
                Row(
                    Modifier.align(Alignment.CenterHorizontally),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconActionButton(
                        contentDescription = Res.string.back.asStringSource(),
                        icon = MyIcons.back,
                        onClick = {
                            qrCodeController.previous()
                        }
                    )
                    IconActionButton(
                        contentDescription = Res.string.pause.asStringSource(),
                        icon = if (isPlaying) {
                            MyIcons.pause
                        } else {
                            MyIcons.resume
                        },
                        onClick = {
                            qrCodePlayer.togglePlayback()
                        }
                    )
                    IconActionButton(
                        contentDescription = Res.string.next.asStringSource(),
                        icon = MyIcons.next,
                        onClick = {
                            qrCodeController.next()
                        }
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            PrimaryMainActionButton(
                text = myStringResource(Res.string.copy),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    ClipboardUtil.copy(data.getFull())
                }
            )
        }
    }
}

@Composable
private fun RenderParts(
    total: Int,
    current: Int,
    modifier: Modifier = Modifier,
    onItemSelected: (Int) -> Unit,
    selectedColor: Color = myColors.primary,
) {
    Row(modifier) {
        repeat(total) {
            key(it) {
                Box(
                    Modifier
                        .clickable {
                            onItemSelected(it)
                        }
                        .fillMaxHeight()
                        .weight(1f)
                        .background(
                            if (it == current) {
                                selectedColor
                            } else {
                                Color.Transparent
                            }
                        )
                )
            }
        }
    }
}
