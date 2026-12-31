package com.betteriqoo.manager

import kotlin.math.abs

internal data class CpuCluster(
    val index: Int,
    val path: String,
    val cpus: String,
    val freqs: List<Long>,
    val minFreq: Long,
    val maxFreq: Long,
)

internal data class CpuProbe(
    val hardware: String = "",
    val hasPpm: Boolean = false,
    val qboostRunning: Boolean = false,
    val mtkRunning: Boolean = false,
    val clusters: List<CpuCluster> = emptyList(),
)

internal data class MtkFreqTarget(
    val cluster: Int,
    val path: String,
    val minFreq: Long,
    val maxFreq: Long,
)

/**
 * CPU 调频工具（移植自 Kbattery 1.3.0 的 Qboost 与 MTK 调频逻辑，改为 KernelSU root 执行）。
 *
 * - Qboost：按百分比把每个 cpufreq 的 scaling_min/max_freq 限制在 cpuinfo_max_freq 的
 *   [min%, max%]，后台循环每 1.5s 维持一次，停用时还原。
 * - MTK：按 CPU 簇选择精确频率（kHz），写 scaling_min/max_freq；若设备存在
 *   /proc/ppm/policy/hard_userlimit_* 则同步 PPM，停用时还原并写 -1 释放 PPM。
 */
internal object CpuTuning {
    const val QBOOST_PID = "/data/local/tmp/betteriqoo_qboost.pid"
    const val MTK_PID = "/data/local/tmp/betteriqoo_mtkfreq.pid"

    fun probeCommand(): String = """
        for p in /sys/devices/system/cpu/cpufreq/policy*; do
          [ -d "${'$'}p" ] || continue
          i=${'$'}{p##*policy}
          c=${'$'}(cat "${'$'}p/related_cpus" 2>/dev/null)
          f=${'$'}(cat "${'$'}p/scaling_available_frequencies" 2>/dev/null)
          [ -n "${'$'}f" ] || f=${'$'}(cat "${'$'}p/scaling_boost_frequencies" 2>/dev/null)
          if [ -z "${'$'}f" ]; then
            mn0=${'$'}(cat "${'$'}p/cpuinfo_min_freq" 2>/dev/null)
            mx0=${'$'}(cat "${'$'}p/cpuinfo_max_freq" 2>/dev/null)
            f="${'$'}mn0 ${'$'}mx0"
          fi
          mn=${'$'}(cat "${'$'}p/cpuinfo_min_freq" 2>/dev/null)
          mx=${'$'}(cat "${'$'}p/cpuinfo_max_freq" 2>/dev/null)
          echo "C=${'$'}i|P=${'$'}p|Cpus=${'$'}c|F=${'$'}f|MN=${'$'}mn|MX=${'$'}mx"
        done
        if [ -e /proc/ppm/policy/hard_userlimit_max_cpu_freq ]; then echo "PPM=1"; else echo "PPM=0"; fi
        echo "HW=${'$'}(getprop ro.hardware)"
        echo "QBOOST=${'$'}([ -f $QBOOST_PID ] && kill -0 ${'$'}(cat $QBOOST_PID) 2>/dev/null && echo 1 || echo 0)"
        echo "MTKFREQ=${'$'}([ -f $MTK_PID ] && kill -0 ${'$'}(cat $MTK_PID) 2>/dev/null && echo 1 || echo 0)"
    """.trimIndent()

