package com.kira.kiba.ui.icon

import androidx.compose.ui.graphics.vector.ImageVector
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.symbol.toImageVector

/**
 * miuix 图标兼容层（4.0.8 起 miuix 0.9.5-rc03）。
 *
 * rc03 把图标体系整体迁到 `miuix-icons-symbol`：官方只提供
 * `MiuixIcons.Symbol.Xxx: VariableSymbol`（可变字重图标源），旧的
 * `miuix-icons`（`icon.extended` 里的 `val MiuixIcons.Xxx: ImageVector`）在 rc03 起停更，
 * 且其实现引用 rc02 独有的 `MiuixIcons$Regular/$Light/...` 权重对象——继续用会在
 * R8 阶段报 Missing class。
 *
 * 这里用官方公开 API `VariableSymbol.toImageVector()`（默认 Regular 字重，与旧
 * `MiuixIcons.Xxx` 完全同源同字重）做一层薄映射，把 129 处 `MiuixIcons.Xxx`
 * 调用点原样保留。每个图标只实体化一次（lazy 缓存），不在 recomposition 里重建
 * ImageVector。
 *
 * 少数旧名在 symbol 集里改叫 `Xxx1`（如 Album→Album1），此处按同一造型的线稿版
 * 对齐；`KibaLogo` 是自有矢量，见 KibaLogoVector.kt。
 */

private val symAdd by lazy { MiuixIcons.Symbol.Add.toImageVector() }

/** `MiuixIcons.Add` 的 rc03 兼容形态（Add 字重 Regular）。 */
val MiuixIcons.Add: ImageVector get() = symAdd


private val symAlarm by lazy { MiuixIcons.Symbol.Alarm.toImageVector() }

/** `MiuixIcons.Alarm` 的 rc03 兼容形态（Alarm 字重 Regular）。 */
val MiuixIcons.Alarm: ImageVector get() = symAlarm

private val symAlbum by lazy { MiuixIcons.Symbol.Album1.toImageVector() }

/** `MiuixIcons.Album` 的 rc03 兼容形态（Album1 字重 Regular）。 */
val MiuixIcons.Album: ImageVector get() = symAlbum

private val symChevronBackward by lazy { MiuixIcons.Symbol.ChevronBackward.toImageVector() }

/** `MiuixIcons.ChevronBackward` 的 rc03 兼容形态（ChevronBackward 字重 Regular）。 */
val MiuixIcons.ChevronBackward: ImageVector get() = symChevronBackward

private val symChevronForward by lazy { MiuixIcons.Symbol.ChevronForward.toImageVector() }

/** `MiuixIcons.ChevronForward` 的 rc03 兼容形态（ChevronForward 字重 Regular）。 */
val MiuixIcons.ChevronForward: ImageVector get() = symChevronForward

private val symClear by lazy { MiuixIcons.Symbol.Clear.toImageVector() }

/** `MiuixIcons.Clear` 的 rc03 兼容形态（Clear 字重 Regular）。 */
val MiuixIcons.Clear: ImageVector get() = symClear

private val symClose by lazy { MiuixIcons.Symbol.Close1.toImageVector() }

/** `MiuixIcons.Close` 的 rc03 兼容形态（Close1 字重 Regular）。 */
val MiuixIcons.Close: ImageVector get() = symClose

private val symCloudFill by lazy { MiuixIcons.Symbol.CloudFill.toImageVector() }

/** `MiuixIcons.CloudFill` 的 rc03 兼容形态（CloudFill 字重 Regular）。 */
val MiuixIcons.CloudFill: ImageVector get() = symCloudFill

private val symContacts by lazy { MiuixIcons.Symbol.Contacts.toImageVector() }

/** `MiuixIcons.Contacts` 的 rc03 兼容形态（Contacts 字重 Regular）。 */
val MiuixIcons.Contacts: ImageVector get() = symContacts

private val symContactsBook by lazy { MiuixIcons.Symbol.ContactsBook.toImageVector() }

/** `MiuixIcons.ContactsBook` 的 rc03 兼容形态（ContactsBook 字重 Regular）。 */
val MiuixIcons.ContactsBook: ImageVector get() = symContactsBook

private val symContactsCircle by lazy { MiuixIcons.Symbol.ContactsCircle.toImageVector() }

/** `MiuixIcons.ContactsCircle` 的 rc03 兼容形态（ContactsCircle 字重 Regular）。 */
val MiuixIcons.ContactsCircle: ImageVector get() = symContactsCircle

private val symConvertFile by lazy { MiuixIcons.Symbol.ConvertFile.toImageVector() }

/** `MiuixIcons.ConvertFile` 的 rc03 兼容形态（ConvertFile 字重 Regular）。 */
val MiuixIcons.ConvertFile: ImageVector get() = symConvertFile

