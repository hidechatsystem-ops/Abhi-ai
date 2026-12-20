package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val VERIFIED_OWNER_EMAIL = "cmind8256@gmail.com"

@Keep
@IgnoreExtraProperties
data class OwnerProfile(
    val ownerName: String = "Abhishek Kumar",
    val appName: String = "ABHI AI",
    val ownerRole: String = "Founder & Creator",
    val creatorHandle: String = "@smart__abhishek",
    val country: String = "India",
    val state: String = "Bihar",
    val projects: List<String> = listOf(
        "ABHI AI",
        "chatingtyping",
        "GPT Master",
        "MASTI WORLD",
        "Bharat Pay / IndiaPay AI"
    ),
    val interests: List<String> = listOf(
        "Artificial Intelligence",
        "Android App Development",
        "Technology",
        "Content Creation",
        "Bihar and Mithilanchal",
        "Digital Innovation"
    ),
    val updatedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

val DEFAULT_VERIFIED_OWNER_PROFILE = OwnerProfile()

fun isVerifiedOwnerUser(user: FirebaseUser?): Boolean {
    if (user == null) return false
    val emailMatches = user.email?.equals(VERIFIED_OWNER_EMAIL, ignoreCase = true) == true
    return emailMatches && user.isEmailVerified
}
