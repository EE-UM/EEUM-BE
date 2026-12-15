package com.eeum.domain.web.dto;

import com.eeum.domain.posts.dto.response.GetMyPostResponse;

/**
 * 공개 웹 "내 사연" 목록의 한 줄. 앱 내 사연(GET /posts/my)과 같은 데이터를 쓴다.
 */
public record WebMyPostView(
    Long postId,
    String title,
    String artworkUrl,
    boolean completed,
    long commentCount
) {

    public static WebMyPostView from(GetMyPostResponse post) {
        return new WebMyPostView(
            post.postId(),
            post.title(),
            WebPostView.upscaleArtwork(post.artworkUrl()),
            Boolean.TRUE.equals(post.isCompleted()),
            post.currentPlaylistCount() == null ? 0 : post.currentPlaylistCount()
        );
    }
}
