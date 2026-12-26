package com.flerty.filmer

import android.app.UiAutomation
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.concurrent.thread

@RunWith(AndroidJUnit4::class)
class Film {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val self = instrumentation.context
    private val ua: UiAutomation = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
    private val pkg = "com.flerty.wikiflerty.studio"
    private val out = "/data/local/tmp/wf"
    private val appDir = "/sdcard/Android/data/$pkg/files/wf"
    private val local = File(instrumentation.targetContext.filesDir, "wf").apply { mkdirs() }

    @Volatile
    private var recording = false
    private val starts = JSONArray()
    private var parts = 0

    private fun sh(cmd: String): String {
        val pfd = ua.executeShellCommand(cmd)
        return ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().use { it.readText() }
    }

    private fun log(text: String) {
        Log.i("WFStudio", text)
        File(local, "film.log").appendText(text + "\n")
    }

    private fun put(name: String, file: File) {
        if (!file.exists()) return
        if (Build.VERSION.SDK_INT >= 31) {
            val fds = ua.executeShellCommandRw("tee $out/$name")
            ParcelFileDescriptor.AutoCloseOutputStream(fds[1]).use { o -> file.inputStream().use { it.copyTo(o) } }
            ParcelFileDescriptor.AutoCloseInputStream(fds[0]).use { it.readBytes() }
        } else {
            val ext = File(instrumentation.targetContext.getExternalFilesDir(null), "wf").apply { mkdirs() }
            file.copyTo(File(ext, name), overwrite = true)
            sh("cp ${ext.absolutePath}/$name $out/$name")
        }
    }

    @Test
    fun film() {
        val scene = InstrumentationRegistry.getArguments().getString("scene") ?: "overview"
        log("scene=$scene pkg=$pkg sdk=${Build.VERSION.SDK_INT} model=${Build.MODEL}")

        sh("rm -rf $out")
        sh("mkdir -p $out")
        sh("input keyevent KEYCODE_WAKEUP")
        sh("wm dismiss-keyguard")
        sh("svc power stayon true")
        sh("settings put system screen_off_timeout 1800000")
        sh("settings put global window_animation_scale 1")
        sh("settings put global transition_animation_scale 1")
        sh("settings put global animator_duration_scale 1")
        sh("cmd statusbar collapse")
        sh("settings put system show_touches " + if (scene.startsWith("promo")) "0" else "1")
        if (Build.VERSION.SDK_INT >= 33) sh("pm grant $pkg android.permission.POST_NOTIFICATIONS")
        demo()

        val service = "$pkg/com.flerty.wikiflerty.studio.StudioDriver"
        val current = sh("settings get secure enabled_accessibility_services").trim().takeUnless { it == "null" }.orEmpty()
        val list = (current.split(':').filter { it.isNotBlank() } + service).distinct().joinToString(":")
        sh("settings put secure enabled_accessibility_services $list")
        sh("settings put secure accessibility_enabled 1")
        log("accessibility: " + sh("settings get secure enabled_accessibility_services").trim())

        if (scene.endsWith("aot")) log("compile: " + sh("cmd package compile -m speed -f $pkg").trim())

        if (scene.startsWith("lab")) {
            lab(scene)
            return
        }

        val recordStart = SystemClock.uptimeMillis()
        startRecording(recordStart)
        SystemClock.sleep(600)
        log(sh("am start -W -n $pkg/com.flerty.wikiflerty.studio.StudioActivity --es film $scene").trim())

        val deadline = SystemClock.uptimeMillis() + 22 * 60_000
        var done = ""
        while (SystemClock.uptimeMillis() < deadline) {
            done = sh("cat $appDir/done").trim().takeUnless { it.contains("No such file") }.orEmpty()
            if (done.isNotEmpty()) break
            val shot = sh("cat $appDir/shot").trim().takeUnless { it.contains("No such file") }.orEmpty()
            if (shot.isNotEmpty()) {
                sh("mkdir -p $out/shots")
                sh("screencap -p $out/shots/$shot.png")
                sh("rm $appDir/shot")
            }
            when (sh("cat $appDir/net").trim()) {
                "off" -> {
                    sh("cmd connectivity airplane-mode enable")
                    sh("svc wifi disable")
                    sh("svc data disable")
                    sh("rm $appDir/net")
                    log("net off")
                }
                "on" -> {
                    net()
                    sh("rm $appDir/net")
                    log("net on")
                }
            }
            SystemClock.sleep(300)
        }
        net()
        SystemClock.sleep(1500)
        stopRecording()

        log("done=$done")
        if (scene.startsWith("perf")) cold()
        log(sh("cat $appDir/app.log"))
        val raw = sh("cat $appDir/marks.json")
        if (raw.trim().startsWith("{")) {
            val marks = JSONObject(raw)
            val rel = JSONArray()
            for (i in 0 until starts.length()) rel.put(starts.getLong(i) - recordStart)
            marks.put("offset", marks.optLong("startedAt") - recordStart)
            marks.put("starts", rel)
            marks.put("parts", parts)
            File(local, "marks.json").writeText(marks.toString(1))
        }
        sh("cp $appDir/screen.txt $out/")
        sh("cp $appDir/app.log $out/")
        sh("cp $appDir/heap.hprof $out/")
        put("marks.json", File(local, "marks.json"))
        log(sh("ls -la $out"))
        put("film.log", File(local, "film.log"))
        if (scene == "look26") runCatching { lab("labseek") }

        assertTrue("Съёмка не закончилась", done.isNotEmpty())
        assertTrue("Сценарий: $done", done == "ok")
    }

