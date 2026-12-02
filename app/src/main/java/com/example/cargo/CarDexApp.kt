package com.example.cargo

import android.app.Application
import android.content.Intent
import android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK
import android.content.Intent.FLAG_ACTIVITY_NEW_TASK
import android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
import com.example.cargo.db.fb.FBDatabase
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.util.concurrent.atomic.AtomicInteger

class CarDexApp : Application() {

    val FLAGS = FLAG_ACTIVITY_SINGLE_TOP or //
        FLAG_ACTIVITY_NEW_TASK or
        FLAG_ACTIVITY_CLEAR_TASK

    override fun onCreate() {
        super.onCreate()

        Firebase.auth.addAuthStateListener { auth ->
            if (FBDatabase.registrationInProgress) return@addAuthStateListener
            route(auth.currentUser != null)
        }
    }

    fun routeByAuthState() {
        route(Firebase.auth.currentUser != null)
    }

    private fun route(signedIn: Boolean) {
        if (signedIn) {
            goToMain()
        } else if (mainOpen) {
            goToLogin()
        }
    }

    private fun goToMain() {
        this.startActivity(Intent(this, MainActivity::class.java).setFlags(FLAGS))
    }

    private fun goToLogin() {
        this.startActivity(Intent(this, LoginActivity::class.java).setFlags(FLAGS))
    }

    companion object {
        private val mainInstances = AtomicInteger(0)

        val mainOpen: Boolean
            get() = mainInstances.get() > 0

        fun mainCreated() {
            mainInstances.incrementAndGet()
        }

        fun mainDestroyed() {
            mainInstances.updateAndGet { (it - 1).coerceAtLeast(0) }
        }
    }
}
