package com.misgastos

import android.app.Application
import com.misgastos.data.AppDatabase
import com.misgastos.data.Prefs
import com.misgastos.data.Repository

class GastosApp : Application() {
    val db by lazy { AppDatabase.create(this) }
    val prefs by lazy { Prefs(this) }
    val repository by lazy { Repository(db.dao(), prefs) }
}