    private fun lab(scene: String) {
        val all = "epub,fb2,fb2zip,txt,html,mht,md,docx,odt,rtf,mobi,azw3,cbz,cbr,pdf"
        val jobs = when (scene) {
            "labread" -> listOf("--es mode read --es fmt $all --ei from 2 --ei to 5 --ei minutes 20")
            "labseek" -> listOf("--es mode seek --ei count 48 --ei minutes 6")
            "labread2" -> listOf("--es mode read --es fmt $all --ei from 5 --ei to 8 --ei minutes 20")
"labmix" -> listOf("turns --ei count 10000", "chapters --ei count 1000", "settings --ei count 1000", "search --ei count 1000", "marks --ei count 1000", "hide --ei count 500", "switch --ei count 200").map { "--es mode stress --es what $it --ei minutes 7" }
            "labearly" -> listOf("early --ei count 120", "chapters --ei count 1000", "hide --ei count 500", "switch --ei count 300").map { "--es mode stress --es what $it --ei minutes 6" }
            "labswitch" -> listOf("switch --ei count 1000 --ei minutes 14", "opens --ei count 500 --ei minutes 7").map { "--es mode stress --es what $it" }
            "labopens" -> listOf("--es mode stress --es what opens --ei count 1700 --ei minutes 20")
            else -> listOf(
                "--es mode stress --es what chapters --ei count 200 --ei minutes 4",
                "--es mode stress --es what chapters --ei count 60 --ei pace 700 --ei minutes 3",
                "--es mode stress --es what turns --ei count 1500 --ei minutes 4",
                "--es mode stress --es what opens --ei count 150 --ei minutes 6",
                "--es mode stress --es what settings --ei count 200 --ei minutes 3",
            )
        }
        val lab = "/sdcard/Android/data/$pkg/files/lab/lab.txt"
        sh("rm $lab")
        sh("am start -W -n $pkg/com.flerty.wikiflerty.ui.MainActivity")
        SystemClock.sleep(8000)
        val end = SystemClock.uptimeMillis() + 23 * 60_000
        jobs.forEachIndexed { i, a ->
            sh("am start -n $pkg/com.flerty.wikiflerty.studio.LabActivity $a")
            while (SystemClock.uptimeMillis() < end) {
                SystemClock.sleep(2500)
                if (sh("grep -c LABDONE $lab").trim().toIntOrNull() ?: 0 > i) break
                if (sh("pidof $pkg").isBlank()) { log("LABDIED in $a"); break }
            }
        }
        sh("cp $lab $out/lab.txt")
        sh("cat $lab").lines().filter { l -> !l.startsWith("BEGIN") }.forEach { log(it.take(900)) }
        put("film.log", File(local, "film.log"))
    }

