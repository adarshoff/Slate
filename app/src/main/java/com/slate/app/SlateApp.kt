package com.slate.app

import android.app.Application
import com.slate.app.ai.AiRepository
import com.slate.app.ai.LessonContextStore
import com.slate.app.data.SessionStore

/**
 * Application entry point. Holds the process-wide singletons.
 * No DI framework yet - a hand-rolled service locator keeps the hackathon build lean.
 */
class SlateApp : Application() {

    val ai: AiRepository by lazy { AiRepository(this) }
    val lessonContext: LessonContextStore by lazy { LessonContextStore() }
    val session: SessionStore by lazy { SessionStore(this) }

    override fun onCreate() {
        super.onCreate()
        instance = this
        // A signed-in student's class is the default grade for every agent.
        if (session.isSignedIn && session.role == com.slate.app.ai.Mode.STUDENT) {
            lessonContext.setGrade(session.studentClass)
        }
    }

    companion object {
        lateinit var instance: SlateApp
            private set
    }
}
