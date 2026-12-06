package com.bghitech.momenta.feature.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bghitech.momenta.core.common.AppResult
import com.bghitech.momenta.core.util.AppDateUtils
import com.bghitech.momenta.domain.model.Comment
import com.bghitech.momenta.domain.model.Post
import com.bghitech.momenta.domain.model.User
import com.bghitech.momenta.domain.repository.FeedRepository
import com.bghitech.momenta.domain.repository.PostRepository
import com.bghitech.momenta.domain.repository.ProfileRepository
import com.bghitech.momenta.domain.usecase.GetTodayFeedUseCase
import com.bghitech.momenta.domain.usecase.LikePostUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FeedUiState(
    val isLoading: Boolean = false,
    val items: List<Post> = emptyList(),
    val isLoadingMore: Boolean = false,
    val isOffline: Boolean = false,
    val error: String? = null,
    val commentsPost: Post? = null,
    val comments: List<Comment> = emptyList(),
    val isCommentsLoading: Boolean = false,
    val commentsError: String? = null,
    val suggestedUsers: List<User> = emptyList()
)

@HiltViewModel
class FeedViewModel @Inject constructor(
    private val getTodayFeedUseCase: GetTodayFeedUseCase,
    private val likePostUseCase: LikePostUseCase,
    private val feedRepository: FeedRepository,
    private val postRepository: PostRepository,
    private val profileRepository: ProfileRepository
) : ViewModel() {

    private val _state = MutableStateFlow(FeedUiState())
    val state = _state.asStateFlow()
    private val likesInFlight = mutableSetOf<String>()
    private val _likeErrors = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val likeErrors = _likeErrors.asSharedFlow()
    private var syncJob: Job? = null
    private var pageJob: Job? = null
    private var commentsJob: Job? = null
    private var commentsGeneration = 0
    private var feedObservationJob: Job? = null
    private var observedDate: String? = null
    private var lastSuccessfulSyncAt: Long = 0L

    init {
        observeFeedStore()
        loadFeed()
        loadUserSuggestions()
    }

    fun loadFeed(force: Boolean = false, showLoading: Boolean = true) {
        if (syncJob?.isActive == true && !force) return
        syncJob?.cancel()
        pageJob?.cancel()
        _state.value = _state.value.copy(isLoadingMore = false)
        syncJob = viewModelScope.launch { syncFeed(showLoading) }
    }

    fun refresh() {
        observeFeedStore()
        loadFeed(force = true)
        loadUserSuggestions()
    }

    fun onScreenResumed() {
        val dateChanged = observedDate != AppDateUtils.todayKey()
        observeFeedStore()
        if (syncJob?.isActive == true) return

        val stale = monotonicTimeMillis() - lastSuccessfulSyncAt >= RESUME_SYNC_INTERVAL_MS
        if (dateChanged || stale) {
            loadFeed(force = true, showLoading = dateChanged || _state.value.items.isEmpty())
        }
    }

    fun loadMore() {
        if (syncJob?.isActive == true || pageJob?.isActive == true) return
        pageJob = viewModelScope.launch {
            val cursor = getTodayFeedUseCase.getNextCursor() ?: return@launch
            _state.value = _state.value.copy(isLoadingMore = true)
            when (getTodayFeedUseCase(cursor = cursor)) {
                is AppResult.Success -> _state.value = _state.value.copy(isLoadingMore = false)
                is AppResult.Error -> _state.value = _state.value.copy(isLoadingMore = false)
            }
        }
    }

    fun setLike(postId: String, liked: Boolean): Boolean {
        val post = _state.value.items.firstOrNull { it.id == postId } ?: return false
        if (post.syncState == "pending" || post.isLiked == liked || !likesInFlight.add(postId)) {
            return false
        }
        val delta = if (liked) 1 else -1
        viewModelScope.launch {
            try {
                feedRepository.updateCachedLike(postId, liked, (post.likesCount + delta).coerceAtLeast(0))
                if (likePostUseCase(postId, liked) is AppResult.Error) {
                    feedRepository.updateCachedLike(postId, post.isLiked, post.likesCount)
                    _likeErrors.tryEmit(Unit)
                } else if (post.isMine) {
                    adjustCachedProfileLikes(delta)
                }
            } finally {
                likesInFlight.remove(postId)
            }
        }
        return true
    }

    fun toggleBookmark(postId: String, currentlyBookmarked: Boolean) {
        viewModelScope.launch {
            val oldPost = _state.value.items.firstOrNull { it.id == postId } ?: return@launch
            if (oldPost.syncState == "pending") return@launch
            val optimisticPost = oldPost.copy(
                isBookmarked = !currentlyBookmarked,
                bookmarkedAt = if (currentlyBookmarked) null else AppDateUtils.nowIsoUtc()
            )
            feedRepository.updateCachedPost(optimisticPost)
            val result = if (currentlyBookmarked) {
                postRepository.unbookmarkPost(postId)
            } else {
                postRepository.bookmarkPost(postId)
            }
            if (result is AppResult.Error) {
                feedRepository.updateCachedPost(oldPost)
                _state.value = _state.value.copy(error = "Не удалось обновить избранное")
            }
        }
    }

    fun reportPost(postId: String) {
        viewModelScope.launch {
            if (_state.value.items.firstOrNull { it.id == postId }?.syncState == "pending") return@launch
            postRepository.reportPost(postId, "inappropriate")
        }
    }

    fun deletePost(postId: String) {
        viewModelScope.launch {
            val deletedPost = _state.value.items.firstOrNull { it.id == postId }
            when (postRepository.deletePost(postId)) {
                is AppResult.Success -> {
                    feedRepository.removeLocalPost(postId)
                    if (deletedPost?.isMine == true) {
                        removePostFromCachedProfile(deletedPost)
                    }
                }
                is AppResult.Error -> {
                    _state.value = _state.value.copy(error = "Не удалось удалить момент")
                }
            }
        }
    }

    fun openComments(post: Post) {
        if (post.syncState == "pending") return
        commentsJob?.cancel()
        commentsGeneration++
        _state.value = _state.value.copy(
            commentsPost = post,
            comments = emptyList(),
            isCommentsLoading = true,
            commentsError = null
        )
        commentsJob = viewModelScope.launch {
            when (val result = postRepository.getComments(post.id)) {
                is AppResult.Success -> {
                    _state.value = _state.value.copy(
                        comments = result.data,
                        isCommentsLoading = false
                    )
                }
                is AppResult.Error -> {
                    _state.value = _state.value.copy(
                        isCommentsLoading = false,
                        commentsError = "Не удалось загрузить комментарии"
                    )
                }
            }
        }
    }

    fun closeComments() {
        commentsJob?.cancel()
        commentsGeneration++
        _state.value = _state.value.copy(
            commentsPost = null, comments = emptyList(), commentsError = null, isCommentsLoading = false
        )
    }

    fun createComment(text: String) {
        val post = _state.value.commentsPost ?: return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val generation = commentsGeneration
        viewModelScope.launch {
            when (val result = postRepository.createComment(post.id, trimmed)) {
                is AppResult.Success -> {
                    val count = feedRepository.adjustCachedComments(post.id, 1)
                    if (generation != commentsGeneration) return@launch
                    _state.value = _state.value.copy(
                        comments = (_state.value.comments + result.data).distinctBy { it.id },
                        commentsPost = count?.let { post.copy(commentsCount = it) } ?: post,
                        commentsError = null
                    )
                }
                is AppResult.Error -> {
                    if (generation != commentsGeneration) return@launch
                    _state.value = _state.value.copy(commentsError = "Не удалось отправить комментарий")
                }
            }
        }
    }

    fun deleteComment(commentId: String) {
        val post = _state.value.commentsPost ?: return
        val generation = commentsGeneration
        viewModelScope.launch {
            when (postRepository.deleteComment(post.id, commentId)) {
                is AppResult.Success -> {
                    val count = feedRepository.adjustCachedComments(post.id, -1)
                    if (generation != commentsGeneration) return@launch
                    _state.value = _state.value.copy(
                        comments = _state.value.comments.filterNot { it.id == commentId },
                        commentsPost = count?.let { post.copy(commentsCount = it) } ?: post,
                        commentsError = null
                    )
                }
                is AppResult.Error -> {
                    if (generation != commentsGeneration) return@launch
                    _state.value = _state.value.copy(commentsError = "Не удалось удалить комментарий")
                }
            }
        }
    }

    private fun observeFeedStore() {
        val today = AppDateUtils.todayKey()
        if (observedDate == today && feedObservationJob?.isActive == true) return
        observedDate = today
        feedObservationJob?.cancel()
        _state.value = _state.value.copy(
            items = emptyList(),
            isOffline = false,
            error = null
        )
        feedObservationJob = viewModelScope.launch {
            feedRepository.observeTodayFeed().collect { posts ->
                _state.value = _state.value.copy(
                    items = posts,
                    error = if (posts.isNotEmpty()) null else _state.value.error
                )
            }
        }
    }

    private suspend fun syncFeed(showLoading: Boolean) {
        if (showLoading) {
            _state.value = _state.value.copy(isLoading = true, error = null)
        }
        when (getTodayFeedUseCase()) {
            is AppResult.Success -> {
                lastSuccessfulSyncAt = monotonicTimeMillis()
                _state.value = _state.value.copy(isLoading = false, isOffline = false, error = null)
            }
            is AppResult.Error -> {
                val hasCached = _state.value.items.isNotEmpty()
                _state.value = _state.value.copy(
                    isLoading = false,
                    isOffline = true,
                    error = if (hasCached) null else "Не удалось загрузить ленту"
                )
            }
        }
    }

    private companion object {
        const val RESUME_SYNC_INTERVAL_MS = 60_000L

        fun monotonicTimeMillis(): Long = System.nanoTime() / 1_000_000L
    }

    private fun loadUserSuggestions() {
        viewModelScope.launch {
            when (val result = feedRepository.getUserSuggestions()) {
                is AppResult.Success -> {
                    _state.value = _state.value.copy(
                        suggestedUsers = result.data.distinctBy { it.username }.take(20)
                    )
                }
                is AppResult.Error -> Unit
            }
        }
    }

    private suspend fun adjustCachedProfileLikes(delta: Int) {
        val cachedProfile = profileRepository.getCachedProfile() ?: return
        profileRepository.cacheProfile(
            cachedProfile.copy(likesCount = (cachedProfile.likesCount + delta).coerceAtLeast(0))
        )
    }

    private suspend fun removePostFromCachedProfile(post: Post) {
        val cachedProfile = profileRepository.getCachedProfile() ?: return
        profileRepository.cacheProfile(
            cachedProfile.copy(
                momentsCount = (cachedProfile.momentsCount - 1).coerceAtLeast(0),
                likesCount = (cachedProfile.likesCount - post.likesCount).coerceAtLeast(0),
                recentPosts = cachedProfile.recentPosts.filterNot { it.id == post.id }
            )
        )
    }
}
