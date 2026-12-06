package com.haps.app

import android.app.Application
import com.haps.app.data.HapsDatabase
import com.haps.app.data.HapsRepository

class HapsApp : Application() {
    val repository: HapsRepository by lazy { HapsRepository(HapsDatabase.create(this)) }
}
