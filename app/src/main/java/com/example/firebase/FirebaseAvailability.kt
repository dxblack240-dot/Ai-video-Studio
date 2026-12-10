package com.example.firebase

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Guards Firebase access when google-services.json is absent or FirebaseApp
 * could not be initialized, preventing startup IllegalStateException crashes.
 */
object FirebaseAvailability {
    private const val TAG = "FirebaseAvailability"

    fun isInitialized(context: Context): Boolean {
        val appContext = context.applicationContext
        return try {
            if (FirebaseApp.getApps(appContext).isNotEmpty()) {
                true
            } else {
                FirebaseApp.initializeApp(appContext) != null
            }
        } catch (e: Exception) {
            Log.w(TAG, "FirebaseApp unavailable in this build/process: ${e.message}")
            false
        }
    }

    fun authOrNull(context: Context): FirebaseAuth? {
        if (!isInitialized(context)) return null
        return try {
            Firebase.auth
        } catch (e: Exception) {
            Log.w(TAG, "FirebaseAuth unavailable: ${e.message}")
            null
        }
    }

    fun firestoreOrNull(context: Context): FirebaseFirestore? {
        if (!isInitialized(context)) return null
        return try {
            val dbId = context.applicationContext.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId)
        } catch (e: Exception) {
            Log.w(TAG, "FirebaseFirestore unavailable: ${e.message}")
            null
        }
    }

    fun hasGoogleSignInConfig(context: Context): Boolean {
        if (!isInitialized(context)) return false
        val id = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        return id != 0
    }
}
