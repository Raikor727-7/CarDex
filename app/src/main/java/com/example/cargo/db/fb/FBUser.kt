package com.example.cargo.db.fb

import com.example.cargo.model.User

class FBUser {
    var uid: String? = null
    var displayName: String? = null
    var username: String? = null
    var email: String? = null
    var pointsTotal: Long? = null

    fun toUser(): User {
        val fallback = email.orEmpty().substringBefore('@').ifBlank { "motorista" }
        return User(
            uid = uid.orEmpty(),
            name = displayName,
            username = username ?: displayName ?: fallback,
            email = email,
            points = pointsTotal?.toInt() ?: 0
        )
    }
}
