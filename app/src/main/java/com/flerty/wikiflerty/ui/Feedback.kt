package com.flerty.wikiflerty.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.staticCompositionLocalOf
import com.flerty.wikiflerty.R
import com.flerty.wikiflerty.reader.ReaderSettings
import kotlinx.coroutines.flow.StateFlow

enum class FeedbackSound { Tap, Toggle, Open, Close, Star, Success, Freeze, Thaw, Tick, Pick, Place, Check, Uncheck, Pop, Trash, Page, Reveal, Copy, YearSwipe, YearRise, YearCount, YearFinale, Back, Nav, Segment, On, Off, Sheet, Confirm, Play, Pause, Bookmark, Search, Add, Deny, Edit, Ai, Expand, Collapse, Share, Photo, Voice, Timer, Note, Go, More, Marker, Download, Dice, Undo, Color, SkipBack, SkipNext, Hold, Sync, Read, SignIn, SignUp, SignOut, Wipe, Plan, Pay, Grow, Send, Incoming, React, Report, Mention, Rules, FxGoal, FxYear, FxStreak, FxMedal, FxClub, FxSeries, FxDeck, FxNote, FxCloud, FxSpace, FxFamily, FxRate, FxWord, FxCard, FxShelf }

class Feedback(context: Context, private val settings: StateFlow<ReaderSettings>) {
    private class Shot(val volume: Float, val rate: Float, val at: Long)

