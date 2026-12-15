package com.svdatcore.datload.android.pages.add

import android.content.Intent
import com.svdatcore.datload.android.pages.add.multiple.AddMultiDownloadActivity
import com.svdatcore.datload.android.pages.add.single.AddSingleDownloadActivity
import com.svdatcore.datload.android.pages.onboarding.permissions.PermissionManager
import com.svdatcore.datload.android.ui.MainActivity
import com.svdatcore.datload.android.util.activity.DatloadActivity
import com.svdatcore.datload.shared.pages.adddownload.AddDownloadConfig
import com.svdatcore.datload.shared.pages.adddownload.AddDownloadCredentialsInUiProps
import com.svdatcore.datload.shared.pages.adddownload.ImportOptions
import com.svdatcore.datload.shared.util.AddDownloadIntegrationRequestInUi
import com.svdatcore.datload.shared.util.extractors.linkextractor.AddDownloadDeepLink
import com.svdatcore.datload.shared.util.extractors.linkextractor.DefaultDownloadCredentialsExtractor
import com.svdatcore.datload.shared.util.toAddDownloadIntegrationRequestInUi
import kotlinx.serialization.json.Json
import org.koin.core.component.inject
import kotlin.collections.map

class AddDownloadActivity : DatloadActivity() {
    val json: Json by inject()
    val permissionManager: PermissionManager by inject()

    override fun handleIntent(intent: Intent) {
        if (!permissionManager.isReady()) {
            // user not opened the app at least once. we must redirect it to the permission page first
            val intent = Intent(this, MainActivity::class.java)
            startActivity(intent)
            finish()
            return
        }
        val addDownloadRequest =
            // try deeplink
            getDownloadCredentialsFromDeeplink(intent)
            // default
                ?: getDownloadCredentialsFromIntent(intent)
        val intent = createIntentForAddDownloads(addDownloadRequest)
        intent?.let {
            startActivity(it)
        }
        finish()
    }

    fun createIntentForAddDownloads(
        addDownloadRequest: AddDownloadIntegrationRequestInUi,
    ): Intent? {
        val credentials = addDownloadRequest.addDownloadCredentials
            .takeIf { it.isNotEmpty() } ?: return null
        val importOptions = addDownloadRequest.options
        return if (credentials.size == 1) {
            AddSingleDownloadActivity.createIntent(
                this,
                AddDownloadConfig.SingleAddConfig(
                    newDownload = credentials.first(),
                    importOptions = importOptions,
                ),
                json = json,
            )
        } else {
            AddMultiDownloadActivity.createIntent(
                this,
                AddDownloadConfig.MultipleAddConfig(
                    newDownloads = credentials,
                    importOptions = importOptions,
                ),
                json = json,
            )
        }
    }

    private fun getDownloadCredentialsFromIntent(intent: Intent): AddDownloadIntegrationRequestInUi {
        val links = when (intent.action) {
            Intent.ACTION_SEND -> {
                intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            }

            // action view etc...
            else -> {
                intent.data?.toString().orEmpty()
            }
        }
        return AddDownloadIntegrationRequestInUi(
            DefaultDownloadCredentialsExtractor
                .extract(links)
                .distinctBy { it.link }
                .map {
                    AddDownloadCredentialsInUiProps(it)
                },
            options = ImportOptions()
        )
    }

    private fun getDownloadCredentialsFromDeeplink(
        intent: Intent
    ): AddDownloadIntegrationRequestInUi? {
        val maybeDeepLink = intent.data?.toString().orEmpty()
        return AddDownloadDeepLink.extractRequest(
            json = json,
            maybeDeepLink,
        )?.toAddDownloadIntegrationRequestInUi()
    }
}
