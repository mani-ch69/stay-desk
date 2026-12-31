package com.example.staydesk.user

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

class GuestApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (FirebaseApp.getApps(this).isEmpty()) {
            val options = FirebaseOptions.Builder()
                .setApiKey("AIzaSyD9sg9lUjnG8ECyvmOnrYYt3yLyn6y3WeA")
                .setApplicationId("1:160367544031:android:898362f5eb2aa71ed30b6a")
                .setProjectId("stay-desk-pms-app")
                .setDatabaseUrl("https://stay-desk-pms-app-default-rtdb.asia-southeast1.firebasedatabase.app")
                .setStorageBucket("stay-desk-pms-app.firebasestorage.app")
                .build()
            FirebaseApp.initializeApp(this, options)
        }
    }
}
