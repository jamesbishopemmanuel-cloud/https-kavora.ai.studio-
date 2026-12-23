package com.kavora.app

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore

object FirebaseConfig {
    private const val API_KEY = "AIzaSyB8dwEoF-1nf9eGOq7R6d4ToviUIGEVIkM"
    // Replace this web app ID with the Android app ID created for com.kavora.app in Firebase Console.
    private const val APP_ID = "1:631776041247:web:b2abfa3b5dc844f2a6f82a"
    private const val PROJECT_ID = "stunning-fragment-qskhn"
    private const val DATABASE_ID = "ai-studio-kavora-719f420b-6846-4a76-ab2e-c6bb86ffb283"
    private const val SENDER_ID = "631776041247"
    private const val STORAGE_BUCKET = "stunning-fragment-qskhn.firebasestorage.app"
    fun initialize(context: Context) {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context, FirebaseOptions.Builder().setApiKey(API_KEY)
                .setApplicationId(APP_ID).setProjectId(PROJECT_ID).setGcmSenderId(SENDER_ID)
                .setStorageBucket(STORAGE_BUCKET).build())
        }
    }
    fun firestore(): FirebaseFirestore = FirebaseFirestore.getInstance(FirebaseApp.getInstance(), DATABASE_ID)
}
