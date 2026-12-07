package com.pourcount.app

import android.app.Application
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

/** Configures the local Firebase Emulator Suite only when explicitly requested. */
class PourCountApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        if (BuildConfig.USE_FIREBASE_EMULATORS) {
            // Android Studio's standard emulator reaches the host machine via 10.0.2.2.
            FirebaseAuth.getInstance().useEmulator(EMULATOR_HOST, AUTH_EMULATOR_PORT)
            FirebaseFirestore.getInstance().useEmulator(EMULATOR_HOST, FIRESTORE_EMULATOR_PORT)
        }
    }

    private companion object {
        const val EMULATOR_HOST = "10.0.2.2"
        const val AUTH_EMULATOR_PORT = 9099
        const val FIRESTORE_EMULATOR_PORT = 8080
    }
}
