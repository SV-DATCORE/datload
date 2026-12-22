package com.svdatcore.datload.updateapplier

/** The word that the scripts of the update understand. */
internal fun AfterUpdate.scriptOption() = when (this) {
    AfterUpdate.OpenWindow -> "window"
    AfterUpdate.StayInBackground -> "background"
    AfterUpdate.StayClosed -> "closed"
}
