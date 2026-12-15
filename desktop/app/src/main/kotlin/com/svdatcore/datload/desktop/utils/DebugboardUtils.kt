package com.svdatcore.datload.desktop.utils
//
//import com.svdatcore.core.debugboard.core.plugin.watcher.RemoveWatch
//import kotlinx.coroutines.CoroutineScope
//import kotlinx.coroutines.job
//
//fun RemoveWatch.inScope(scope: CoroutineScope) {
//    val removeWatch = this
//    scope.coroutineContext.job.invokeOnCompletion {
//        removeWatch()
//    }
//}