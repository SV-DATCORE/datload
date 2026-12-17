package com.svdatcore.datload.android.util.activity

import android.content.Intent

interface ActivityActions {
    fun startActivityAction(intent: Intent)
    fun finishActivityAction()
}
