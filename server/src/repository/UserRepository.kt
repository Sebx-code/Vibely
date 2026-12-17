package com.sebxcode.vibely.server.repository

import com.google.cloud.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.server.config.FirebaseService
import com.sebxcode.vibely.server.models.User
import com.sebxcode.vibely.server.models.UserPhoto

class UserRepository {

    private val db get() = FirebaseService.firestore
    private val usersCol get() = db.collection("users")
    private val photosCol get() = db.collection("user_photos")
    private val interestsCol get() = db.collection("user_interests")

    suspend fun pageAfter(cursor: String?): List<User> = withContext(Dispatchers.IO) {
        var query = usersCol.orderBy(com.google.cloud.firestore.FieldPath.documentId()).limit(30)
        if (cursor != null) query = query.startAfter(cursor)
        query.get().get().documents.map { User.fromMap(it.data, it.id) }
    }

    suspend fun createUser(user: User): User = withContext(Dispatchers.IO) {
        db.runTransaction {tx ->
            check(!tx.get(db.collection("account_deletions").document(user.uid)).get().exists()) {"Account deletion pending"}
            val ref=usersCol.document(user.uid)
            check(!tx.get(ref).get().exists()) {"Profile already exists"}
            tx.set(ref,user.toMap())
        }.get()
        user.copy(createdAt = Timestamp.now())
    }

    suspend fun getUser(uid: String): User? = withContext(Dispatchers.IO) {
        val doc = usersCol.document(uid).get().get()
        if (!doc.exists()) null
        else User.fromMap(doc.data!!, doc.id)
    }

    suspend fun updateUser(uid: String, fields: Map<String, Any?>, validate: (User) -> Unit): Unit = withContext(Dispatchers.IO) {
        db.runTransaction {tx ->
            val ref=usersCol.document(uid)
            val user=tx.get(ref).get()
            val current = user.data ?: throw NoSuchElementException("Profile not found")
            check(current["deleting"] != true) { "Profile unavailable" }
            validate(User.fromMap(current, uid))
            if (fields.isNotEmpty()) tx.update(ref,fields)
        }.get()

    }

    // ---- Photos ----

    fun newPhotoId(): String = photosCol.document().id

    suspend fun mutatePhotos(userId: String, action: (List<UserPhoto>)->List<UserPhoto>) = withContext(Dispatchers.IO) {
        db.runTransaction { tx ->
            val owner=usersCol.document(userId)
            val user=tx.get(owner).get()
            check(user.exists() && user.getBoolean("deleting")!=true) {"Profile unavailable"}
            val old=tx.get(photosCol.whereEqualTo("userId",userId)).get().documents.map {UserPhoto.fromMap(it.data,it.id)}
            val updated=action(old)
            old.filter { photo -> updated.none { it.id == photo.id } }.forEach { tx.delete(photosCol.document(it.id)) }
            updated.forEach { tx.set(photosCol.document(it.id), it.toMap()) }
            tx.update(owner,"photoRevision",Timestamp.now())
            updated
        }.get()
    }
    suspend fun getPhoto(photoId: String): UserPhoto? = withContext(Dispatchers.IO) {
        val doc=photosCol.document(photoId).get().get()
        if(doc.exists()) UserPhoto.fromMap(doc.data!!,doc.id) else null
    }
    suspend fun getUserPhotos(userId: String): List<UserPhoto> = withContext(Dispatchers.IO) {
        photosCol.whereEqualTo("userId",userId).get().get().documents
            .map {UserPhoto.fromMap(it.data,it.id)}
            .sortedWith(compareByDescending<UserPhoto> {it.isPrimary}.thenBy {it.displayOrder}.thenBy {it.id})
    }
    suspend fun getPrimaryPhoto(userId: String): UserPhoto? = getUserPhotos(userId).firstOrNull()

    // ---- Interests ----

    suspend fun setInterests(userId: String, interests: List<String>) = withContext(Dispatchers.IO) {
        db.runTransaction {tx ->
            val owner=usersCol.document(userId)
            val user=tx.get(owner).get()
            check(user.exists() && user.getBoolean("deleting")!=true) {"Profile unavailable"}
            val existing=tx.get(interestsCol.whereEqualTo("userId",userId)).get().documents
            existing.forEach {tx.delete(it.reference)}
            interests.forEach {tx.set(interestsCol.document(),mapOf("userId" to userId,"interest" to it))}
            tx.update(owner,"interestRevision",Timestamp.now())
        }.get()
    }

    suspend fun getInterests(userId: String): List<String> = withContext(Dispatchers.IO) {
        interestsCol.whereEqualTo("userId", userId)
            .get().get()
            .documents.mapNotNull { it.getString("interest") }
    }
}
