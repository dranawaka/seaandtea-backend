package com.seaandtea.service;

import com.seaandtea.dto.*;
import com.seaandtea.entity.NewsPost;
import com.seaandtea.entity.NewsPostComment;
import com.seaandtea.entity.NewsPostLike;
import com.seaandtea.entity.User;
import com.seaandtea.entity.User.UserRole;
import com.seaandtea.exception.ResourceNotFoundException;
import com.seaandtea.repository.NewsPostCommentRepository;
import com.seaandtea.repository.NewsPostLikeRepository;
import com.seaandtea.repository.NewsPostRepository;
import com.seaandtea.repository.PageViewDailyRepository;
import com.seaandtea.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class NewsPostService {

    private static final int BODY_SUMMARY_MAX_LENGTH = 200;

    private final NewsPostRepository newsPostRepository;
    private final NewsPostLikeRepository likeRepository;
    private final NewsPostCommentRepository commentRepository;
    private final UserRepository userRepository;
    private final PageViewDailyRepository pageViews;

    @Transactional
    public NewsPostResponse createPost(NewsPostCreateRequest request, String authorEmail) {
        User author = userRepository.findByEmail(authorEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        String body = sanitizeBody(request.getBody());
        String cover = normalizeCover(request.getCoverImageUrl());
        if (cover == null) {
            cover = ArticleHtmlSanitizer.firstImageSrc(body);
        }
        NewsPost post = NewsPost.builder()
                .title(request.getTitle().trim())
                .body(body)
                .excerpt(normalizeExcerpt(request.getExcerpt()))
                .coverImageUrl(cover)
                .author(author)
                .authorName(normalizeAuthorName(request.getAuthorName()))
                .authorImageUrl(normalizeHttpUrl(request.getAuthorImageUrl(), "Author image"))
                .isPublished(request.getIsPublished() != null ? request.getIsPublished() : true)
                .build();
        post = newsPostRepository.save(post);
        log.info("News post created: id={} by {}", post.getId(), authorEmail);
        return toPostResponse(post, null);
    }

    @Transactional
    public NewsPostResponse updatePost(Long id, NewsPostUpdateRequest request) {
        NewsPost post = newsPostRepository.findByIdWithAuthor(id)
                .orElseThrow(() -> new ResourceNotFoundException("NewsPost", id));
        if (request.getTitle() != null && !request.getTitle().isBlank()) {
            post.setTitle(request.getTitle().trim());
        }
        if (request.getBody() != null) {
            post.setBody(sanitizeBody(request.getBody()));
        }
        if (request.getExcerpt() != null) {
            post.setExcerpt(normalizeExcerpt(request.getExcerpt()));
        }
        if (request.getCoverImageUrl() != null) {
            post.setCoverImageUrl(normalizeCover(request.getCoverImageUrl()));
        }
        if (request.getAuthorName() != null) {
            post.setAuthorName(normalizeAuthorName(request.getAuthorName()));
        }
        if (request.getAuthorImageUrl() != null) {
            post.setAuthorImageUrl(normalizeHttpUrl(request.getAuthorImageUrl(), "Author image"));
        }
        if (request.getIsPublished() != null) {
            post.setIsPublished(request.getIsPublished());
        }
        post = newsPostRepository.save(post);
        log.info("News post updated: id={}", id);
        return toPostResponse(post, null);
    }

    @Transactional
    public void deletePost(Long id) {
        if (!newsPostRepository.existsById(id)) {
            throw new ResourceNotFoundException("NewsPost", id);
        }
        likeRepository.deleteByPostId(id);
        commentRepository.deleteByPostId(id);
        newsPostRepository.deleteById(id);
        log.info("News post deleted: id={}", id);
    }

    public Page<NewsPostListResponse> getPublishedPosts(Pageable pageable, Long currentUserId) {
        return newsPostRepository.findPublishedOrderByCreatedAtDesc(pageable)
                .map(p -> toListResponse(p, currentUserId));
    }

    public Page<NewsPostListResponse> getAllPostsAdmin(Pageable pageable) {
        return newsPostRepository.findAllOrderByCreatedAtDesc(pageable)
                .map(p -> toListResponse(p, null));
    }

    public NewsPostResponse getPostById(Long id, Long currentUserId, boolean isAdmin) {
        NewsPost post = newsPostRepository.findByIdWithAuthor(id)
                .orElseThrow(() -> new ResourceNotFoundException("NewsPost", id));
        if (Boolean.FALSE.equals(post.getIsPublished()) && !isAdmin) {
            throw new ResourceNotFoundException("NewsPost", id);
        }
        List<NewsPostComment> comments = commentRepository.findByPostIdOrderByCreatedAtAsc(id, Pageable.unpaged()).getContent();
        return toPostResponseWithComments(post, currentUserId, comments);
    }

    @Transactional
    public void likePost(Long postId, String userEmail) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        NewsPost post = newsPostRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("NewsPost", postId));
        if (likeRepository.existsByPostIdAndUserId(postId, user.getId())) {
            throw new IllegalStateException("You have already liked this post");
        }
        NewsPostLike like = NewsPostLike.builder().post(post).user(user).build();
        likeRepository.save(like);
        log.debug("Post {} liked by user {}", postId, userEmail);
    }

    @Transactional
    public void unlikePost(Long postId, String userEmail) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        NewsPostLike like = likeRepository.findByPostIdAndUserId(postId, user.getId())
                .orElseThrow(() -> new IllegalStateException("You have not liked this post"));
        likeRepository.delete(like);
        log.debug("Post {} unliked by user {}", postId, userEmail);
    }

    @Transactional
    public NewsPostCommentResponse addComment(Long postId, NewsPostCommentCreateRequest request, String userEmail) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        NewsPost post = newsPostRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("NewsPost", postId));
        if (Boolean.FALSE.equals(post.getIsPublished())) {
            throw new ResourceNotFoundException("NewsPost", postId);
        }
        NewsPostComment comment = NewsPostComment.builder()
                .post(post)
                .user(user)
                .text(request.getText())
                .build();
        comment = commentRepository.save(comment);
        log.info("Comment added to post {} by {}", postId, userEmail);
        return toCommentResponse(comment);
    }

    @Transactional
    public void deleteComment(Long postId, Long commentId, String userEmail) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        if (!commentRepository.existsByPostIdAndId(postId, commentId)) {
            throw new ResourceNotFoundException("Comment", commentId);
        }
        NewsPostComment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Comment", commentId));
        boolean isAdmin = user.getRole() == UserRole.ADMIN;
        if (!isAdmin && !comment.getUser().getId().equals(user.getId())) {
            throw new IllegalStateException("You can only delete your own comment");
        }
        commentRepository.delete(comment);
        log.info("Comment {} deleted from post {} by {}", commentId, postId, userEmail);
    }

    public Page<NewsPostCommentResponse> getComments(Long postId, Pageable pageable) {
        if (!newsPostRepository.existsById(postId)) {
            throw new ResourceNotFoundException("NewsPost", postId);
        }
        return commentRepository.findByPostIdOrderByCreatedAtAsc(postId, pageable)
                .map(this::toCommentResponse);
    }

    private String authorDisplayName(User author) {
        return author.getFirstName() + " " + author.getLastName();
    }

    private String publicAuthorName(NewsPost post) {
        if (post.getAuthorName() != null && !post.getAuthorName().isBlank()) {
            return post.getAuthorName();
        }
        return authorDisplayName(post.getAuthor());
    }

    private String sanitizeBody(String raw) {
        String body = ArticleHtmlSanitizer.sanitize(raw);
        if (!ArticleHtmlSanitizer.hasContent(body)) {
            throw new IllegalArgumentException("Article body is required");
        }
        if (ArticleHtmlSanitizer.imageCount(body) > ArticleHtmlSanitizer.MAX_IMAGES) {
            throw new IllegalArgumentException("An article can include at most " + ArticleHtmlSanitizer.MAX_IMAGES + " images");
        }
        return body;
    }

    private String normalizeExcerpt(String excerpt) {
        if (excerpt == null) return null;
        String trimmed = excerpt.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String normalizeAuthorName(String name) {
        if (name == null) return null;
        String trimmed = name.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String normalizeCover(String cover) {
        return normalizeHttpUrl(cover, "Cover image");
    }

    private String normalizeHttpUrl(String url, String label) {
        if (url == null) return null;
        String trimmed = url.trim();
        if (trimmed.isEmpty()) return null;
        String lower = trimmed.toLowerCase();
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            throw new IllegalArgumentException(label + " must be an http or https URL");
        }
        return trimmed;
    }

    private String bodySummary(NewsPost post) {
        String source = post.getExcerpt();
        if (source == null || source.isBlank()) {
            source = ArticleHtmlSanitizer.toPlainText(post.getBody());
        }
        if (source == null) return "";
        if (source.length() <= BODY_SUMMARY_MAX_LENGTH) return source;
        return source.substring(0, BODY_SUMMARY_MAX_LENGTH) + "...";
    }

    private long viewCount(Long postId) {
        return pageViews.sumByPageTypeAndPageId("ARTICLE", postId);
    }

    private boolean isLikedByUser(Long postId, Long userId) {
        return userId != null && likeRepository.existsByPostIdAndUserId(postId, userId);
    }

    private NewsPostListResponse toListResponse(NewsPost post, Long currentUserId) {
        long likeCount = likeRepository.countByPostId(post.getId());
        long commentCount = commentRepository.countByPostId(post.getId());
        return NewsPostListResponse.builder()
                .id(post.getId())
                .title(post.getTitle())
                .bodySummary(bodySummary(post))
                .excerpt(post.getExcerpt())
                .coverImageUrl(post.getCoverImageUrl())
                .authorId(post.getAuthor().getId())
                .authorName(post.getAuthorName())
                .authorImageUrl(post.getAuthorImageUrl())
                .authorDisplayName(publicAuthorName(post))
                .isPublished(Boolean.TRUE.equals(post.getIsPublished()))
                .createdAt(post.getCreatedAt())
                .likeCount(likeCount)
                .commentCount(commentCount)
                .viewCount(viewCount(post.getId()))
                .likedByCurrentUser(isLikedByUser(post.getId(), currentUserId))
                .build();
    }

    private NewsPostResponse toPostResponse(NewsPost post, Long currentUserId) {
        long likeCount = likeRepository.countByPostId(post.getId());
        long commentCount = commentRepository.countByPostId(post.getId());
        return NewsPostResponse.builder()
                .id(post.getId())
                .title(post.getTitle())
                .body(post.getBody())
                .excerpt(post.getExcerpt())
                .coverImageUrl(post.getCoverImageUrl())
                .authorId(post.getAuthor().getId())
                .authorName(post.getAuthorName())
                .authorImageUrl(post.getAuthorImageUrl())
                .authorDisplayName(publicAuthorName(post))
                .isPublished(Boolean.TRUE.equals(post.getIsPublished()))
                .createdAt(post.getCreatedAt())
                .updatedAt(post.getUpdatedAt())
                .likeCount(likeCount)
                .commentCount(commentCount)
                .viewCount(viewCount(post.getId()))
                .likedByCurrentUser(isLikedByUser(post.getId(), currentUserId))
                .comments(null)
                .build();
    }

    private NewsPostResponse toPostResponseWithComments(NewsPost post, Long currentUserId, List<NewsPostComment> comments) {
        NewsPostResponse resp = toPostResponse(post, currentUserId);
        resp.setComments(comments.stream().map(this::toCommentResponse).collect(Collectors.toList()));
        return resp;
    }

    private NewsPostCommentResponse toCommentResponse(NewsPostComment c) {
        return NewsPostCommentResponse.builder()
                .id(c.getId())
                .postId(c.getPost().getId())
                .userId(c.getUser().getId())
                .userDisplayName(authorDisplayName(c.getUser()))
                .text(c.getText())
                .createdAt(c.getCreatedAt())
                .build();
    }
}
