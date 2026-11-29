package com.example.notifications

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType { CREATE, UPDATE, DELETE, LIST, GET, WRITE }

fun handleFirestoreError(
    e: Throwable,
    operation: OperationType,
    path: String?
): Exception {
    val auth = runCatching { Firebase.auth }.getOrNull()
    val user = auth?.currentUser
    val code = (e as? FirebaseFirestoreException)?.code?.name ?: "UNKNOWN"

    val errInfo = JSONObject().apply {
        put("error", e.message ?: "Unknown Firestore error")
        put("code", code)
        put("operationType", operation.name)
        put("path", path ?: JSONObject.NULL)
        put(
            "authInfo",
            JSONObject().apply {
                put("userId", user?.uid ?: JSONObject.NULL)
                put("email", user?.email ?: JSONObject.NULL)
                put("emailVerified", user?.isEmailVerified ?: false)
                put("isAnonymous", user?.isAnonymous ?: false)
                put(
                    "providerInfo",
                    JSONArray().apply {
                        user?.providerData?.forEach { info ->
                            put(
                                JSONObject().apply {
                                    put("providerId", info.providerId)
                                    put("displayName", info.displayName ?: JSONObject.NULL)
                                    put("email", info.email ?: JSONObject.NULL)
                                }
                            )
                        }
                    }
                )
            }
        )
    }

    val serialized = errInfo.toString()
    Log.e("FirestoreError", serialized, e)
    return RuntimeException(serialized, e)
}