    private val appContext = context.applicationContext
    private val loader = java.util.concurrent.Executors.newSingleThreadExecutor { job ->
        Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            job.run()
        }, "sounds").apply { isDaemon = true }
    }
    private val samples = java.util.concurrent.ConcurrentHashMap<Int, Int>()
    private val ready = java.util.concurrent.ConcurrentHashMap<Int, Boolean>()
    private val waiting = java.util.concurrent.ConcurrentHashMap<Int, Shot>()
    private val pool: SoundPool by lazy {
        SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
            .apply {
                setOnLoadCompleteListener { p, id, status ->
                    if (status != 0) return@setOnLoadCompleteListener
                    ready[id] = true
                    waiting.remove(id)?.let { shot -> if (android.os.SystemClock.uptimeMillis() - shot.at < 500) p.play(id, shot.volume, shot.volume, 1, 0, shot.rate) }
                }
            }
    }

    init {
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (settings.value.sounds) common.forEach { sound -> ids[sound]?.let(::prepare); variants[sound]?.forEach(::prepare) }
        }, 1200)
    }

    private fun prepare(res: Int) {
        if (!samples.containsKey(res)) loader.execute { sample(res) }
    }

    private fun sample(res: Int): Int = samples[res] ?: pool.load(appContext, res, 1).also { samples[res] = it }

    private fun shoot(res: Int, volume: Float, rate: Float) {
        val known = samples[res]
        if (known != null && ready.containsKey(known)) {
            pool.play(known, volume, volume, 1, 0, rate)
            return
        }
        val shot = Shot(volume, rate, android.os.SystemClock.uptimeMillis())
        loader.execute {
            val id = sample(res)
            waiting[id] = shot
            if (ready.containsKey(id)) waiting.remove(id)?.let { pool.play(id, it.volume, it.volume, 1, 0, it.rate) }
        }
    }

    private val common get() = listOf(
        FeedbackSound.Nav, FeedbackSound.Tap, FeedbackSound.Open, FeedbackSound.Close, FeedbackSound.Sheet, FeedbackSound.Back, FeedbackSound.Toggle,
        FeedbackSound.On, FeedbackSound.Off, FeedbackSound.Segment, FeedbackSound.Check, FeedbackSound.Uncheck, FeedbackSound.Pop, FeedbackSound.Tick, FeedbackSound.Page,
        FeedbackSound.Expand, FeedbackSound.Collapse,
    )

    private val variants: Map<FeedbackSound, List<Int>> = mapOf(
        FeedbackSound.Tap to listOf(R.raw.ui_tap_1, R.raw.ui_tap_2),
        FeedbackSound.Nav to listOf(R.raw.ui_nav_1, R.raw.ui_nav_2),
    )
    private val lastVariant = HashMap<FeedbackSound, Int>()

    private val ids = mapOf(
        FeedbackSound.Edit to R.raw.ui_edit,
        FeedbackSound.Ai to R.raw.ui_ai,
        FeedbackSound.Expand to R.raw.ui_expand,
        FeedbackSound.Collapse to R.raw.ui_collapse,
        FeedbackSound.Share to R.raw.ui_share,
        FeedbackSound.Photo to R.raw.ui_photo,
        FeedbackSound.Voice to R.raw.ui_voice,
        FeedbackSound.Timer to R.raw.ui_timer,
        FeedbackSound.Note to R.raw.ui_note,
        FeedbackSound.Go to R.raw.ui_go,
        FeedbackSound.More to R.raw.ui_more,
        FeedbackSound.Marker to R.raw.ui_marker,
        FeedbackSound.Download to R.raw.ui_download,
        FeedbackSound.Dice to R.raw.ui_dice,
        FeedbackSound.Undo to R.raw.ui_undo,
        FeedbackSound.Color to R.raw.ui_color,
        FeedbackSound.SkipBack to R.raw.ui_skip_back,
        FeedbackSound.SkipNext to R.raw.ui_skip_next,
        FeedbackSound.Hold to R.raw.ui_hold,
        FeedbackSound.Sync to R.raw.ui_sync,
        FeedbackSound.Read to R.raw.ui_read,
        FeedbackSound.SignIn to R.raw.ui_sign_in,
        FeedbackSound.SignUp to R.raw.ui_sign_up,
        FeedbackSound.SignOut to R.raw.ui_sign_out,
        FeedbackSound.Wipe to R.raw.ui_wipe,
        FeedbackSound.Plan to R.raw.ui_plan,
        FeedbackSound.Pay to R.raw.ui_pay,
        FeedbackSound.Grow to R.raw.ui_grow,
        FeedbackSound.FxGoal to R.raw.fx_goal,
        FeedbackSound.FxYear to R.raw.fx_year,
        FeedbackSound.FxStreak to R.raw.fx_streak,
        FeedbackSound.FxMedal to R.raw.fx_medal,
        FeedbackSound.FxClub to R.raw.fx_club,
        FeedbackSound.FxSeries to R.raw.fx_series,
        FeedbackSound.FxDeck to R.raw.fx_deck,
        FeedbackSound.FxNote to R.raw.fx_note,
        FeedbackSound.FxCloud to R.raw.fx_cloud,
        FeedbackSound.FxSpace to R.raw.fx_space,
        FeedbackSound.FxFamily to R.raw.fx_family,
        FeedbackSound.FxRate to R.raw.fx_rate,
        FeedbackSound.FxWord to R.raw.fx_word,
        FeedbackSound.FxCard to R.raw.fx_card,
        FeedbackSound.FxShelf to R.raw.fx_shelf,
        FeedbackSound.Send to R.raw.ui_send,
        FeedbackSound.Incoming to R.raw.ui_incoming,
        FeedbackSound.React to R.raw.ui_react,
        FeedbackSound.Report to R.raw.ui_report,
        FeedbackSound.Mention to R.raw.ui_mention,
        FeedbackSound.Rules to R.raw.ui_rules,
        FeedbackSound.Back to R.raw.ui_back,
        FeedbackSound.Nav to R.raw.ui_nav,
        FeedbackSound.Segment to R.raw.ui_segment,
        FeedbackSound.On to R.raw.ui_on,
        FeedbackSound.Off to R.raw.ui_off,
        FeedbackSound.Sheet to R.raw.ui_sheet,
        FeedbackSound.Confirm to R.raw.ui_confirm,
        FeedbackSound.Play to R.raw.ui_play,
        FeedbackSound.Pause to R.raw.ui_pause,
        FeedbackSound.Bookmark to R.raw.ui_bookmark,
        FeedbackSound.Search to R.raw.ui_search,
        FeedbackSound.Add to R.raw.ui_add,
        FeedbackSound.Deny to R.raw.ui_deny,
        FeedbackSound.Tap to R.raw.ui_tap,
        FeedbackSound.Toggle to R.raw.ui_toggle,
        FeedbackSound.Open to R.raw.ui_open,
        FeedbackSound.Close to R.raw.ui_close,
        FeedbackSound.Star to R.raw.ui_star,
        FeedbackSound.Success to R.raw.ui_success,
        FeedbackSound.Freeze to R.raw.ui_freeze,
        FeedbackSound.Thaw to R.raw.ui_thaw,
        FeedbackSound.Tick to R.raw.ui_tick,
        FeedbackSound.Pick to R.raw.ui_pick,
        FeedbackSound.Place to R.raw.ui_place,
        FeedbackSound.Check to R.raw.ui_check,
        FeedbackSound.Uncheck to R.raw.ui_uncheck,
        FeedbackSound.Pop to R.raw.ui_pop,
        FeedbackSound.Trash to R.raw.ui_trash,
        FeedbackSound.Page to R.raw.ui_page,
        FeedbackSound.Reveal to R.raw.ui_reveal,
        FeedbackSound.Copy to R.raw.ui_copy,
        FeedbackSound.YearSwipe to R.raw.year_swipe,
        FeedbackSound.YearRise to R.raw.year_rise,
        FeedbackSound.YearCount to R.raw.year_count,
        FeedbackSound.YearFinale to R.raw.year_finale,
    )

    private val propRes: Map<Decor, List<Pair<Int, Int>>> = mapOf(
        Decor.Library to listOf(R.raw.prop_library_0_pick to R.raw.prop_library_0_place, R.raw.prop_library_1_pick to R.raw.prop_library_1_place, R.raw.prop_library_2_pick to R.raw.prop_library_2_place, R.raw.prop_library_3_pick to R.raw.prop_library_3_place, R.raw.prop_library_4_pick to R.raw.prop_library_4_place, R.raw.prop_library_5_pick to R.raw.prop_library_5_place, R.raw.prop_library_6_pick to R.raw.prop_library_6_place),
        Decor.Zen to listOf(R.raw.prop_zen_0_pick to R.raw.prop_zen_0_place, R.raw.prop_zen_1_pick to R.raw.prop_zen_1_place, R.raw.prop_zen_2_pick to R.raw.prop_zen_2_place, R.raw.prop_zen_3_pick to R.raw.prop_zen_3_place, R.raw.prop_zen_4_pick to R.raw.prop_zen_4_place, R.raw.prop_zen_5_pick to R.raw.prop_zen_5_place, R.raw.prop_zen_6_pick to R.raw.prop_zen_6_place),
        Decor.Comic to listOf(R.raw.prop_comic_0_pick to R.raw.prop_comic_0_place, R.raw.prop_comic_1_pick to R.raw.prop_comic_1_place, R.raw.prop_comic_2_pick to R.raw.prop_comic_2_place, R.raw.prop_comic_3_pick to R.raw.prop_comic_3_place, R.raw.prop_comic_4_pick to R.raw.prop_comic_4_place, R.raw.prop_comic_5_pick to R.raw.prop_comic_5_place, R.raw.prop_comic_6_pick to R.raw.prop_comic_6_place),
        Decor.News to listOf(R.raw.prop_news_0_pick to R.raw.prop_news_0_place, R.raw.prop_news_1_pick to R.raw.prop_news_1_place, R.raw.prop_news_2_pick to R.raw.prop_news_2_place, R.raw.prop_news_3_pick to R.raw.prop_news_3_place, R.raw.prop_news_4_pick to R.raw.prop_news_4_place, R.raw.prop_news_5_pick to R.raw.prop_news_5_place, R.raw.prop_news_6_pick to R.raw.prop_news_6_place),
        Decor.Sea to listOf(R.raw.prop_sea_0_pick to R.raw.prop_sea_0_place, R.raw.prop_sea_1_pick to R.raw.prop_sea_1_place, R.raw.prop_sea_2_pick to R.raw.prop_sea_2_place, R.raw.prop_sea_3_pick to R.raw.prop_sea_3_place, R.raw.prop_sea_4_pick to R.raw.prop_sea_4_place, R.raw.prop_sea_5_pick to R.raw.prop_sea_5_place, R.raw.prop_sea_6_pick to R.raw.prop_sea_6_place, R.raw.prop_sea_7_pick to R.raw.prop_sea_7_place),
        Decor.Clay to listOf(R.raw.prop_clay_0_pick to R.raw.prop_clay_0_place, R.raw.prop_clay_1_pick to R.raw.prop_clay_1_place, R.raw.prop_clay_2_pick to R.raw.prop_clay_2_place, R.raw.prop_clay_3_pick to R.raw.prop_clay_3_place, R.raw.prop_clay_4_pick to R.raw.prop_clay_4_place, R.raw.prop_clay_5_pick to R.raw.prop_clay_5_place, R.raw.prop_clay_6_pick to R.raw.prop_clay_6_place),
        Decor.Frost to listOf(R.raw.prop_frost_0_pick to R.raw.prop_frost_0_place, R.raw.prop_frost_1_pick to R.raw.prop_frost_1_place, R.raw.prop_frost_2_pick to R.raw.prop_frost_2_place, R.raw.prop_frost_3_pick to R.raw.prop_frost_3_place, R.raw.prop_frost_4_pick to R.raw.prop_frost_4_place, R.raw.prop_frost_5_pick to R.raw.prop_frost_5_place, R.raw.prop_frost_6_pick to R.raw.prop_frost_6_place, R.raw.prop_frost_7_pick to R.raw.prop_frost_7_place),
    )

    fun preloadProps(decor: Decor) {
        propRes[decor]?.forEach { (a, b) ->
            prepare(a)
            prepare(b)
        }
    }

    fun prop(decor: Decor, kind: Int, place: Boolean) {
        val s = settings.value
        if (!s.sounds) return
        val list = propRes[decor] ?: return
        if (list.isEmpty()) return
        val pair = list[((kind % list.size) + list.size) % list.size]
        val res = if (place) pair.second else pair.first
        val v = s.soundVolume.toFloat().coerceIn(0f, 1f)
        shoot(res, v, 0.97f + (Math.random() * 0.06).toFloat())
    }

    private var lastSound: FeedbackSound? = null
    private var lastTime = 0L

    fun play(sound: FeedbackSound, view: View? = null, rate: Float = 1f) {
        val now = android.os.SystemClock.uptimeMillis()
        if (sound == lastSound && now - lastTime < (if (sound == FeedbackSound.Star || sound == FeedbackSound.Tick) 35 else 80)) return
        lastSound = sound
        lastTime = now
        val s = settings.value
        if (s.sounds) {
            val volume = s.soundVolume.toFloat().coerceIn(0f, 1f)
            val v = when (sound) {
                FeedbackSound.Tick -> volume * 0.7f
                FeedbackSound.YearRise -> volume * 0.42f
                FeedbackSound.YearSwipe, FeedbackSound.YearCount -> volume * 0.55f
                FeedbackSound.Freeze, FeedbackSound.Thaw, FeedbackSound.YearFinale -> volume * 0.7f
                FeedbackSound.FxGoal, FeedbackSound.FxYear, FeedbackSound.FxStreak, FeedbackSound.FxMedal, FeedbackSound.FxClub, FeedbackSound.FxSeries, FeedbackSound.FxDeck, FeedbackSound.FxNote, FeedbackSound.FxCloud, FeedbackSound.FxSpace, FeedbackSound.FxFamily, FeedbackSound.FxRate, FeedbackSound.FxWord, FeedbackSound.FxCard, FeedbackSound.FxShelf -> volume * 0.75f
                else -> volume
            }
            val choices = listOfNotNull(ids[sound]) + variants[sound].orEmpty()
            if (choices.isNotEmpty()) {
                val last = lastVariant[sound] ?: -1
                var i = (Math.random() * choices.size).toInt().coerceIn(0, choices.size - 1)
                if (choices.size > 1 && i == last) i = (i + 1) % choices.size
                lastVariant[sound] = i
                val wobble = if (sound == FeedbackSound.Tap || sound == FeedbackSound.Nav || sound == FeedbackSound.Segment) 0.98f + (Math.random() * 0.04).toFloat() else 1f
                shoot(choices[i], v, (rate * wobble).coerceIn(0.5f, 2f))
            }
        }
        if (s.haptics && view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }
}

val LocalFeedback = staticCompositionLocalOf<Feedback?> { null }