private val symCopy by lazy { MiuixIcons.Symbol.Copy.toImageVector() }

/** `MiuixIcons.Copy` 的 rc03 兼容形态（Copy 字重 Regular）。 */
val MiuixIcons.Copy: ImageVector get() = symCopy

private val symDelete by lazy { MiuixIcons.Symbol.Delete.toImageVector() }

/** `MiuixIcons.Delete` 的 rc03 兼容形态（Delete 字重 Regular）。 */
val MiuixIcons.Delete: ImageVector get() = symDelete

private val symDownload by lazy { MiuixIcons.Symbol.Download.toImageVector() }

/** `MiuixIcons.Download` 的 rc03 兼容形态（Download 字重 Regular）。 */
val MiuixIcons.Download: ImageVector get() = symDownload

private val symEdit by lazy { MiuixIcons.Symbol.Edit.toImageVector() }

/** `MiuixIcons.Edit` 的 rc03 兼容形态（Edit 字重 Regular）。 */
val MiuixIcons.Edit: ImageVector get() = symEdit

private val symFavorites by lazy { MiuixIcons.Symbol.Favorites.toImageVector() }

/** `MiuixIcons.Favorites` 的 rc03 兼容形态（Favorites 字重 Regular）。 */
val MiuixIcons.Favorites: ImageVector get() = symFavorites

private val symFilter by lazy { MiuixIcons.Symbol.Filter.toImageVector() }

/** `MiuixIcons.Filter` 的 rc03 兼容形态（Filter 字重 Regular）。 */
val MiuixIcons.Filter: ImageVector get() = symFilter

private val symGridView by lazy { MiuixIcons.Symbol.GridView.toImageVector() }

/** `MiuixIcons.GridView` 的 rc03 兼容形态（GridView 字重 Regular）。 */
val MiuixIcons.GridView: ImageVector get() = symGridView

private val symImage by lazy { MiuixIcons.Symbol.Image.toImageVector() }

/** `MiuixIcons.Image` 的 rc03 兼容形态（Image 字重 Regular）。 */
val MiuixIcons.Image: ImageVector get() = symImage

private val symInfo by lazy { MiuixIcons.Symbol.Info.toImageVector() }

/** `MiuixIcons.Info` 的 rc03 兼容形态（Info 字重 Regular）。 */
val MiuixIcons.Info: ImageVector get() = symInfo

private val symLayers by lazy { MiuixIcons.Symbol.Layers.toImageVector() }

/** `MiuixIcons.Layers` 的 rc03 兼容形态（Layers 字重 Regular）。 */
val MiuixIcons.Layers: ImageVector get() = symLayers

private val symLock by lazy { MiuixIcons.Symbol.Lock.toImageVector() }

/** `MiuixIcons.Lock` 的 rc03 兼容形态（Lock 字重 Regular）。 */
val MiuixIcons.Lock: ImageVector get() = symLock

private val symMapAlbum by lazy { MiuixIcons.Symbol.MapAlbum.toImageVector() }

/** `MiuixIcons.MapAlbum` 的 rc03 兼容形态（MapAlbum 字重 Regular）。 */
val MiuixIcons.MapAlbum: ImageVector get() = symMapAlbum


private val symMessages by lazy { MiuixIcons.Symbol.Messages.toImageVector() }

/** `MiuixIcons.Messages` 的 rc03 兼容形态（Messages 字重 Regular）。 */
val MiuixIcons.Messages: ImageVector get() = symMessages

private val symMusic by lazy { MiuixIcons.Symbol.Music1.toImageVector() }

/** `MiuixIcons.Music` 的 rc03 兼容形态（Music1 字重 Regular）。 */
val MiuixIcons.Music: ImageVector get() = symMusic

private val symNotes by lazy { MiuixIcons.Symbol.Notes.toImageVector() }

/** `MiuixIcons.Notes` 的 rc03 兼容形态（Notes 字重 Regular）。 */
val MiuixIcons.Notes: ImageVector get() = symNotes

private val symOk by lazy { MiuixIcons.Symbol.Ok.toImageVector() }

/** `MiuixIcons.Ok` 的 rc03 兼容形态（Ok 字重 Regular）。 */
val MiuixIcons.Ok: ImageVector get() = symOk

private val symPause by lazy { MiuixIcons.Symbol.Pause.toImageVector() }

/** `MiuixIcons.Pause` 的 rc03 兼容形态（Pause 字重 Regular）。 */
val MiuixIcons.Pause: ImageVector get() = symPause

private val symPhone by lazy { MiuixIcons.Symbol.Phone.toImageVector() }

