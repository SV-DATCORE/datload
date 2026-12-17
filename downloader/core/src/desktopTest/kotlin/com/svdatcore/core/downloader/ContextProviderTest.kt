package com.svdatcore.core.downloader

import com.svdatcore.core.downloader.downloaditem.EmptyContext
import com.svdatcore.core.downloader.downloaditem.contexts.ResumedBy
import com.svdatcore.core.downloader.downloaditem.contexts.User
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

class ContextProviderTest : FunSpec({
    test("downloads which start together keep their context") {
        val lost = AtomicInteger()
        // the problem only shows while the table grows, which is a matter of chance
        repeat(50) {
            val contexts = ContextProvider()
            withContext(Dispatchers.Default) {
                repeat(8) { worker ->
                    launch {
                        for (id in worker * 500L until (worker + 1) * 500L) {
                            contexts.updateContext(id) { it + ResumedBy(User) }
                            if (contexts.getContext(id)[ResumedBy]?.by != User) lost.incrementAndGet()
                        }
                    }
                }
            }
        }
        lost.get() shouldBe 0
    }

    test("a removed download has no context anymore") {
        val contexts = ContextProvider()
        contexts.updateContext(1) { it + ResumedBy(User) }
        contexts.removeContext(1)
        contexts.getContext(1) shouldBe EmptyContext
    }
})
