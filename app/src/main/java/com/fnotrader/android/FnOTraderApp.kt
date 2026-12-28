package com.fnotrader.android

import android.app.Application
import com.fnotrader.android.data.local.AppDatabase

class FnOTraderApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
}
