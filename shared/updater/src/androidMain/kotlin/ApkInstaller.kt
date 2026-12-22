import com.svdatcore.datload.updateapplier.AfterUpdate
import com.svdatcore.datload.updateapplier.UpdateInstaller
import com.svdatcore.core.util.osfileutil.FileUtils
import java.io.File

class ApkInstaller(
    private val apkFile: File,
) : UpdateInstaller {
    // Android asks the user first, and decides what happens next
    override fun installUpdate(afterUpdate: AfterUpdate, canStopApp: () -> Boolean): Boolean {
        FileUtils.openFile(apkFile)
        return true
    }
}
