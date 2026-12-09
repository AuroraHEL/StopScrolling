package com.example.stopscrolling.demo

import android.content.Context
import android.content.pm.ApplicationInfo

/**
 * The demo data is for presentations and tests: it is offered only in a debug build,
 * the build that Android Studio installs. A user of a release build never sees it.
 *
 * To show it in every build, return true here.
 */
fun isDemoDataAvailable(context: Context): Boolean =
    (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
