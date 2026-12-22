package com.eeum.domain.comment.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CommentCountTest {

    @Test
    @DisplayName("댓글 수가 한도와 같으면 hitLimit 은 true")
    void hitLimit_returnsTrue_whenAtLimit() {
        CommentCount commentCount = CommentCount.of(1L, 5L, 5L);

        assertThat(commentCount.hitLimit()).isTrue();
    }

    @Test
    @DisplayName("댓글 수가 한도 미만이면 hitLimit 은 false")
    void hitLimit_returnsFalse_whenBelowLimit() {
        CommentCount commentCount = CommentCount.of(1L, 3L, 5L);

        assertThat(commentCount.hitLimit()).isFalse();
    }
}