    private fun cold() {
        val main = "$pkg/com.flerty.wikiflerty.ui.MainActivity"
        fun round(name: String) {
            val times = ArrayList<Int>()
            repeat(7) {
                sh("am force-stop $pkg")
                SystemClock.sleep(2500)
                val r = sh("am start -W -n $main")
                Regex("TotalTime: (\\d+)").find(r)?.groupValues?.get(1)?.toIntOrNull()?.let { times += it }
                SystemClock.sleep(3500)
            }
            log("COLD $name ${times.joinToString(",")} median=${times.sorted().getOrNull(times.size / 2)}")
        }
        log("COLD state " + sh("dumpsys package dexopt").lines().dropWhile { !it.contains("[$pkg]") }.take(4).joinToString(" ") { it.trim() })
        round("asis")
        sh("cmd package compile -m verify -f $pkg")
        round("verify")
        sh("cmd package compile -m speed-profile -f $pkg")
        round("profile")
        SystemClock.sleep(6000)
        log("MEMSHELF " + sh("dumpsys meminfo $pkg").lines().filter { l -> listOf("Java Heap:", "Native Heap:", "Graphics:", "TOTAL PSS:", "Code:", "Views:", "Activities:", "WebViews:").any { l.contains(it) } }.joinToString(" | ") { it.trim().replace(Regex("\\s+"), " ") })
        val before = sh("dumpsys cpuinfo")
        sh("dumpsys gfxinfo $pkg reset")
        val a = ticks()
        SystemClock.sleep(20_000)
        val b = ticks()
        log("IDLESHELF ticks=${b - a} per 20s")
        sh("input keyevent KEYCODE_HOME")
        SystemClock.sleep(8_000)
        val c = ticks()
        SystemClock.sleep(30_000)
        log("BACKGROUND ticks=${ticks() - c} per 30s")
        if (before.isEmpty()) log("-")
    }

    private fun ticks(): Long {
        val pid = sh("pidof $pkg").trim().split(' ').firstOrNull().orEmpty()
        if (pid.isEmpty()) return -1
        val f = sh("cat /proc/$pid/stat").substringAfterLast(") ").split(' ')
        return (f.getOrNull(11)?.toLongOrNull() ?: 0) + (f.getOrNull(12)?.toLongOrNull() ?: 0)
    }

    private fun net() {
        sh("cmd connectivity airplane-mode disable")
        sh("svc wifi enable")
        sh("svc data enable")
    }

    private fun demo() {
        sh("settings put global sysui_demo_allowed 1")
        val base = "am broadcast -a com.android.systemui.demo -e command"
        sh("$base enter")
        sh("$base clock -e hhmm 0941")
        sh("$base battery -e level 100 -e plugged false")
        sh("$base network -e wifi show -e level 4 -e fully true")
        sh("$base network -e mobile show -e datatype none -e level 4")
        sh("$base notifications -e visible false")
    }

    private fun startRecording(recordStart: Long) {
        recording = true
        thread(name = "screenrecord") {
            while (recording) {
                parts++
                val name = "$out/part%02d.mp4".format(parts)
                starts.put(SystemClock.uptimeMillis())
                log("record $name at ${SystemClock.uptimeMillis() - recordStart}")
                sh("screenrecord --bit-rate 20000000 --time-limit 175 $name")
            }
        }
    }

    private fun stopRecording() {
        recording = false
        sh("pkill -INT screenrecord")
        SystemClock.sleep(2500)
    }
}
