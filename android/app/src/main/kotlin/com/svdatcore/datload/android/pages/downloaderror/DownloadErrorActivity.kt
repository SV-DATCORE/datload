package com.svdatcore.datload.android.pages.downloaderror

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.LaunchedEffect
import com.svdatcore.datload.android.util.activity.DatloadActivity
import com.svdatcore.datload.android.util.activity.HandleActivityEffects
import com.svdatcore.datload.android.util.activity.getSerializedExtra
import com.svdatcore.datload.android.util.activity.putSerializedExtra
import com.svdatcore.datload.shared.downloaderror.DownloadErrorComponent
import com.svdatcore.datload.shared.util.*
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import org.koin.core.component.inject
import kotlin.time.Duration.Companion.milliseconds

class DownloadErrorActivity : DatloadActivity() {
    private val json: Json by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val config = getComponentConfig(intent)
        if (config == null) {
            finish()
            return
        }
        val myRetainedComponent = myRetainedComponent {
            // TODO consider use a factory to create DownloadErrorComponent
            // we may create memory leaks if we accidentally pass Activity::this into the component lambdas
            val closeDownloadErrorDialog = {
                this@myRetainedComponent.finishActivityAction()
            }
            DownloadErrorComponent(
                ctx = it,
                config = config,
                onClose = closeDownloadErrorDialog,
            )
        }
        val downloadErrorComponent = myRetainedComponent.component
        setDatloadContent {
            myRetainedComponent.HandleActivityEffects()
            val dialogState = rememberResponsiveDialogState(false)
            dialogState.OnFullyDismissed {
                downloadErrorComponent.onClose()
            }
            LaunchedEffect(Unit) {
                // animate open after activity becomes fully open
                // is there a better way?
                delay(10.milliseconds)
                dialogState.show()
            }
            val onDismiss = { dialogState.hide() }
            ResponsiveDialog(
                dialogState,
                onDismiss
            ) {
                DownloadErrorDialog(downloadErrorComponent, onDismiss)
            }
        }
    }

    private fun getComponentConfig(intent: Intent): DownloadErrorComponent.DownloadErrorConfig? {
        return runCatching {
            with(json) {
                intent.getSerializedExtra<DownloadErrorComponent.DownloadErrorConfig>(COMPONENT_CONFIG_KEY)
            }
        }.onFailure {
            it.printStackTrace()
        }.getOrNull()
    }

    companion object {
        const val COMPONENT_CONFIG_KEY = "ComponentConfig"
        fun createIntent(
            context: Context,
            config: DownloadErrorComponent.DownloadErrorConfig,
            json: Json,
        ): Intent {
            val intent = Intent(
                context,
                DownloadErrorActivity::class.java,
            )
            with(json) {
                intent.putSerializedExtra(COMPONENT_CONFIG_KEY, config)
            }
            return intent
        }
    }
}
