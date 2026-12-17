package com.svdatcore.core.downloader.utils

import java.io.File

interface ISparseFile {
    fun createSparseFile(file: File): Boolean
    fun canWeCreateSparseFile(file: File): Boolean
}

expect object SparseFile : ISparseFile
