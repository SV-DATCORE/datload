package com.svdatcore.core.util.desktop.poweraction

interface PowerAction {
    fun initiate(config: PowerActionConfig): Boolean
}
