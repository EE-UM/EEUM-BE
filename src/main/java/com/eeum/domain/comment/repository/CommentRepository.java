package com.eeum.domain.comment.repository;

import com.eeum.domain.comment.entity.Comment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.query.Param;

public interface CommentRepository extends JpaRepository<Comment, Long> {
    @Query(
            value = "select c.* from comments c where c.user_id = :userId and c.id = :commentId and c.deleted is null",
            nativeQuery = true
    )
    Optional<Comment> findByIdAndUserId(Long userId, Long commentId);

    @Query(
            value = "select c.* from comments c " +
                    "where c.post_id = :postId " +
                    "and c.deleted is null " +
                    "and not exists (" +
                    "select 1 from block b " +
                    "where b.blocker_user_id = :currentUserId " +
                    "and b.blocked_user_id = c.user_id " +
                    "and b.deleted is null" +
                    ") " +
                    "order by c.created_at asc",
            nativeQuery = true
    )
    List<Comment> findAllByPostsId(@Param("postId") Long postId, @Param("currentUserId") Long currentUserId);

    /**
     * 공개 웹용 댓글 한 페이지. 조건·정렬은 {@link #findAllByPostsId} 와 같고 LIMIT/OFFSET 만 더한다.
     */
    @Query(
            value = "select c.* from comments c " +
                    "where c.post_id = :postId " +
                    "and c.deleted is null " +
                    "and not exists (" +
                    "select 1 from block b " +
                    "where b.blocker_user_id = :currentUserId " +
                    "and b.blocked_user_id = c.user_id " +
                    "and b.deleted is null" +
                    ") " +
                    "order by c.created_at asc " +
                    "limit :limit offset :offset",
            nativeQuery = true
    )
    List<Comment> findPageByPostsId(@Param("postId") Long postId,
        @Param("currentUserId") Long currentUserId, @Param("limit") int limit,
        @Param("offset") int offset);

    @Modifying
    @Query(
            value = "update comments set deleted = current_timestamp(6) where id = :commentId",
            nativeQuery = true
    )
    void softDelete(@Param("commentId") Long commentId);
}
