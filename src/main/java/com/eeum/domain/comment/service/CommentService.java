package com.eeum.domain.comment.service;

import com.eeum.domain.comment.dto.request.CommentCreateRequest;
import com.eeum.domain.comment.dto.response.CommentResponse;
import com.eeum.domain.comment.entity.Album;
import com.eeum.domain.comment.entity.Comment;
import com.eeum.domain.comment.entity.CommentCount;
import com.eeum.domain.comment.event.CommentLimitReachedEvent;
import com.eeum.domain.comment.event.FirstCommentCreatedEvent;
import com.eeum.domain.comment.event.HalfCommentReachedEvent;
import com.eeum.domain.comment.exception.AlreadyFinishedPostException;
import com.eeum.domain.comment.exception.DuplicateMusicException;
import com.eeum.domain.comment.producer.CommentPublisher;
import com.eeum.domain.comment.repository.CommentCountRepository;
import com.eeum.domain.comment.repository.CommentRepository;
import com.eeum.domain.posts.entity.Posts;
import com.eeum.domain.posts.repository.PostsRandomShakeRepository;
import com.eeum.domain.posts.repository.PostsRepository;
import com.eeum.domain.user.entity.User;
import com.eeum.domain.user.repository.UserRepository;
import com.eeum.global.analytics.AnalyticsPublisher;
import com.eeum.global.securitycore.token.UserPrincipal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class CommentService {

    private final CommentRepository commentRepository;
    private final CommentCountRepository commentCountRepository;
    private final PostsRepository postsRepository;
    private final UserRepository userRepository;

    private final CommentPublisher commentPublisher;
    private final PostsRandomShakeRepository postsRandomShakeRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final AnalyticsPublisher analyticsPublisher;

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CommentResponse create(UserPrincipal userPrincipal, CommentCreateRequest request) {
        CommentCount commentCount = commentCountRepository.findByPostId(request.postId())
            .orElseThrow(() -> new IllegalArgumentException("Can't find CommentCount Entity."));
        Posts postForValidate = postsRepository.findById(request.postId())
            .orElseThrow(() -> new IllegalArgumentException("Can't find Post Entity."));
        validatePostAvailableStatus(commentCount, postForValidate);
        validateDuplicateMusic(request, postForValidate);

        int isIncreased = commentCountRepository.increase(request.postId());
        if (isIncreased == 0) {
            throw new AlreadyFinishedPostException("This post reached limit count.");
        }
        Comment comment = createComment(userPrincipal, request);
        commentRepository.save(comment);

        // 증가 UPDATE 의 행 잠금이 커밋까지 유지되므로, 여기서 읽은 값은 이 댓글이 만든 댓글 수다
        long increasedCount = commentCountRepository.findCurrentCount(request.postId())
            .orElseThrow(() -> new IllegalArgumentException("Can't find CommentCount Entity."));
        CommentCount increased = CommentCount.of(request.postId(), increasedCount,
            commentCount.getCommentCountLimit());

        publishPushAlarmEvent(userPrincipal, increased, postForValidate);
        analyticsPublisher.commentCreated(userPrincipal.getId(), request.postId(), increasedCount,
            userPrincipal.getId().equals(postForValidate.getUserId()));

        if (increased.hitLimit()) {
            postForValidate.updateIsCompleted();
            analyticsPublisher.postCompleted(postForValidate.getUserId(), request.postId(), true);
            TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        // 완성된 사연은 흔들기·웹 랜덤 풀에서 뺀다
                        postsRandomShakeRepository.removeCandidate(
                            String.valueOf(postForValidate.getId()));
                        commentPublisher.sendCompletedPost(postForValidate.getId());
                    }
                });
        }
        String nickname = userRepository.findById(userPrincipal.getId())
            .map(User::getNickname)
            .orElse(null);
        return CommentResponse.from(comment, nickname);
    }

    public List<CommentResponse> readAllCommentsOfPost(Long postId, Long currentUserId) {
        List<Comment> comments = commentRepository.findAllByPostsId(postId, currentUserId);
        Map<Long, String> nicknameByUserId = resolveNicknames(
            comments.stream().map(Comment::getUserId).toList());

        List<CommentResponse> commentResponseList = comments.stream()
            .map(
                comment -> CommentResponse.from(comment, nicknameByUserId.get(comment.getUserId())))
            .toList();
        return commentResponseList;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void delete(Long userId, Long commentId) {
        commentRepository.findByIdAndUserId(userId, commentId).ifPresent(comment -> {
            commentRepository.softDelete(commentId);

            CommentCount commentCount = commentCountRepository.findById(comment.getPostId())
                .orElseThrow(
                    () -> new IllegalArgumentException("Can not find CommentCount Entity."));

            commentCountRepository.decrease(commentCount.getPostId());
        });
    }

    /**
     * 작성자가 아닌 사용자의 댓글로 첫 댓글·절반·목표 달성 시점에 도달하면 알림 이벤트를 발행한다. 절반은 목표치의 올림이며, 첫 댓글(1개)이나 목표 달성과 겹치는 작은
     * 목표치에서는 보내지 않는다. 목표치가 1이면 목표 달성 알림만 보낸다.
     */
    private void publishPushAlarmEvent(UserPrincipal userPrincipal, CommentCount commentCount,
        Posts post) {
        if (post.getUserId().equals(userPrincipal.getId())) {
            return;
        }
        long count = commentCount.getCommentCount();
        long half = commentCount.halfOfLimit();
        if (count == 1L && !commentCount.hitLimit()) {
            eventPublisher.publishEvent(new FirstCommentCreatedEvent(
                post.getId(), post.getUserId(), post.getTitle()));
        }
        if (count == half && half > 1L && !commentCount.hitLimit()) {
            eventPublisher.publishEvent(new HalfCommentReachedEvent(
                post.getId(), post.getUserId(), post.getTitle()));
        }
        if (commentCount.hitLimit()) {
            eventPublisher.publishEvent(new CommentLimitReachedEvent(
                post.getId(), post.getUserId(), post.getTitle()));
        }
    }

    private Map<Long, String> resolveNicknames(List<Long> userIds) {
        List<Long> distinctUserIds = userIds.stream().distinct().toList();
        return userRepository.findAllById(distinctUserIds).stream()
            .collect(Collectors.toMap(User::getId, User::getNickname));
    }

    private static void validateDuplicateMusic(CommentCreateRequest request,
        Posts postForValidate) {
        if (postForValidate.getAlbum().getAlbumName().equals(request.albumName())
            && postForValidate.getAlbum().getArtistName().equals(request.artistName())) {
            throw new DuplicateMusicException(
                "The music used in the comment cannot be the same as the music used in the post.");
        }
    }

    private static Comment createComment(UserPrincipal userPrincipal,
        CommentCreateRequest request) {
        Album album = Album.of(request.albumName(), request.songName(), request.artistName(),
            request.artworkUrl(), request.appleMusicUrl());

        return Comment.of(request.content(), request.postId(), userPrincipal.getId(),
            userPrincipal.getUsername(), album);
    }

    private static void validatePostAvailableStatus(CommentCount commentCount,
        Posts postForValidate) {
        if (commentCount.getCommentCount() >= commentCount.getCommentCountLimit()) {
            throw new AlreadyFinishedPostException("comment_limit_reached.");
        }
        if (postForValidate.getIsCompleted()) {
            throw new AlreadyFinishedPostException("post_completed.");
        }
    }
}