/** `MiuixIcons.Phone` 的 rc03 兼容形态（Phone 字重 Regular）。 */
val MiuixIcons.Phone: ImageVector get() = symPhone

private val symPhotos by lazy { MiuixIcons.Symbol.Photos.toImageVector() }

/** `MiuixIcons.Photos` 的 rc03 兼容形态（Photos 字重 Regular）。 */
val MiuixIcons.Photos: ImageVector get() = symPhotos

private val symPlay by lazy { MiuixIcons.Symbol.Play.toImageVector() }

/** `MiuixIcons.Play` 的 rc03 兼容形态（Play 字重 Regular）。 */
val MiuixIcons.Play: ImageVector get() = symPlay

private val symPlaylist by lazy { MiuixIcons.Symbol.Playlist.toImageVector() }

/** `MiuixIcons.Playlist` 的 rc03 兼容形态（Playlist 字重 Regular）。 */
val MiuixIcons.Playlist: ImageVector get() = symPlaylist

private val symRedo by lazy { MiuixIcons.Symbol.Redo.toImageVector() }

/** `MiuixIcons.Redo` 的 rc03 兼容形态（Redo 字重 Regular）。 */
val MiuixIcons.Redo: ImageVector get() = symRedo

private val symRefresh by lazy { MiuixIcons.Symbol.Refresh.toImageVector() }

/** `MiuixIcons.Refresh` 的 rc03 兼容形态（Refresh 字重 Regular）。 */
val MiuixIcons.Refresh: ImageVector get() = symRefresh

private val symRemove by lazy { MiuixIcons.Symbol.Remove1.toImageVector() }

/** `MiuixIcons.Remove` 的 rc03 兼容形态（Remove1 字重 Regular）。 */
val MiuixIcons.Remove: ImageVector get() = symRemove

private val symScan by lazy { MiuixIcons.Symbol.Scan.toImageVector() }

/** `MiuixIcons.Scan` 的 rc03 兼容形态（Scan 字重 Regular）。 */
val MiuixIcons.Scan: ImageVector get() = symScan

private val symSearch by lazy { MiuixIcons.Symbol.Search.toImageVector() }

/** `MiuixIcons.Search` 的 rc03 兼容形态（Search 字重 Regular）。 */
val MiuixIcons.Search: ImageVector get() = symSearch

private val symSettings by lazy { MiuixIcons.Symbol.Settings.toImageVector() }

/** `MiuixIcons.Settings` 的 rc03 兼容形态（Settings 字重 Regular）。 */
val MiuixIcons.Settings: ImageVector get() = symSettings

private val symShare by lazy { MiuixIcons.Symbol.Share.toImageVector() }

/** `MiuixIcons.Share` 的 rc03 兼容形态（Share 字重 Regular）。 */
val MiuixIcons.Share: ImageVector get() = symShare

private val symSort by lazy { MiuixIcons.Symbol.Sort1.toImageVector() }

/** `MiuixIcons.Sort` 的 rc03 兼容形态（Sort1 字重 Regular）。 */
val MiuixIcons.Sort: ImageVector get() = symSort


private val symTheme by lazy { MiuixIcons.Symbol.Theme.toImageVector() }

/** `MiuixIcons.Theme` 的 rc03 兼容形态（Theme 字重 Regular）。 */
val MiuixIcons.Theme: ImageVector get() = symTheme

private val symTopDownloads by lazy { MiuixIcons.Symbol.TopDownloads.toImageVector() }

/** `MiuixIcons.TopDownloads` 的 rc03 兼容形态（TopDownloads 字重 Regular）。 */
val MiuixIcons.TopDownloads: ImageVector get() = symTopDownloads

private val symTune by lazy { MiuixIcons.Symbol.Tune.toImageVector() }

/** `MiuixIcons.Tune` 的 rc03 兼容形态（Tune 字重 Regular）。 */
val MiuixIcons.Tune: ImageVector get() = symTune

private val symUnlock by lazy { MiuixIcons.Symbol.Unlock.toImageVector() }

/** `MiuixIcons.Unlock` 的 rc03 兼容形态（Unlock 字重 Regular）。 */
val MiuixIcons.Unlock: ImageVector get() = symUnlock


private val symUpdate by lazy { MiuixIcons.Symbol.Update.toImageVector() }

/** `MiuixIcons.Update` 的 rc03 兼容形态（Update 字重 Regular）。 */
val MiuixIcons.Update: ImageVector get() = symUpdate


private val symMore by lazy { MiuixIcons.Symbol.More.toImageVector() }

/** `MiuixIcons.More` 的 rc03 兼容形态（More 字重 Regular）；顶栏「更多操作」菜单入口。 */
val MiuixIcons.More: ImageVector get() = symMore
