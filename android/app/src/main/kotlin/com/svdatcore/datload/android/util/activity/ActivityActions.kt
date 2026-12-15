package com.svdatcore.datload.android.util.activity

import android.content.Intent
import com.svdatcore.datload.shared.util.mvi.ContainsEffects

interface ActivityActions {
    fun startActivityAction(intent: Intent)
    fun finishActivityAction()
}
