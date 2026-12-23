package com.portal.tv.ui

import android.content.Context
import com.portal.tv.R
import com.portal.tv.data.Profile
import com.portal.tv.repo.KidsSchedule
import com.portal.tv.repo.ScheduleLogic
import com.portal.tv.text.str
import com.portal.tv.text.strCount

/** The dialogs for setting a kid profile's schedule, and for a parent to unlock a locked profile. */
object KidsScheduleDialogs {

    private val LIMITS = listOf(0, 30, 60, 90, 120, 180)

    /** Evening times offered for bedtime, 6:00 PM to 11:30 PM. */
    private val BEDTIMES = (18 * 60..23 * 60 + 30 step 30).toList()

    /** Morning times offered for waking, 5:00 AM to 10:00 AM. */
    private val WAKE_TIMES = (5 * 60..10 * 60 step 30).toList()

    private const val DEFAULT_WAKE = 7 * 60

    /** The editor for [profile]'s schedule. The caller has already checked the parent PIN. */
    fun edit(context: Context, profile: Profile, onChanged: () -> Unit) {
        val c = KidsSchedule.config(context, profile.id)
        val items = mutableListOf<Pair<String, () -> Unit>>()

        items += str(R.string.daily_limit_2, KidsSchedule.limitLabel(c.limitMinutes)) to {
            pick(context, str(R.string.daily_limit), LIMITS.map { KidsSchedule.limitLabel(it) }, LIMITS.indexOf(c.limitMinutes),
                onCancel = { edit(context, profile, onChanged) }) {
                KidsSchedule.setLimit(context, profile.id, LIMITS[it])
                changed(context, profile, onChanged)
            }
        }
        items += (if (c.hasBedtime) str(R.string.bedtime_starts_2, KidsSchedule.timeLabel(c.bedStart)) else str(R.string.bedtime_off)) to {
            val labels = listOf(str(R.string.off)) + BEDTIMES.map { KidsSchedule.timeLabel(it) }
            val current = if (c.hasBedtime) BEDTIMES.indexOf(c.bedStart) + 1 else 0
            pick(context, str(R.string.bedtime_starts), labels, current,
                onCancel = { edit(context, profile, onChanged) }) { index ->
                if (index == 0) KidsSchedule.setBedtime(context, profile.id, ScheduleLogic.OFF, ScheduleLogic.OFF)
                else KidsSchedule.setBedtime(
                    context, profile.id, BEDTIMES[index - 1], if (c.hasBedtime) c.bedEnd else DEFAULT_WAKE
                )
                changed(context, profile, onChanged)
            }
        }
        if (c.hasBedtime) {
            items += str(R.string.wake_up_time, KidsSchedule.timeLabel(c.bedEnd)) to {
                pick(context, str(R.string.apps_come_back_at), WAKE_TIMES.map { KidsSchedule.timeLabel(it) },
                    WAKE_TIMES.indexOf(c.bedEnd), onCancel = { edit(context, profile, onChanged) }) {
                    KidsSchedule.setBedtime(context, profile.id, c.bedStart, WAKE_TIMES[it])
                    changed(context, profile, onChanged)
                }
            }
        }
        if (!c.isEmpty) {
            items += str(R.string.remove_all_limits) to {
                KidsSchedule.setLimit(context, profile.id, 0)
                KidsSchedule.setBedtime(context, profile.id, ScheduleLogic.OFF, ScheduleLogic.OFF)
                changed(context, profile, onChanged)
            }
        }

        PortalDialog.Builder(context)
            .setTitle(str(R.string.schedule, profile.name))
            .setItems(items.map { it.first }.toTypedArray()) { _, which -> items[which].second() }
            .setNegativeButton(str(R.string.done), null)
            .show()
    }

    /** After a change, tell the caller and come back to the editor so several things can be set. */
    private fun changed(context: Context, profile: Profile, onChanged: () -> Unit) {
        onChanged()
        edit(context, profile, onChanged)
    }

    private fun pick(
        context: Context, title: String, labels: List<String>, current: Int,
        onCancel: () -> Unit, onPick: (Int) -> Unit
    ) {
        PortalDialog.Builder(context)
            .setTitle(title)
            .setSingleChoiceItems(labels.toTypedArray(), current) { dialog, which ->
                dialog.dismiss()
                onPick(which)
            }
            .setNegativeButton(str(R.string.cancel)) { _, _ -> onCancel() }
            .show()
    }

    /** 15 minutes to 4 hours in steps of 15, as a parent chooses extra time. */
    private val EXTRA_TIME_STEPS = (1..16).map { it * 15 }

    private fun durationLabel(minutes: Int): String = when {
        minutes < 60 -> strCount(R.plurals.minute, minutes, minutes)
        minutes % 60 == 0 -> strCount(R.plurals.hour, minutes / 60, minutes / 60)
        else -> str(R.string.hr_min, minutes / 60, minutes % 60)
    }

    /**
     * A parent unlocks a locked kid profile with the PIN: give more time (15 minutes to 4 hours), dismiss the lock
     * (skip tonight's bedtime, which ends with the profile), or leave the kid's profile with the lock still in place.
     */
    fun parentUnlock(
        context: Context, profile: Profile, status: ScheduleLogic.Status,
        onSwitchProfile: () -> Unit, onChanged: () -> Unit
    ) {
        PinDialogs.verify(context, str(R.string.parent_pin_unlock)) {
            val bedtime = status is ScheduleLogic.Status.Bedtime
            val options = mutableListOf<Pair<String, () -> Unit>>()
            options += str(R.string.add_more_time) to { pickExtraTime(context, profile, bedtime, onChanged) }
            if (bedtime) options += str(R.string.dismiss_lock_until_morning) to {
                KidsSchedule.skipBedtime(context, profile.id)
                onChanged()
            }
            options += str(R.string.switch_profile_keeps_lock) to onSwitchProfile
            PortalDialog.Builder(context)
                .setTitle(str(R.string.unlock, profile.name))
                .setItems(options.map { it.first }.toTypedArray()) { _, which -> options[which].second() }
                .setNegativeButton(str(R.string.cancel), null)
                .show()
        }
    }

    private fun pickExtraTime(context: Context, profile: Profile, bedtime: Boolean, onChanged: () -> Unit) {
        PortalDialog.Builder(context)
            .setTitle(str(R.string.add_how_much_time))
            .setItems(EXTRA_TIME_STEPS.map { durationLabel(it) }.toTypedArray()) { _, which ->
                val minutes = EXTRA_TIME_STEPS[which]
                if (bedtime) KidsSchedule.extendBedtime(context, profile.id, minutes)
                else KidsSchedule.addMinutes(context, profile.id, minutes)
                onChanged()
            }
            .setNegativeButton(str(R.string.cancel), null)
            .show()
    }
}
