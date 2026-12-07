package com.eeum.domain.posts.dto.response;

public record PostsCountResponse(
        long count
) {
    public static PostsCountResponse of(long count) {
        return new PostsCountResponse(count);
    }
}
