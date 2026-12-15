package com.eeum.domain.web.dto;

import com.eeum.domain.comment.dto.response.CommentResponse;
import com.eeum.domain.comment.entity.Comment;
import com.eeum.domain.posts.dto.response.PostsReadResponse;
import com.eeum.domain.posts.entity.Album;
import com.eeum.domain.posts.entity.Posts;
import java.util.List;

/**
 * 공개 웹 페이지용 게시글 뷰. 비로그인 외부 노출이므로 작성자 id·닉네임 등 사용자 식별 정보는 담지 않는다.
 * {@code mine} 은 현재 방문자가 작성자인지만 알려 준다 (본인 사연 완성 버튼용).
 */
public record WebPostView(
    Long postId,
    String title,
    String content,
    String songName,
    String artistName,
    String artworkUrl,
    String previewUrl,
    String description,
    boolean completed,
    boolean mine,
    List<WebCommentView> comments,
    int page,
    boolean hasMore
) {

    static final int DESCRIPTION_MAX_LENGTH = 100;

    public static WebPostView from(PostsReadResponse post) {
        return from(post, false);
    }

    public static WebPostView from(PostsReadResponse post, boolean completed) {
        List<WebCommentView> comments = post.comments() == null ? List.of()
            : post.comments().stream().map(WebCommentView::from).toList();
        return new WebPostView(
            post.postId(),
            post.title(),
            post.content(),
            post.songName(),
            post.artistName(),
            upscaleArtwork(post.artworkUrl()),
            post.appleMusicUrl(),
            describe(post.content(), post.songName(), post.artistName()),
            completed,
            false,
            comments,
            1,
            false
        );
    }

    /**
     * 공개 웹 게시글 페이지용. 댓글은 한 페이지 분량만 담고, 다음 페이지가 있으면 hasMore 로 알린다.
     * viewerId 가 작성자면 mine 이 true 다 (비로그인은 null).
     */
    public static WebPostView of(Posts post, List<Comment> comments, int page, boolean hasMore,
        Long viewerId) {
        // 음악 컬럼이 모두 비어 있는 글은 Hibernate 가 @Embedded Album 을 null 로 준다 (노래 없이 보여준다)
        Album album = post.getAlbum();
        String songName = album == null ? null : album.getSongName();
        String artistName = album == null ? null : album.getArtistName();
        return new WebPostView(
            post.getId(),
            post.getTitle(),
            post.getContent(),
            songName,
            artistName,
            album == null ? null : upscaleArtwork(album.getArtworkUrl()),
            album == null ? null : album.getAppleMusicUrl(),
            describe(post.getContent(), songName, artistName),
            Boolean.TRUE.equals(post.getIsCompleted()),
            viewerId != null && viewerId.equals(post.getUserId()),
            comments.stream().map(WebCommentView::from).toList(),
            page,
            hasMore
        );
    }

    public int nextPage() {
        return page + 1;
    }

    public int previousPage() {
        return page - 1;
    }

    /**
     * Apple Music 검색 시 300x300 으로 저장한 아트워크를 히어로 영역(최대 432px)에 맞게 600x600 으로 요청한다.
     */
    public static String upscaleArtwork(String artworkUrl) {
        return artworkUrl == null ? null : artworkUrl.replace("300x300bb", "600x600bb");
    }

    /**
     * 링크 미리보기(og:description)용 한 줄 요약. 본문이 비어 있으면 곡 정보로 대신한다.
     */
    static String describe(String content, String songName, String artistName) {
        String normalized = content == null ? "" : content.replaceAll("\\s+", " ").strip();
        if (normalized.isEmpty()) {
            return songName == null ? "" : songName + (artistName == null ? "" : " - " + artistName);
        }
        if (normalized.length() <= DESCRIPTION_MAX_LENGTH) {
            return normalized;
        }
        return normalized.substring(0, DESCRIPTION_MAX_LENGTH).strip() + "…";
    }

    public record WebCommentView(
        String songName,
        String artistName,
        String artworkUrl,
        String previewUrl,
        String content
    ) {

        static WebCommentView from(CommentResponse comment) {
            return new WebCommentView(comment.songName(), comment.artistName(),
                comment.artworkUrl(), comment.appleMusicUrl(), comment.content());
        }

        static WebCommentView from(Comment comment) {
            var album = comment.getAlbum();
            if (album == null) { // 음악 없이 남긴 옛 댓글: 글만 보여준다
                return new WebCommentView(null, null, null, null, comment.getContent());
            }
            return new WebCommentView(album.getSongName(), album.getArtistName(),
                album.getArtworkUrl(), album.getAppleMusicUrl(), comment.getContent());
        }
    }
}
