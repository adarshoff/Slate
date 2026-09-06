package com.slate.app.data

import android.content.Context
import com.slate.app.ai.Mode

/**
 * Who is using the app on this device. Not a credentialed login — Slate is offline
 * and has no backend — it is a local profile: a role (teacher / student), a display
 * name, and for a student the class they are in. It persists so the app opens straight
 * to the right dashboard, and it seeds the classroom context (a student's class
 * becomes the default grade for every agent).
 */
class SessionStore(context: Context) {

    private val p = context.applicationContext.getSharedPreferences("session", Context.MODE_PRIVATE)

    data class Profile(val role: Mode, val name: String, val studentClass: Int)

    val isSignedIn: Boolean get() = p.contains("role")

    var role: Mode
        get() = runCatching { Mode.valueOf(p.getString("role", Mode.TEACHER.name)!!) }.getOrDefault(Mode.TEACHER)
        set(v) = p.edit().putString("role", v.name).apply()

    var name: String
        get() = p.getString("name", "") ?: ""
        set(v) = p.edit().putString("name", v.trim()).apply()

    /** Only meaningful for a student; 1..12. */
    var studentClass: Int
        get() = p.getInt("class", 5)
        set(v) = p.edit().putInt("class", v.coerceIn(1, 12)).apply()

    fun signIn(role: Mode, name: String, studentClass: Int) {
        p.edit()
            .putString("role", role.name)
            .putString("name", name.trim())
            .putInt("class", studentClass.coerceIn(1, 12))
            .apply()
    }

    fun signOut() = p.edit().clear().apply()

    fun profile(): Profile = Profile(role, name, studentClass)
}
