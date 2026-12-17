package com.sebxcode.vibely.server.config

import com.google.auth.oauth2.GoogleCredentials
import com.google.auth.oauth2.AccessToken
import java.util.Date
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.cloud.FirestoreClient

object FirebaseService {

    fun initialize() {
        if (FirebaseApp.getApps().isEmpty()) {

            val authEmulator=System.getenv("FIREBASE_AUTH_EMULATOR_HOST")
            val firestoreEmulator=System.getenv("FIRESTORE_EMULATOR_HOST")
            val builder=FirebaseOptions.builder()
            if(authEmulator!=null || firestoreEmulator!=null) {
                val local=Regex("(127\\.0\\.0\\.1|localhost):[0-9]+")
                require(authEmulator!=null && firestoreEmulator!=null && local.matches(authEmulator) && local.matches(firestoreEmulator)) {"Both emulators must run on loopback"}
                val project=System.getenv("GCLOUD_PROJECT").orEmpty()
                require(project.startsWith("demo-")) {"Emulator tests require a demo- project"}
                builder.setProjectId(project).setCredentials(GoogleCredentials.create(AccessToken("owner",Date(Long.MAX_VALUE))))
            } else builder.setCredentials(GoogleCredentials.getApplicationDefault())
            val options=builder.build()

            FirebaseApp.initializeApp(options)

            println("Firebase initialized successfully")
        }
    }

    val auth
        get() = FirebaseAuth.getInstance()

    val firestore
        get() = FirestoreClient.getFirestore()
}
