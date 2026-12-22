package com.svdatcore.core.downloader.exception

import kotlinx.coroutines.CancellationException

/** What is received is not wanted anymore: the download is deleted, or it starts again from its beginning. */
class DownloadDiscardedException : CancellationException("the download is discarded")
