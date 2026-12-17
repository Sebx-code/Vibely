package com.sebxcode.vibely.server.repositories

import com.google.cloud.Timestamp
import com.sebxcode.vibely.server.config.FirebaseService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.server.models.User
import com.sebxcode.vibely.server.models.UserPhoto

class UserRepository {

    private val db get() = FirebaseService.firestore
    private val usersCol get() = db.collection("users")
    private val photosCol get() = db.collection("user_photos")
    private val interestsCol get() = db.collection("user_interests")

    // ---- Users ----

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

    suspend fun updateUser(uid: String, fields: Map<String, Any?>): Boolean = withContext(Dispatchers.IO) {
        if (fields.isEmpty()) return@withContext false
        db.runTransaction {tx ->
            val ref=usersCol.document(uid)
            val user=tx.get(ref).get()
            check(user.exists() && user.getBoolean("deleting")!=true) {"Profile unavailable"}
            tx.update(ref,fields)
        }.get()
        true
    }

    suspend fun deleteUser(uid: String) = withContext(Dispatchers.IO) {
        usersCol.document(uid).delete().get()
    }

    // ---- Photos ----

    fun newPhotoId(): String = photosCol.document().id

    private suspend fun mutatePhotos(userId: String, action: (List<UserPhoto>)->List<UserPhoto>) = withContext(Dispatchers.IO) {
        db.runTransaction { tx ->
            val owner=usersCol.document(userId)
            val user=tx.get(owner).get()
            check(user.exists() && user.getBoolean("deleting")!=true) {"Profile unavailable"}
            val old=tx.get(photosCol.whereEqualTo("userId",userId)).get().documents.map {UserPhoto.fromMap(it.data,it.id)}
            val updated=action(old)
            check(updated.size<=6) {"Maximum 6 photos"}
            val primary=updated.firstOrNull {it.isPrimary}?.id ?: updated.minByOrNull {it.displayOrder}?.id
            old.filter {photo -> updated.none {it.id==photo.id}}.forEach {tx.delete(photosCol.document(it.id))}
            val normalized=updated.map {it.copy(isPrimary=it.id==primary)}
            normalized.forEach {tx.set(photosCol.document(it.id),it.toMap())}
            tx.update(owner,"photoRevision",Timestamp.now())
            normalized
        }.get()
    }
    suspend fun addPhoto(photo: UserPhoto): UserPhoto = addPhotoWithId(newPhotoId(),photo)
    suspend fun addPhotoWithId(photoId: String, photo: UserPhoto): UserPhoto {
        val added=photo.copy(id=photoId)
        val result=mutatePhotos(photo.userId) {old ->
            old.map {if(photo.isPrimary) it.copy(isPrimary=false) else it}+added
        }
        return result.first {it.id==photoId}
    }
    suspend fun setPrimaryPhoto(userId: String, photoId: String) {
        mutatePhotos(userId) {old ->
            require(old.any {it.id==photoId}) {"Photo not found"}
            old.map {it.copy(isPrimary=it.id==photoId)}
        }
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
    suspend fun deletePhoto(photoId: String) {
        val photo=getPhoto(photoId) ?: return
        mutatePhotos(photo.userId) {old -> old.filterNot {it.id==photoId}}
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
