package com.svdatcore.datload.shared.util.ui.icon

import com.svdatcore.datload.resources.icons.DatloadIcons
import com.svdatcore.datload.resources.icons.*
import com.svdatcore.datload.shared.util.ui.BaseMyColors
import com.svdatcore.core.util.compose.IconSource

object MyIcons : BaseMyColors() {
    override val appIcon = DatloadIcons.AppIcon.asIconSource("appIcon", false)

    override val settings = DatloadIcons.Settings.asIconSource("settings")
    override val flag = DatloadIcons.Flag.asIconSource("flag")
    override val fast = DatloadIcons.Fast.asIconSource("fast")
    override val flashlight = fast
    override val search = DatloadIcons.Search.asIconSource("search")
    override val info = DatloadIcons.Info.asIconSource("info")
    override val check = DatloadIcons.Check.asIconSource("check")
    override val link = DatloadIcons.AddLink.asIconSource("link")
    override val download = DatloadIcons.DownSpeed.asIconSource("download")
    override val permission = DatloadIcons.Permission.asIconSource("permission")

    override val windowMinimize = DatloadIcons.WindowMinimize.asIconSource("windowMinimize")
    override val windowFloating = DatloadIcons.WindowFloating.asIconSource("windowFloating")
    override val windowMaximize = DatloadIcons.WindowMaximize.asIconSource("windowMaximize")
    override val windowClose = DatloadIcons.WindowClose.asIconSource("windowClose")

    override val exit = DatloadIcons.Exit.asIconSource("exit")
    override val edit = DatloadIcons.Edit.asIconSource("edit")
    override val undo = DatloadIcons.Undo.asIconSource("undo")

    override val openSource = DatloadIcons.OpenSource.asIconSource("openSource")
    override val telegram = DatloadIcons.Telegram.asIconSource("telegram", false)
    override val speaker = DatloadIcons.Speaker.asIconSource("speaker")
    override val group = DatloadIcons.Group.asIconSource("group")

    override val browserMozillaFirefox = DatloadIcons.BrowserMozillaFirefox.asIconSource("browserMozillaFirefox", false)
    override val browserGoogleChrome = DatloadIcons.BrowserGoogleChrome.asIconSource("browserGoogleChrome", false)
    override val browserMicrosoftEdge = DatloadIcons.BrowserMicrosoftEdge.asIconSource("browserMicrosoftEdge", false)
    override val browserOpera = DatloadIcons.BrowserOpera.asIconSource("browserOpera", false)

    override val next = DatloadIcons.Next.asIconSource("next")
    override val back = DatloadIcons.Back.asIconSource("back")
    override val up = DatloadIcons.Up.asIconSource("up")
    override val down = DatloadIcons.Down.asIconSource("down")

    override val activeCount = DatloadIcons.List.asIconSource("activeCount")
    override val speed = DatloadIcons.DownSpeed.asIconSource("speed")

    override val resume = DatloadIcons.Resume.asIconSource("resume")
    override val pause = DatloadIcons.Pause.asIconSource("pause")
    override val stop = DatloadIcons.Stop.asIconSource("stop")

    override val queue = DatloadIcons.Queue.asIconSource("queue")
    override val queueStart = DatloadIcons.QueueStart.asIconSource("queueStart")
    override val queueStop = DatloadIcons.QueueStop.asIconSource("queueStop")

    override val remove = DatloadIcons.Delete.asIconSource("remove")
    override val clear = DatloadIcons.Clear.asIconSource("clear")
    override val add = DatloadIcons.Plus.asIconSource("add")
    override val minus = DatloadIcons.Minus.asIconSource("minus")
    override val paste = DatloadIcons.Clipboard.asIconSource("paste")

    override val copy = DatloadIcons.Copy.asIconSource("copy")
    override val refresh = DatloadIcons.Refresh.asIconSource("refresh")
    override val editFolder = DatloadIcons.Folder.asIconSource("editFolder")

    override val share = DatloadIcons.Share.asIconSource("share")
    override val file = DatloadIcons.File.asIconSource("file")
    override val folder = DatloadIcons.Folder.asIconSource("folder")
    override val folderFinished = DatloadIcons.FolderFinished.asIconSource("folderFinished")
    override val folderUnfinished = DatloadIcons.FolderUnfinished.asIconSource("folderUnfinished")

    override val fileOpen = file
    override val folderOpen = folder
    override val pictureFile = DatloadIcons.FilePicture.asIconSource("pictureFile")
    override val musicFile = DatloadIcons.FileMusic.asIconSource("musicFile")
    override val zipFile = DatloadIcons.FileZip.asIconSource("zipFile")
    override val videoFile = DatloadIcons.FileVideo.asIconSource("videoFile")
    override val applicationFile = DatloadIcons.FileApplication.asIconSource("applicationFile")
    override val documentFile = DatloadIcons.FileDocument.asIconSource("documentFile")
    override val otherFile = DatloadIcons.FileUnknown.asIconSource("otherFile")

    override val lock = DatloadIcons.Lock.asIconSource("lock")
    override val question = DatloadIcons.QuestionMark.asIconSource("question")

    override val grip = DatloadIcons.Grip.asIconSource("grip")
    override val sortUp = DatloadIcons.Sort123.asIconSource("sortUp")
    override val sortDown = DatloadIcons.Sort321.asIconSource("sortDown")
    override val verticalDirection = DatloadIcons.VerticalDirection.asIconSource("verticalDirection")

    override val browserIntegration = DatloadIcons.Earth.asIconSource("browserIntegration")
    override val appearance = DatloadIcons.Colors.asIconSource("appearance")
    override val downloadEngine = DatloadIcons.DownSpeed.asIconSource("downloadEngine")
    override val network = DatloadIcons.Network.asIconSource("network")
    override val language = DatloadIcons.Language.asIconSource("language")

    override val externalLink = DatloadIcons.ExternalLink.asIconSource("externalLink")
    override val earth = DatloadIcons.Earth.asIconSource("earth")
    override val hearth = DatloadIcons.Hearth.asIconSource("hearth")
    override val dragAndDrop = DatloadIcons.DragAndDrop.asIconSource("dragAndDrop")


    override val selectAll = DatloadIcons.SelectAll.asIconSource("selectAll")
    override val selectInside = DatloadIcons.SelectInside.asIconSource("selectInside")
    override val selectInvert = DatloadIcons.SelectInvert.asIconSource("selectInvert")

    override val menu = DatloadIcons.Menu.asIconSource("menu")

    override val close: IconSource = DatloadIcons.Clear.asIconSource("close")

    override val data: IconSource = DatloadIcons.Data.asIconSource("data")
    override val alphabet: IconSource = DatloadIcons.Alphabet.asIconSource("alphabet")
    override val clock: IconSource = DatloadIcons.Clock.asIconSource("clock")
    override val qrCode = applicationFile
}
