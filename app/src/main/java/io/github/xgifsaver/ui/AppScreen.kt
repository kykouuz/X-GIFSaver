package io.github.xgifsaver.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.xgifsaver.BuildConfig
import io.github.xgifsaver.encode.GifskiEncoder
import io.github.xgifsaver.lookup.XGif
import io.github.xgifsaver.save.GifStore
import io.github.xgifsaver.save.HistoryEntry
import io.github.xgifsaver.save.JobState
import io.github.xgifsaver.save.SaveJob
import java.text.DateFormat
import java.util.Date

private enum class Tab(val label: String) { Save("保存"), History("历史"), Settings("设置") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScreen(vm: MainViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(
        topBar = { TopAppBar(title = { Text("X GIF 保存器") }) },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEachIndexed { i, t ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = {}, label = { Text(t.label) })
                }
            }
        },
    ) { padding ->
        val modifier = Modifier.padding(padding).fillMaxSize()
        when (Tab.entries[tab]) {
            Tab.Save -> SaveTab(vm, modifier)
            Tab.History -> HistoryTab(vm, modifier)
            Tab.Settings -> SettingsTab(vm, modifier)
        }
    }
}

@Composable
private fun SaveTab(vm: MainViewModel, modifier: Modifier) {
    val input by vm.input.collectAsState()
    val lookup by vm.lookup.collectAsState()
    val jobs by vm.jobs.collectAsState()
    val release by vm.release.collectAsState()
    val history by vm.history.entries.collectAsState()
    val context = LocalContext.current

    LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        release?.let { r ->
            item {
                Card(Modifier.fillMaxWidth().clickable { context.openUrl(r.url) }) {
                    Text("发现新版本 ${r.version}，点击前往 GitHub 下载", Modifier.padding(16.dp))
                }
            }
        }
        if (!GifskiEncoder.isAvailable) item {
            Card(Modifier.fillMaxWidth()) {
                Text("此安装包缺少 gifski 原生库，无法转码。请按 native/README.md 构建。", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
            }
        }
        item {
            OutlinedTextField(
                value = input,
                onValueChange = vm::setInput,
                label = { Text("推文链接") },
                placeholder = { Text("复制 X 链接后回到本应用会自动识别") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = { vm.submit() }, enabled = lookup != LookupState.Loading) { Text("解析") }
        }
        when (val s = lookup) {
            LookupState.Idle -> Unit
            LookupState.Loading -> item { CircularProgressIndicator() }
            is LookupState.Error -> item { Text(s.message, color = MaterialTheme.colorScheme.error) }
            is LookupState.Found -> {
                val saved = history.map { it.postId to it.index }.toSet()
                gifGroup("本推文的 GIF", s.post.gifs, s.selected, saved, vm::toggle)
                gifGroup("引用推文中的 GIF", s.post.quotedGifs, s.selected, saved, vm::toggle)
                item {
                    Button(onClick = vm::saveSelected, enabled = s.selected.isNotEmpty()) {
                        Text("保存所选（${s.selected.size}）")
                    }
                }
            }
        }
        if (jobs.isNotEmpty()) {
            item {
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("任务", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = vm::clearFinishedJobs) { Text("清除已结束") }
                }
            }
            items(jobs, key = { it.id }) { JobRow(it, onCancel = { vm.cancelJob(it.id) }) }
        }
    }
}

