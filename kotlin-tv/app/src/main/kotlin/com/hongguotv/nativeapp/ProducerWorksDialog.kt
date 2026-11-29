// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import android.app.Activity
import android.app.AlertDialog
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.*
import com.hongguotv.core.*
import java.util.concurrent.Executors

/** Keeps already verified works visible when the remote directory cannot be searched. */
internal class ProducerWorksDialog(
    private val activity: Activity,
    private val repository: ContentRepository,
    private val producer: Producer,
    private val current: Series,
    private val anchor: View,
    private val loadCover: (ImageView, String) -> Unit,
    private val allowed: (String) -> Boolean = { true },
    private val restored: Position? = null,
    private val openSeries: (Series) -> Unit,
) {
    data class Position(val items: List<Series>, val seasons: List<RelatedWork>, val page: Int,
        val focus: String?, val moreEnabled: Boolean, val moreText: String)

    fun capture(): Position = Position(rows.values.toList(), seasonMetadata.values.toList(), page,
        lastOpened ?: list.findFocus()?.tag as? String, busy || more.isEnabled, if (busy) "加载更多作品" else more.text.toString())

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val scope = RequestScope()
    private val rows = linkedMapOf(current.id to current)
    private val seasonMetadata = linkedMapOf<String, RelatedWork>()
    private var visibleIds = emptyList<String>()
    private var page = 1
    private var lastOpened: String? = null
    private var closed = false
    private var busy = false
    private val list = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    private val status = label("正在读取制作方作品…")
    private val more = Button(activity).apply { text = "正在加载…"; isEnabled = false }
    private val dialog: AlertDialog
    private fun dp(n: Int) = (n * activity.resources.displayMetrics.density).toInt()
    private fun label(value: String) = TextView(activity).apply {
        text = value; textSize = 15f; setTextColor(TvStyle.text)
        setPadding(dp(8), dp(6), dp(8), dp(6))
    }

    private val permissionPoll: Runnable = object : Runnable {
        override fun run() {
            if (closed) return
            if (!allowed(current.id)) { close(); return }
            if (visibleIds.any { !allowed(it) }) render(emptyList())
            main.postDelayed(this, 1000)
        }
    }

    init {
        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(12))
            addView(label("制作方 · ${producer.name}").apply { textSize = 21f })
            addView(status)
            addView(ScrollView(activity).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(more)
        }
        dialog = AlertDialog.Builder(activity).setView(panel).create()
        dialog.setOnDismissListener {
            closed = true
            scope.cancel()
            worker.shutdownNow()
            main.removeCallbacksAndMessages(null)
            if (anchor.isAttachedToWindow) anchor.requestFocus()
        }
        more.setOnClickListener { loadPage() }
        dialog.show()
        dialog.window?.setBackgroundDrawable(TvVisual.panel(activity, modal = true))
        dialog.window?.setLayout(minOf(dp(640), (activity.resources.displayMetrics.widthPixels * .9f).toInt()),
            (activity.resources.displayMetrics.heightPixels * .85f).toInt())
        if (restored != null) {
            page = restored.page
            restored.seasons.forEach { seasonMetadata[it.series.id] = it }
            render(restored.items)
            more.isEnabled = restored.moreEnabled
            more.text = restored.moreText
            list.findViewWithTag<View>(restored.focus ?: current.id)?.requestFocus()
        } else {
            render(listOf(current))
            list.getChildAt(0)?.requestFocus()
        }
        main.post(permissionPoll)
        if (restored == null) worker.execute {
            val known = runCatching { scope.run { repository.relatedProducerWorks(producer, current) } }
            val relatedMetadata = runCatching { scope.run { repository.related(current.id) } }
            val seasons = runCatching { scope.run { verifiedSeasons(repository, current) } }
            main.post {
                if (!closed) {
                    relatedMetadata.getOrNull()?.forEach { seasonMetadata[it.series.id] = it }
                    seasons.getOrNull()?.forEach { seasonMetadata[it.series.id] = it }
                    render(known.getOrDefault(emptyList()) + seasons.getOrDefault(emptyList()).map { it.series })
                    loadPage()
                }
            }
        }
    }

    fun close() = dialog.dismiss()

    private fun render(items: List<Series>) {
        items.forEach { rows[it.id] = it }
        val focus = list.findFocus()?.tag as? String
        val visible = rows.values.filter { allowed(it.id) }
        val seasons = if (producer.id.isNotBlank()) RelatedWorks.seasons(current,
            visible.map { seasonMetadata[it.id] ?: RelatedWork(it, "", false) }) else emptyList()
        val seasonIds = seasons.map { it.series.id }.toSet()
        val ordered = seasons.map { it.series }.filter { allowed(it.id) } +
            SeriesDisplayOrder.byName(visible.filterNot { it.id in seasonIds })
        visibleIds = ordered.map { it.id }
        list.removeAllViews()
        for (series in ordered) {
            val card = LinearLayout(activity).apply {
                id = View.generateViewId(); tag = series.id
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                isFocusable = true; isFocusableInTouchMode = true
                setPadding(dp(8), dp(6), dp(8), dp(6))
                background = TvStyle.card(activity, false)
                contentDescription = series.title
            }
            val poster = ImageView(activity).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
            card.addView(poster, LinearLayout.LayoutParams(dp(63), dp(84)))
            card.addView(label(series.title + "\n" + (if (series.id == current.id) "正在查看 · " else if (series.id in seasonIds) "同剧分季 · " else "") + series.badge).apply { maxLines = 3 }, LinearLayout.LayoutParams(0, -2, 1f))
            loadCover(poster, series.cover)
            card.setOnFocusChangeListener { v, focused ->
                v.background = TvStyle.card(activity, focused)
                if (focused) loadCover(poster, series.cover)
            }
            card.setOnClickListener {
                if (!allowed(series.id)) {
                    Toast.makeText(activity, "该作品未加入允许列表", Toast.LENGTH_SHORT).show()
                    render(emptyList())
                } else if (seasonMetadata[series.id]?.upcoming == true) {
                    Toast.makeText(activity, "该季尚未上线", Toast.LENGTH_SHORT).show()
                } else { lastOpened = series.id; close(); openSeries(series) }
            }
            list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
        }
        list.findViewWithTag<View>(focus ?: current.id)?.requestFocus()
        status.text = "已确认 ${visibleIds.size} 部作品"
    }

    private fun loadPage() {
        if (closed || busy) return
        busy = true; more.isEnabled = false; more.text = "正在检索…"
        worker.execute {
            val result = runCatching { scope.run { repository.producerWorks(producer, page) } }
            main.post {
                if (closed) return@post
                busy = false
                result.fold({ next ->
                    render(next.items)
                    page++
                    more.isEnabled = next.hasMore
                    more.text = if (next.hasMore) "加载更多作品" else "已显示当前可检索作品"
                    status.text = "已确认 ${visibleIds.size} 部作品 · 以平台当前检索结果为准"
                }, {
                    status.text = "已确认 ${visibleIds.size} 部作品 · 更多作品暂时无法读取"
                    more.text = "重试查找更多作品"; more.isEnabled = true
                })
            }
        }
    }
}
