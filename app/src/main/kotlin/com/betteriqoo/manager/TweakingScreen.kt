package com.betteriqoo.manager

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private fun mhz(freqKhz: Long): String = "${freqKhz / 1000} MHz"

@Composable
internal fun TweakingScreen(
    contentPadding: PaddingValues,
    scrollConnection: NestedScrollConnection,
    settings: AppSettings,
    rootReady: Boolean,
    probe: CpuProbe,
    probeLoaded: Boolean,
    probeLoading: Boolean,
    lastLabel: String,
    lastOutput: String,
    onSettingsChange: (AppSettings) -> Unit,
    onRefreshProbe: () -> Unit,
    onSetQboost: (Boolean, AppSettings) -> Unit,
    onSetMtk: (Boolean, AppSettings) -> Unit,
) {
    var draft by remember { mutableStateOf(settings) }
    LaunchedEffect(settings) { draft = settings }
    LaunchedEffect(rootReady) {
        if (rootReady && !probeLoaded && !probeLoading) {
            onRefreshProbe()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .nestedScroll(scrollConnection),
        contentPadding = screenPadding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SectionTitle("Qboost 调频") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                SwitchPreference(
                    checked = draft.qboostRunning,
                    onCheckedChange = { on ->
                        onSetQboost(on, draft.copy(qboostRunning = on))
                    },
                    title = "Qboost 频率窗口",
                    summary = when {
                        !rootReady -> "需要 KernelSU root 权限"
                        draft.qboostRunning ->
                            "运行中：Min ${draft.qboostMin}% / Max ${draft.qboostMax}%（后台每 1.5s 维持）"
                        else -> "按百分比限制每核 scaling_min/max_freq"
                    },
                    enabled = rootReady,
                )
                SliderPreference(
                    value = draft.qboostMin.toFloat(),
                    onValueChange = {
                        draft = draft.copy(qboostMin = it.roundToInt().coerceIn(0, draft.qboostMax))
                    },
                    onValueChangeFinished = {
                        if (draft.qboostRunning) onSetQboost(true, draft) else onSettingsChange(draft)
                    },
                    title = "最小频率百分比",
                    summary = "0–100%，按 cpuinfo_max_freq 计算",
                    valueText = "${draft.qboostMin}%",
                    valueRange = 0f..100f,
                    enabled = rootReady,
                )
                SliderPreference(
                    value = draft.qboostMax.toFloat(),
                    onValueChange = {
                        draft = draft.copy(qboostMax = it.roundToInt().coerceIn(draft.qboostMin, 100))
                    },
                    onValueChangeFinished = {
                        if (draft.qboostRunning) onSetQboost(true, draft) else onSettingsChange(draft)
                    },
                    title = "最大频率百分比",
                    summary = "100% 即锁定 cpuinfo_max_freq 硬件最高频",
                    valueText = "${draft.qboostMax}%",
                    valueRange = 0f..100f,
                    enabled = rootReady,
                )
            }
        }

        item { SectionTitle("MTK 调频") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                SwitchPreference(
                    checked = draft.mtkRunning,
                    onCheckedChange = { on ->
                        onSetMtk(on, draft.copy(mtkRunning = on))
                    },
                    title = "MTK CPU 频率窗口",
                    summary = when {
                        !rootReady -> "需要 KernelSU root 权限"
                        probeLoading -> "正在探测 CPU 簇…"
                        probe.clusters.isEmpty() -> "未探测到 cpufreq 频率表"
                        draft.mtkRunning -> "运行中：${probe.clusters.size} 簇 · 后台每 1.5s 维持"
                        else -> "按簇选择精确 min/max 频率（${probe.clusters.size} 簇）"
                    },
                    enabled = rootReady && probe.clusters.isNotEmpty(),
                )
                ArrowPreference(
                    title = "重新探测 CPU 簇",
                    summary = if (probeLoaded && probe.clusters.isNotEmpty()) {
                        "HW ${probe.hardware.ifEmpty { "?" }} · ${probe.clusters.size} 簇 · PPM=${
                            if (probe.hasPpm) "支持" else "无"
                        }"
                    } else {
                        "读取 /sys/devices/system/cpu/cpufreq/policy*"
                    },
                    onClick = onRefreshProbe,
                    enabled = rootReady && !probeLoading,
                )
            }
        }

        items(probe.clusters, key = { "cluster_${it.index}" }) { cluster ->
            val selection = CpuTuning.parseSelection(draft.mtkFreqSelection)
            val saved = selection[cluster.index]
            val minIndex = cluster.freqs.indexOf(
                CpuTuning.nearestFreq(cluster.freqs, saved?.first ?: cluster.minFreq),
            ).coerceIn(0, cluster.freqs.lastIndex)
            val maxIndex = cluster.freqs.indexOf(
                CpuTuning.nearestFreq(cluster.freqs, saved?.second ?: cluster.maxFreq),
            ).coerceIn(minIndex, cluster.freqs.lastIndex)
            Card(modifier = Modifier.fillMaxWidth()) {
                SliderPreference(
                    value = minIndex.toFloat(),
                    onValueChange = { raw ->
                        val idx = raw.roundToInt().coerceIn(0, cluster.freqs.lastIndex)
                        val newMax = cluster.freqs[maxOf(idx, maxIndex)]
                        val map = selection.toMutableMap()
                        map[cluster.index] = cluster.freqs[idx] to newMax
                        draft = draft.copy(mtkFreqSelection = CpuTuning.encodeSelection(map))
                    },
                    onValueChangeFinished = {
                        if (draft.mtkRunning) onSetMtk(true, draft) else onSettingsChange(draft)
                    },
                    title = "簇 ${cluster.index} 最小频率",
                    summary = "CPU ${cluster.cpus.ifEmpty { "?" }} · ${cluster.freqs.size} 档可选",
                    valueText = mhz(cluster.freqs[minIndex]),
                    valueRange = 0f..cluster.freqs.lastIndex.toFloat(),
                    steps = (cluster.freqs.size - 2).coerceAtLeast(0),
                    enabled = rootReady,
                )
                SliderPreference(
                    value = maxIndex.toFloat(),
                    onValueChange = { raw ->
                        val idx = raw.roundToInt().coerceIn(0, cluster.freqs.lastIndex)
                        val newMin = cluster.freqs[minOf(idx, minIndex)]
                        val map = selection.toMutableMap()
                        map[cluster.index] = newMin to cluster.freqs[idx]
                        draft = draft.copy(mtkFreqSelection = CpuTuning.encodeSelection(map))
                    },
                    onValueChangeFinished = {
                        if (draft.mtkRunning) onSetMtk(true, draft) else onSettingsChange(draft)
                    },
                    title = "簇 ${cluster.index} 最大频率",
                    summary = "CPU ${cluster.cpus.ifEmpty { "?" }} · 100% 即 cpuinfo_max_freq",
                    valueText = mhz(cluster.freqs[maxIndex]),
                    valueRange = 0f..cluster.freqs.lastIndex.toFloat(),
                    steps = (cluster.freqs.size - 2).coerceAtLeast(0),
                    enabled = rootReady,
                )
            }
        }

        if (probeLoaded && probe.clusters.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(16.dp),
                ) {
                    Text(
                        text = "未探测到可用的 cpufreq 频率表（HW=${probe.hardware.ifEmpty { "?" }}）。MTK 调频不可用。",
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }

        item { RecentOutputSection(lastLabel, lastOutput) }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(16.dp),
            ) {
                Text(
                    text = "Qboost：按 0–100% 百分比限制每核 scaling_min/max_freq，100% 为 cpuinfo_max_freq；后台每 1.5s 维持，关闭时还原。\n" +
                        "MTK 调频：按 CPU 簇选择精确频率（kHz 档位，显示为 MHz），写入 scaling_min/max_freq" +
                        "（设备存在 /proc/ppm/policy/hard_userlimit_* 时同步 PPM）；后台每 1.5s 维持，关闭时还原并释放 PPM。\n" +
                        "开启后注意功耗与发热；需要 KernelSU root 权限。",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}