private fun LazyListScope.gifGroup(
    title: String,
    gifs: List<XGif>,
    selected: Set<XGif>,
    saved: Set<Pair<String, Int>>,
    toggle: (XGif) -> Unit,
) {
    if (gifs.isEmpty()) return
    item { Text(title, style = MaterialTheme.typography.titleMedium) }
    items(gifs, key = { "${it.postId}_${it.index}" }) { gif ->
        Card(Modifier.fillMaxWidth().clickable { toggle(gif) }) {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = gif in selected, onCheckedChange = { toggle(gif) })
                Thumbnail(gif.thumbnailUrl, Modifier.width(96.dp).aspectRatio(if (gif.height > 0) gif.width.toFloat() / gif.height else 1f))
                Column(Modifier.padding(start = 12.dp)) {
                    Text("@${gif.author} · 第 ${gif.index} 个", fontWeight = FontWeight.Medium)
                    if (gif.width > 0) Text("${gif.width} × ${gif.height}", style = MaterialTheme.typography.bodySmall)
                    if (gif.postId to gif.index in saved) Text("已保存过", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun JobRow(job: SaveJob, onCancel: () -> Unit) {
    val context = LocalContext.current
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(GifStore.fileName(job.gif), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            when (val s = job.state) {
                JobState.Queued, is JobState.Running -> TextButton(onClick = onCancel) { Text("取消") }
                is JobState.Done -> TextButton(onClick = { context.openGif(s.uri) }) { Text("打开") }
                else -> Unit
            }
        }
        when (val s = job.state) {
            JobState.Queued -> Text("排队中", style = MaterialTheme.typography.bodySmall)
            is JobState.Running -> LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
            is JobState.Done -> Text("已保存到 Pictures/${GifStore.FOLDER}", style = MaterialTheme.typography.bodySmall)
            is JobState.Failed -> Text("失败：${s.message}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            JobState.Cancelled -> Text("已取消", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun HistoryTab(vm: MainViewModel, modifier: Modifier) {
    val entries by vm.history.entries.collectAsState()
    val context = LocalContext.current
    var pendingRemove by remember { mutableStateOf<HistoryEntry?>(null) }
    if (entries.isEmpty()) {
        Text("还没有保存过 GIF", modifier.padding(16.dp))
        return
    }
    LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(entries, key = { "${it.postId}_${it.index}" }) { e ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("@${e.author} · ${e.postId} · 第 ${e.index} 个", fontWeight = FontWeight.Medium)
                    Text(DateFormat.getDateTimeInstance().format(Date(e.savedAtMillis)), style = MaterialTheme.typography.bodySmall)
                    Row {
                        TextButton(onClick = { context.openGif(e.uri) }) { Text("打开文件") }
                        TextButton(onClick = { context.openUrl("https://x.com/${e.author}/status/${e.postId}") }) { Text("原推文") }
                        TextButton(onClick = { pendingRemove = e }) { Text("移除记录") }
                    }
                }
            }
        }
    }
    pendingRemove?.let { e ->
        AlertDialog(
            onDismissRequest = { pendingRemove = null },
            title = { Text("移除这条记录？") },
            text = { Text("只删除历史记录，相册里的 GIF 文件不受影响。") },
            confirmButton = { TextButton(onClick = { vm.history.remove(e); pendingRemove = null }) { Text("移除") } },
            dismissButton = { TextButton(onClick = { pendingRemove = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun SettingsTab(vm: MainViewModel, modifier: Modifier) {
    val fx by vm.settings.fxTwitterFallback.collectAsState()
    val update by vm.settings.updateCheck.collectAsState()
    LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { SettingSwitch("失败时使用 FxTwitter 备用接口", "X 官方嵌入接口失败时，推文 ID 会发送给第三方服务 api.fxtwitter.com。", fx, vm.settings::setFxTwitterFallback) }
        item { SettingSwitch("启动时检查更新", "向 api.github.com 查询最新发布版本。", update, vm.settings::setUpdateCheck) }
        item {
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))
            Text("关于", style = MaterialTheme.typography.titleMedium)
            Text(
                """
                版本 ${BuildConfig.VERSION_NAME}，AGPL-3.0 开源。

                X 会把上传的 GIF 转成 MP4，原始 GIF 已不存在。本应用把这个 MP4 逐帧还原为 .gif：保持原分辨率，不缩放；按原始时间戳安排帧时长；用 gifski 以最高质量编码。GIF 每帧最多 256 色，所以无法做到完全无损。

                数据去向：推文 ID 会发给 cdn.syndication.twimg.com（X），失败时可能发给 api.fxtwitter.com（可在上方关闭）；GIF 视频从 video.twimg.com 下载。所有转码都在本机完成，不收集任何统计或崩溃数据。

                仅支持公开推文。媒体版权归原作者所有，请尊重其权利。
                """.trimIndent(),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun SettingSwitch(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.size(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

private fun android.content.Context.openUrl(url: String) = startSafely(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

private fun android.content.Context.openGif(uri: String) =
    startSafely(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(uri), "image/gif").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))

private fun android.content.Context.startSafely(intent: Intent) {
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this, "没有可以打开它的应用", Toast.LENGTH_SHORT).show()
    }
}
