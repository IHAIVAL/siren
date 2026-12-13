package com.oneuibook.prism

import android.content.res.ColorStateList
import android.graphics.RectF
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.widget.LinearLayout

/**
 * Settings → Bottom bar (user 2026-12-02, with another player's navigation-bar settings as the example of what, not of
 * how it looks): whether the phone's bar folds while scrolling, the end Search sits at, and the bar's places, up to
 * [NavTabs.MAX], each moved up / down or taken out, more added from a menu, or all reset. Siren's own settings look.
 */
internal class NavBarPage(m: MainActivity) : Settings.Sub(m, R.string.nav_bar) {

    override fun build() {
        val m = main

        val bg = Widgets.Group(m, m.getString(R.string.nav_behavior))
        Settings.toggleRow(bg, Icons.CHEVRON_UP, m.getString(R.string.nav_collapse), NavTabs.PREF_COLLAPSE, true) {
            if (!NavTabs.collapses(m)) m.dock.setCollapsed(false)
        }
        content.addView(bg, Widgets.MW)
        content.addView(Widgets.caption(m, m.getString(R.string.nav_collapse_note)))

        val sg = Widgets.Group(m, m.getString(R.string.nav_side))
        val left = NavTabs.searchLeft(m)
        sg.option(m.getString(R.string.nav_side_left), left) { setSide(true) }
        sg.option(m.getString(R.string.nav_side_right), !left) { setSide(false) }
        content.addView(sg, Widgets.MW)
        content.addView(Widgets.caption(m, m.getString(R.string.nav_side_note)))

        val list = NavTabs.list(m).toMutableList()
        val tg = Widgets.Group(m, m.getString(R.string.nav_tabs))
        for (i in list.indices) {
            val k = list[i]
            val r = tg.row(NavTabs.icon(m, k), Ui.ACCENT, NavTabs.title(m, k), null, false, null) as LinearLayout
            r.addView(button(Icons.CHEVRON_UP, 0f, i > 0, m.getString(R.string.nav_move_up)) { move(list, i, -1) })
            r.addView(button(Icons.CHEVRON_UP, 180f, i < list.size - 1, m.getString(R.string.nav_move_down)) { move(list, i, 1) })
            r.addView(button(Icons.CLOSE, 0f, list.size > 1, m.getString(R.string.nav_remove_tab)) {
                list.removeAt(i)
                saveList(list)
            })
        }
        content.addView(tg, Widgets.MW)

        val ag = Widgets.Group(m, null)
        if (list.size < NavTabs.MAX) {
            ag.row(Icons.PLUS, Ui.ACCENT, m.getString(R.string.nav_add_tab), null, false) { v -> addMenu(v, list) }
        }
        ag.row(Icons.REPEAT, Ui.ACCENT, m.getString(R.string.nav_reset), null, false) {
            NavTabs.reset(m)
            MainActivity.prefs(m).edit().remove(NavTabs.PREF_COLLAPSE).remove(NavTabs.PREF_SEARCH_LEFT).apply()
            m.applyNavTabs()
            rebuild()
        }
        content.addView(ag, Widgets.MW)
        content.addView(Widgets.caption(m, m.getString(R.string.nav_tabs_note, NavTabs.MAX)))
    }

    private fun setSide(left: Boolean) {
        MainActivity.prefs(main).edit().putBoolean(NavTabs.PREF_SEARCH_LEFT, left).apply()
        main.applyNavTabs()
        rebuild()
    }

    private fun move(list: MutableList<String>, i: Int, d: Int) {
        val j = i + d
        if (j < 0 || j >= list.size) return
        val t = list[i]; list[i] = list[j]; list[j] = t
        saveList(list)
    }

    private fun saveList(list: List<String>) {
        NavTabs.save(main, list)
        main.applyNavTabs()
        rebuild()
    }

    /** The places not in the bar yet, in a menu by the row that was tapped. */
    private fun addMenu(v: View, list: MutableList<String>) {
        val m = main
        val e = ArrayList<GlassMenu.Entry>()
        for (k in NavTabs.ALL) {
            if (k in list) continue
            e.add(GlassMenu.Entry(NavTabs.title(m, k), NavTabs.icon(m, k), false) {
                if (list.size < NavTabs.MAX && k !in list) {
                    list.add(k)
                    saveList(list)
                }
            })
        }
        if (e.isEmpty()) return
        val o = Glass.abs(v)
        GlassMenu.show(m, RectF(o[0], o[1], o[0] + v.width, o[1] + v.height), e)
    }

    private fun button(icon: Int, rotation: Float, enabled: Boolean, desc: String, run: () -> Unit): View {
        val m = main
        val b = Icons.IconView(m, icon, 18f, if (enabled) Ui.ACCENT else Ui.text3())
        b.rotation = rotation
        b.contentDescription = desc
        b.layoutParams = LinearLayout.LayoutParams(Ui.dp(40f), Ui.dp(40f))
        if (enabled) {
            b.background = RippleDrawable(ColorStateList.valueOf(Ui.pressed()), null, Ui.round(-0x1, 100f))
            b.setOnClickListener { run() }
        }
        return b
    }
}