    fun parseProbe(output: String): CpuProbe {
        var hardware = ""
        var hasPpm = false
        var qboostRunning = false
        var mtkRunning = false
        val clusters = mutableListOf<CpuCluster>()
        for (raw in output.lineSequence()) {
            val line = raw.trim()
            when {
                line.startsWith("HW=") -> hardware = line.removePrefix("HW=").trim()
                line.startsWith("PPM=") -> hasPpm = line.removePrefix("PPM=").trim() == "1"
                line.startsWith("QBOOST=") -> qboostRunning = line.removePrefix("QBOOST=").trim() == "1"
                line.startsWith("MTKFREQ=") -> mtkRunning = line.removePrefix("MTKFREQ=").trim() == "1"
                line.startsWith("C=") -> {
                    val map = line.split('|').mapNotNull { part ->
                        val eq = part.indexOf('=')
                        if (eq <= 0) null else part.substring(0, eq) to part.substring(eq + 1)
                    }.toMap()
                    val index = map["C"]?.toIntOrNull() ?: continue
                    val path = map["P"].orEmpty()
                    if (path.isEmpty() || !path.matches(Regex("[A-Za-z0-9_./@-]+"))) continue
                    val rawFreqs = map["F"].orEmpty()
                        .split(Regex("\\s+"))
                        .mapNotNull { it.toLongOrNull() }
                        .filter { it > 0 }
                        .distinct()
                        .sorted()
                    if (rawFreqs.isEmpty()) continue
                    val minFreq = map["MN"]?.toLongOrNull()?.takeIf { it > 0 } ?: rawFreqs.first()
                    val maxFreq = map["MX"]?.toLongOrNull()?.takeIf { it > 0 } ?: rawFreqs.last()
                    val freqs = (rawFreqs + minFreq + maxFreq).filter { it > 0 }.distinct().sorted()
                    clusters += CpuCluster(
                        index = index,
                        path = path,
                        cpus = map["Cpus"].orEmpty().trim(),
                        freqs = freqs,
                        minFreq = minFreq,
                        maxFreq = maxFreq,
                    )
                }
            }
        }
        return CpuProbe(
            hardware = hardware,
            hasPpm = hasPpm,
            qboostRunning = qboostRunning,
            mtkRunning = mtkRunning,
            clusters = clusters.sortedBy { it.index },
        )
    }

    fun nearestFreq(freqs: List<Long>, target: Long): Long =
        freqs.minByOrNull { abs(it - target) } ?: target

    fun parseSelection(encoded: String): Map<Int, Pair<Long, Long>> {
        if (encoded.isBlank()) return emptyMap()
        val result = linkedMapOf<Int, Pair<Long, Long>>()
        for (part in encoded.split(';')) {
            val p = part.split(':')
            if (p.size != 3) continue
            val index = p[0].toIntOrNull() ?: continue
            val min = p[1].toLongOrNull() ?: continue
            val max = p[2].toLongOrNull() ?: continue
            if (min > 0 && max > 0) result[index] = min to max
        }
        return result
    }

    fun encodeSelection(selection: Map<Int, Pair<Long, Long>>): String =
        selection.entries.sortedBy { it.key }.joinToString(";") {
            "${it.key}:${it.value.first}:${it.value.second}"
        }

    fun qboostStartCommand(minPct: Int, maxPct: Int): String {
        val min = minPct.coerceIn(0, 100)
        val max = maxPct.coerceIn(min, 100)
        return """
            mkdir -p /data/local/tmp
            PIDF=$QBOOST_PID
            if [ -f ${'$'}PIDF ]; then kill ${'$'}(cat ${'$'}PIDF) 2>/dev/null; rm -f ${'$'}PIDF; fi
            nohup sh -c 'while true; do
              for cpu in /sys/devices/system/cpu/cpu[0-9]*/cpufreq; do
                hmax=${'$'}(cat ${'$'}cpu/cpuinfo_max_freq 2>/dev/null)
                [ -n "${'$'}hmax" ] && [ "${'$'}hmax" -gt 0 ] || continue
                [ -w "${'$'}cpu/scaling_min_freq" ] || continue
                cmin=${'$'}(cat ${'$'}cpu/cpuinfo_min_freq 2>/dev/null)
                [ -n "${'$'}cmin" ] || cmin=0
                echo ${'$'}cmin > ${'$'}cpu/scaling_min_freq 2>/dev/null
                echo ${'$'}(( hmax * $max / 100 )) > ${'$'}cpu/scaling_max_freq 2>/dev/null
                echo ${'$'}(( hmax * $min / 100 )) > ${'$'}cpu/scaling_min_freq 2>/dev/null
              done
              sleep 1.5
            done' </dev/null >/dev/null 2>&1 &
            echo ${'$'}! > ${'$'}PIDF
            sleep 0.8
            for p in /sys/devices/system/cpu/cpufreq/policy*; do
              echo "QBOOST ${'$'}{p##*policy}: min=${'$'}(cat ${'$'}p/scaling_min_freq 2>/dev/null) max=${'$'}(cat ${'$'}p/scaling_max_freq 2>/dev/null)"
            done
            echo OK
        """.trimIndent()
    }

