package com.svdatcore.core.installer

enum class InstallerTargetFormat(
    val id: String,
) {
    Deb("deb"),
    Rpm("rpm"),
    Dmg("dmg"),
    Pkg("pkg"),
    Exe("exe"),
    Msi("msi"),
    Apk("apk");

    val fileExt: String
        get() {
            return ".$id"
        }
}
