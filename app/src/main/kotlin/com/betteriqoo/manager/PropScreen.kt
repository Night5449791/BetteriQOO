package com.betteriqoo.manager

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal data class PropEntry(
    val key: String,
    val value: String,
    val description: String,
)

/** Quotes a value for a POSIX shell single-quoted string. */
internal fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

internal fun parseProps(text: String): List<PropEntry> {
    val result = ArrayList<PropEntry>(4096)
    val native = RustCore.parseProps(text)
    if (native != null) {
        var index = 0
        while (index + 1 < native.size) {
            val key = native[index]
            result += PropEntry(key, native[index + 1], describeProp(key))
            index += 2
        }
    } else {
        val regex = Regex("^\\[([^\\]]+)\\]: \\[(.*)\\]$")
        text.lineSequence().forEach { line ->
            val match = regex.matchEntire(line) ?: return@forEach
            val key = match.groupValues[1]
            result += PropEntry(key, match.groupValues[2], describeProp(key))
        }
    }
    return result.sortedBy { it.key.lowercase() }
}

internal fun readProps(rootReady: Boolean): List<PropEntry> =
    parseProps(execAuto("getprop", rootReady))

@Composable
internal fun PropScreen(
    contentPadding: PaddingValues,
    scrollConnection: NestedScrollConnection,
    props: List<PropEntry>,
    loaded: Boolean,
    loading: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    applyingKey: String?,
    onRefresh: () -> Unit,
    onSetProp: (String, String) -> Unit,
) {
    val filtered = remember(props, query) {
        val q = query.trim()
        if (q.isEmpty()) {
            props
        } else {
            props.filter {
                it.key.contains(q, ignoreCase = true) ||
                    it.value.contains(q, ignoreCase = true) ||
                    it.description.contains(q, ignoreCase = true)
            }
        }
    }
    val drafts = remember { mutableStateMapOf<String, String>() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .nestedScroll(scrollConnection),
        contentPadding = screenPadding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "__search") {
            TextField(
                value = query,
                onValueChange = onQueryChange,
                label = "搜索属性 / 值 / 说明",
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item(key = "__summary") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = when {
                        !loaded && loading -> "正在读取系统属性…"
                        !loaded -> "尚未读取系统属性"
                        query.isNotBlank() -> "匹配 ${filtered.size} / ${props.size} 项"
                        else -> "共 ${props.size} 项属性"
                    },
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                if (!loading) {
                    TextButton(
                        text = if (loaded) "刷新" else "读取",
                        onClick = onRefresh,
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                    )
                }
            }
        }
        if (!loaded) {
            item(key = "__empty") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(16.dp),
                ) {
                    Text(
                        text = if (loading) {
                            "正在读取 getprop…"
                        } else {
                            "点击刷新读取全部系统属性。值 1/0 使用开关修改，其余值在文本框中编辑后点击应用。"
                        },
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        } else if (filtered.isEmpty()) {
            item(key = "__nomatch") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(16.dp),
                ) {
                    Text(
                        text = "没有匹配「${query.trim()}」的属性。",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        } else {
            items(filtered, key = { it.key }) { prop ->
                PropItemRow(
                    prop = prop,
                    draft = drafts[prop.key],
                    applying = applyingKey == prop.key,
                    busy = applyingKey != null,
                    onDraftChange = { drafts[prop.key] = it },
                    onApply = { value -> onSetProp(prop.key, value) },
                    onToggle = { checked -> onSetProp(prop.key, if (checked) "1" else "0") },
                    onDraftApplied = { drafts.remove(prop.key) },
                )
            }
            item(key = "__bottom") {
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun PropItemRow(
    prop: PropEntry,
    draft: String?,
    applying: Boolean,
    busy: Boolean,
    onDraftChange: (String) -> Unit,
    onApply: (String) -> Unit,
    onToggle: (Boolean) -> Unit,
    onDraftApplied: () -> Unit,
) {
    if (prop.value == "1" || prop.value == "0") {
        Card(modifier = Modifier.fillMaxWidth()) {
            SwitchPreference(
                checked = prop.value == "1",
                onCheckedChange = onToggle,
                title = prop.key,
                summary = prop.description,
                enabled = !busy,
            )
        }
    } else {
        LaunchedEffect(prop.value) {
            if (draft == prop.value) onDraftApplied()
        }
        val current = draft ?: prop.value
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(14.dp),
        ) {
            Text(
                text = prop.key,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurfaceContainer,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = prop.description,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextField(
                    value = current,
                    onValueChange = onDraftChange,
                    label = "属性值",
                    singleLine = true,
                    enabled = !applying,
                    modifier = Modifier.weight(1f),
                    textStyle = MiuixTheme.textStyles.body2.copy(fontFamily = FontFamily.Monospace),
                )
                TextButton(
                    text = if (applying) "写入中" else "应用",
                    onClick = { onApply(current) },
                    enabled = !busy && current != prop.value,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    }
}
