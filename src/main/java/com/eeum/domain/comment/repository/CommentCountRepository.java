package com.eeum.domain.comment.repository;

import com.eeum.domain.comment.entity.CommentCount;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CommentCountRepository extends JpaRepository<CommentCount, Long> {

    @Query(
        value = "update comment_count set comment_count = comment_count + 1 "
            + "where post_id = :postId and comment_count < comment_count_limit ",
        nativeQuery = true
    )
    @Modifying
    int increase(@Param("postId") Long postId);

    @Query(
        value = "update comment_count set comment_count = comment_count - 1 "
            + "where post_id = :postId and comment_count > 0 ",
        nativeQuery = true
    )
    @Modifying
    int decrease(@Param("postId") Long postId);

    /**
     * 현재 댓글 수를 DB 에서 직접 읽는다. {@link #increase} 는 영속성 컨텍스트를 거치지 않으므로, 같은 트랜잭션에서 엔티티를 다시 조회하면 증가 전 값이
     * 그대로 반환된다.
     */
    @Query("select c.commentCount from CommentCount c where c.postId = :postId")
    Optional<Long> findCurrentCount(@Param("postId") Long postId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CommentCount> findLockedByPostId(Long postId);

    Optional<CommentCount> findByPostId(Long aLong);
}
