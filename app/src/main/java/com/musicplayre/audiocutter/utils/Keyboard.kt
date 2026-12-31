package com.musicplayre.audiocutter.utils

import android.view.inputmethod.InputMethodManager
import android.widget.EditText

fun focusSearch(input: EditText) {
    input.requestFocus()
    input.context.getSystemService(InputMethodManager::class.java)
        .showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
}

fun hideKeyboard(input: EditText) {
    input.context.getSystemService(InputMethodManager::class.java)
        .hideSoftInputFromWindow(input.windowToken, 0)
    input.clearFocus()
}
