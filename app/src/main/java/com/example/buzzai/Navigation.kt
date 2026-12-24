package com.example.buzzai

import androidx.fragment.app.Fragment

/** Sayfayı bunun üstünde açar; geri tuşu bu sayfaya olduğu gibi döner. */
fun Fragment.openOnTop(next: Fragment) {
    parentFragmentManager.beginTransaction()
        .hide(this)
        .add(R.id.fragment_container, next)
        .addToBackStack(null)
        .commit()
}
