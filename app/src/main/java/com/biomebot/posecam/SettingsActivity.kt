package com.biomebot.posecam

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.EditTextPreference
import androidx.preference.PreferenceFragmentCompat

class SettingsActivity : AppCompatActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        supportFragmentManager.beginTransaction().replace(android.R.id.content, Prefs()).commit()
    }

    class Prefs : PreferenceFragmentCompat() {
        override fun onCreatePreferences(b: Bundle?, rootKey: String?) {
            setPreferencesFromResource(R.xml.prefs, rootKey)
            findPreference<EditTextPreference>("port")?.setOnBindEditTextListener { it.inputType = android.text.InputType.TYPE_CLASS_NUMBER }
            findPreference<EditTextPreference>("port")?.setOnPreferenceChangeListener { _, v -> (v as String).toIntOrNull() in 1..65535 }
            findPreference<androidx.preference.Preference>("update")?.setOnPreferenceClickListener {
                Updater(requireActivity()).check(manual = true); true
            }
        }
    }
}
