package com.bghitech.momenta.data.repository

import com.bghitech.momenta.core.common.AppResult
import com.bghitech.momenta.core.common.safeApiCall
import com.bghitech.momenta.core.datastore.TokenStore
import com.bghitech.momenta.data.local.dao.PostDao
import com.bghitech.momenta.data.mapper.*
import com.bghitech.momenta.data.remote.MomentaApi
import com.bghitech.momenta.core.util.AppDateUtils
import com.bghitech.momenta.domain.model.Post
import com.bghitech.momenta.domain.model.User
import com.bghitech.momenta.domain.repository.FeedRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

@Singleton
class FeedRepositoryImpl @Inject constructor(
    private val api: MomentaApi,
    private val postDao: PostDao,
    private val tokenStore: TokenStore
) : FeedRepository {

    private var nextCursor: String? = null

    override fun observeTodayFeed(): Flow<List<Post>> {
        val accountId = accountId() ?: return flowOf(emptyList())
        return postDao.observePostsByChallengeDate(accountId, AppDateUtils.todayKey())
            .map { entities -> entities.map { it.toDomain() }.todayOnly() }
    }

    override fun observeBookmarks(): Flow<List<Post>> {
        val accountId = accountId() ?: return flowOf(emptyList())
        return postDao.observeBookmarks(accountId).map { entities -> entities.map { it.toDomain() } }
    }

    override suspend fun getTodayFeed(cursor: String?, limit: Int): AppResult<List<Post>> {
        val accountId = accountId()
        val date = AppDateUtils.todayKey()
        return safeApiCall {
            val response = api.getTodayFeed(cursor, limit)
            val posts = response.items.map { it.toDomain() }.filter { it.challengeDate == date }
            if (accountId != null && accountId == accountId() && date == AppDateUtils.todayKey()) {
                val entities = posts.map { it.toCachedEntity(accountId) }
                if (cursor == null) {
                    postDao.replaceRemotePosts(accountId, date, entities)
                } else {
                    postDao.insertPosts(entities)
                }
                nextCursor = response.nextCursor
            }
            posts
        }
    }

    override suspend fun getBestMoment(): AppResult<Post?> =
        safeApiCall {
            api.getBestMoment().post?.toDomain()?.takeIf {
                it.challengeDate == AppDateUtils.todayKey()
            }
        }

    override suspend fun getNextCursor(): String? = nextCursor

    override suspend fun getCachedFeed(): List<Post> {
        val accountId = accountId() ?: return emptyList()
        return postDao.getPostsByChallengeDate(accountId, AppDateUtils.todayKey()).map { it.toDomain() }.todayOnly()
    }

    override suspend fun cacheFeed(posts: List<Post>) {
        val accountId = accountId() ?: return
        postDao.insertPosts(posts.todayOnly().map { it.toCachedEntity(accountId) })
    }

    override suspend fun replaceCachedFeed(posts: List<Post>) {
        val accountId = accountId() ?: return
        val today = AppDateUtils.todayKey()
        postDao.replaceRemotePosts(accountId, today, posts.todayOnly().map { it.toCachedEntity(accountId) })
    }

    override suspend fun upsertLocalPost(post: Post) {
        val accountId = accountId() ?: return
        postDao.insertPost(post.toCachedEntity(accountId).copy(syncState = "pending"))
    }

    override suspend fun replaceLocalPost(localId: String, post: Post) {
        val accountId = accountId() ?: return
        postDao.replacePostId(accountId, localId, post.toCachedEntity(accountId).copy(syncState = "uploaded"))
    }

    override suspend fun removeLocalPost(postId: String) {
        val accountId = accountId() ?: return
        postDao.deleteById(accountId, postId)
    }

    override suspend fun updateCachedPost(post: Post) {
        val accountId = accountId() ?: return
        postDao.insertPost(post.toCachedEntity(accountId))
    }

    override suspend fun updateCachedLike(postId: String, liked: Boolean, count: Int) {
        val accountId = accountId() ?: return
        postDao.updateLike(accountId, postId, liked, count)
    }

    override suspend fun adjustCachedComments(postId: String, delta: Int): Int? {
        val accountId = accountId() ?: return null
        return postDao.adjustComments(accountId, postId, delta)
    }

    override suspend fun syncBookmarks(cursor: String?): AppResult<String?> = safeApiCall {
        val response = api.getBookmarks(cursor = cursor, limit = 30)
        val posts = response.items.map { it.toDomain() }
        accountId()?.let { accountId ->
            val entities = posts.map { it.toCachedEntity(accountId) }
            if (cursor == null) {
                postDao.replaceBookmarks(accountId, entities)
            } else {
                postDao.insertPosts(entities)
            }
        }
        response.nextCursor
    }

    override suspend fun getUserSuggestions(): AppResult<List<User>> =
        safeApiCall { api.getUserSuggestions().items.map { it.toDomain() } }

    private fun List<Post>.todayOnly(): List<Post> {
        val today = AppDateUtils.todayKey()
        return filter { it.challengeDate == today }
    }

    private fun accountId(): String? = tokenStore.getUserIdSync()?.takeIf { it.isNotBlank() }

}
