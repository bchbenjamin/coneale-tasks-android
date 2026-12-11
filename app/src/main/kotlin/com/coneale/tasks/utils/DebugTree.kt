package com.coneale.tasks.utils

import com.coneale.tasks.constants.Constants
import timber.log.Timber

class DebugTree : Timber.DebugTree() {
    override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
        super.log(priority, "<${Constants.TAG}_Debug>-$tag", message, t)
    }
}
