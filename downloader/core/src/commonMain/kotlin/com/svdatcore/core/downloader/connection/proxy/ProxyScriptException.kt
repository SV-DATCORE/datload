package com.svdatcore.core.downloader.connection.proxy

import java.io.IOException

/** The script which chooses the proxy can't be read, a direct connection would go against the choice of the user. */
class ProxyScriptException : IOException("Can't read the script of the proxy")