    fun qboostStopCommand(): String = """
        PIDF=$QBOOST_PID
        if [ -f ${'$'}PIDF ]; then kill ${'$'}(cat ${'$'}PIDF) 2>/dev/null; rm -f ${'$'}PIDF; fi
        for cpu in /sys/devices/system/cpu/cpu[0-9]*/cpufreq; do
          hmax=${'$'}(cat ${'$'}cpu/cpuinfo_max_freq 2>/dev/null)
          [ -n "${'$'}hmax" ] && echo "${'$'}hmax" > ${'$'}cpu/scaling_max_freq 2>/dev/null
          echo 0 > ${'$'}cpu/scaling_min_freq 2>/dev/null
        done
        sleep 0.4
        for p in /sys/devices/system/cpu/cpufreq/policy*; do
          echo "QBOOST ${'$'}{p##*policy}: min=${'$'}(cat ${'$'}p/scaling_min_freq 2>/dev/null) max=${'$'}(cat ${'$'}p/scaling_max_freq 2>/dev/null)"
        done
        echo OK
    """.trimIndent()

    fun mtkStartCommand(targets: List<MtkFreqTarget>): String {
        val valid = targets.filter {
            it.path.matches(Regex("[A-Za-z0-9_./@-]+")) && it.minFreq > 0 && it.maxFreq >= it.minFreq
        }
        if (valid.isEmpty()) return "echo '[error] 没有可用的 CPU 簇'"
        val body = buildString {
            for (t in valid) {
                append("p=").append(t.path).append("; ")
                append("cmin=\$(cat \"\$p/cpuinfo_min_freq\" 2>/dev/null); [ -n \"\$cmin\" ] || cmin=0; ")
                append("echo \"\$cmin\" > \"\$p/scaling_min_freq\" 2>/dev/null; ")
                append("echo ").append(t.maxFreq).append(" > \"\$p/scaling_max_freq\" 2>/dev/null; ")
                append("echo ").append(t.minFreq).append(" > \"\$p/scaling_min_freq\" 2>/dev/null; ")
                append("if [ -e /proc/ppm/policy/hard_userlimit_max_cpu_freq ]; then echo \"")
                    .append(t.cluster).append(" ").append(t.maxFreq)
                    .append("\" > /proc/ppm/policy/hard_userlimit_max_cpu_freq 2>/dev/null; fi; ")
                append("if [ -e /proc/ppm/policy/hard_userlimit_min_cpu_freq ]; then echo \"")
                    .append(t.cluster).append(" ").append(t.minFreq)
                    .append("\" > /proc/ppm/policy/hard_userlimit_min_cpu_freq 2>/dev/null; fi; ")
                append("\n")
            }
        }
        return buildString {
            append("mkdir -p /data/local/tmp\n")
            append("PIDF=$MTK_PID\n")
            append("if [ -f \$PIDF ]; then kill \$(cat \$PIDF) 2>/dev/null; rm -f \$PIDF; fi\n")
            append("nohup sh -c 'while true; do\n")
            append(body)
            append("sleep 1.5\ndone' </dev/null >/dev/null 2>&1 &\n")
            append("echo \$! > \$PIDF\n")
            append("sleep 0.8\n")
            append("for p in /sys/devices/system/cpu/cpufreq/policy*; do\n")
            append("  echo \"MTKFREQ \${p##*policy}: min=\$(cat \$p/scaling_min_freq 2>/dev/null) max=\$(cat \$p/scaling_max_freq 2>/dev/null)\"\n")
            append("done\n")
            append("echo OK")
        }
    }

    fun mtkStopCommand(): String = """
        PIDF=$MTK_PID
        if [ -f ${'$'}PIDF ]; then kill ${'$'}(cat ${'$'}PIDF) 2>/dev/null; rm -f ${'$'}PIDF; fi
        for p in /sys/devices/system/cpu/cpufreq/policy*; do
          i=${'$'}{p##*policy}
          mn=${'$'}(cat ${'$'}p/cpuinfo_min_freq 2>/dev/null)
          mx=${'$'}(cat ${'$'}p/cpuinfo_max_freq 2>/dev/null)
          [ -n "${'$'}mx" ] && echo "${'$'}mx" > ${'$'}p/scaling_max_freq 2>/dev/null
          [ -n "${'$'}mn" ] && echo "${'$'}mn" > ${'$'}p/scaling_min_freq 2>/dev/null
          if [ -e /proc/ppm/policy/hard_userlimit_cpu_freq ]; then
            echo "${'$'}i -1" > /proc/ppm/policy/hard_userlimit_cpu_freq 2>/dev/null
          fi
        done
        sleep 0.4
        for p in /sys/devices/system/cpu/cpufreq/policy*; do
          echo "MTKFREQ ${'$'}{p##*policy}: min=${'$'}(cat ${'$'}p/scaling_min_freq 2>/dev/null) max=${'$'}(cat ${'$'}p/scaling_max_freq 2>/dev/null)"
        done
        echo OK
    """.trimIndent()
}
