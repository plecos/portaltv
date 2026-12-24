package com.portal.tv.ui

import android.content.Context
import android.text.InputType
import android.util.TypedValue
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import com.portal.tv.R
import com.portal.tv.data.Profile
import com.portal.tv.repo.ParentPin
import com.portal.tv.repo.ParentUnlock
import com.portal.tv.repo.ProfileCode
import com.portal.tv.text.str

/** Dialogs for entering, setting and changing the parent PIN. */
object PinDialogs {

    /** Said every time the PIN is asked for, so a look-alike screen from an app is easier to spot. */
    val PIN_WARNING: String get() = str(R.string.portal_asks_for_pin_only_here_in_its_own)

    /**
     * Asks for the current PIN and runs [onVerified] if it matches. On an adult profile that remembers the PIN, it isn't asked
     * again for a while after it was entered (see [ParentUnlock]), unless [alwaysAsk] (for changing or removing the PIN itself).
     */
    fun verify(context: Context, title: String = str(R.string.enter_parent_pin), alwaysAsk: Boolean = false, onVerified: () -> Unit) {
        if (!alwaysAsk && ParentUnlock.isUnlocked(context)) {
            onVerified()
            return
        }
        PinPad.ask(context, title, PIN_WARNING, onDone = { pin ->
            if (ParentPin.verify(context, pin)) {
                ParentUnlock.remember(context)
                onVerified()
            } else toast(context, str(R.string.wrong_pin))
        })
    }

    /** Asks for a new PIN twice, stores it, then runs [onSet]. */
    fun create(
        context: Context,
        title: String = str(R.string.set_parent_pin),
        message: String =
            str(R.string.set_digit_parent_pin_asked_leave_kid, ParentPin.MIN_LENGTH),
        onSet: () -> Unit = {}
    ) {
        PinPad.ask(context, title, message, onDone = { first ->
            if (first.length < ParentPin.MIN_LENGTH) {
                toast(context, str(R.string.pin_must_at_least_digits, ParentPin.MIN_LENGTH))
                return@ask
            }
            PinPad.ask(context, str(R.string.confirm_pin), onDone = { second ->
                if (second != first) {
                    toast(context, str(R.string.pins_dont_match))
                } else {
                    ParentPin.set(context, first)
                    // Just entered, twice: counts as entering it.
                    ParentUnlock.remember(context)
                    onSet()
                }
            })
        })
    }

    /**
     * Verifies the current PIN, then removes it. Refused while a kid profile exists, because
     * the PIN is the only way to unlock one.
     */
    fun remove(context: Context, onRemoved: () -> Unit = {}) {
        val kids = com.portal.tv.repo.ProfileManager.getAll(context).filter { it.isKids }
        if (kids.isNotEmpty()) {
            PortalDialog.Builder(context)
                .setTitle(str(R.string.cant_remove_pin_yet))
                .setMessage(
                    str(R.string.pin_unlocks_kid_profiles_delete_them_or, kids.joinToString { it.name })
                )
                .setPositiveButton("OK", null)
                .show()
            return
        }
        verify(context, str(R.string.enter_pin_remove), alwaysAsk = true) {
            ParentPin.clear(context)
            ParentUnlock.clear()
            toast(context, str(R.string.pin_removed))
            onRemoved()
        }
    }

    /** Verifies the current PIN, then sets a new one. */
    fun change(context: Context, onChanged: () -> Unit = {}) {
        verify(context, str(R.string.enter_current_pin), alwaysAsk = true) {
            ParentUnlock.clear()
            create(
                context,
                title = str(R.string.choose_new_pin),
                message = str(R.string.set_new_digit_parent_pin_asked_leave_kid, ParentPin.MIN_LENGTH),
                onSet = {
                    toast(context, str(R.string.pin_changed))
                    onChanged()
                }
            )
        }
    }


    // ---------- Profile codes ----------

    /** Asks for [profile]'s code and runs [onVerified] if it matches. */
    fun verifyProfile(context: Context, profile: Profile, onVerified: () -> Unit) {
        PinPad.ask(context, str(R.string.enter_code, profile.name), onDone = { pin ->
            if (ProfileCode.verify(context, profile.id, pin)) onVerified()
            else toast(context, str(R.string.wrong_code))
        })
    }

    /** Asks for a new code for [profile] twice, then stores it. */
    fun createProfileCode(context: Context, profile: Profile, onSet: () -> Unit = {}) {
        PinPad.ask(
            context, str(R.string.set_code_for, profile.name),
            str(R.string.set_digit_code_asked_when_opening_profile, ProfileCode.MIN_LENGTH),
            onDone = { first ->
                if (first.length < ProfileCode.MIN_LENGTH) {
                    toast(context, str(R.string.code_must_at_least_digits, ProfileCode.MIN_LENGTH))
                    return@ask
                }
                PinPad.ask(context, str(R.string.confirm_code), onDone = { second ->
                    if (second != first) {
                        toast(context, str(R.string.codes_dont_match))
                    } else {
                        ProfileCode.set(context, profile.id, first)
                        toast(context, str(R.string.code_set))
                        onSet()
                    }
                })
            })
    }

    /** Verifies the current code, then sets a new one. */
    fun changeProfileCode(context: Context, profile: Profile, onSet: () -> Unit = {}) =
        verifyProfile(context, profile) { createProfileCode(context, profile, onSet) }

    /** Verifies the current code, then removes it. */
    fun removeProfileCode(context: Context, profile: Profile, onRemoved: () -> Unit = {}) =
        verifyProfile(context, profile) {
            ProfileCode.clear(context, profile.id)
            toast(context, str(R.string.code_removed))
            onRemoved()
        }

    private fun toast(context: Context, msg: String) =
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
}
