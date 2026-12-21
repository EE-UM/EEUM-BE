package com.eeum.domain.web.service;

import com.eeum.domain.campaign.entity.CampaignCard;
import com.eeum.domain.campaign.service.CampaignCardService;
import com.eeum.domain.comment.entity.Comment;
import com.eeum.domain.comment.repository.CommentRepository;
import com.eeum.domain.posts.dto.request.CreatePostRequest;
import com.eeum.domain.posts.dto.response.ShowRandomStoryOnShakeResponse;
import com.eeum.domain.posts.entity.CompletionType;
import com.eeum.domain.posts.entity.Posts;
import com.eeum.domain.posts.exception.PostsNotFoundException;
import com.eeum.domain.posts.repository.PostsRandomShakeRepository;
import com.eeum.domain.posts.repository.PostsRepository;
import com.eeum.domain.posts.service.PostsService;
import com.eeum.domain.web.dto.WebMusic;
import com.eeum.domain.web.dto.WebMyPostView;
import com.eeum.domain.web.dto.WebPostView;
import com.eeum.domain.web.dto.WebWriteForm;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class WebPostService {

    public static final int COMMENT_PAGE_SIZE = 50;
    /**
     * 피드에서 이미 본 사연으로 제외하는 최대 개수. 클라이언트는 최근 것부터 이만큼만 보낸다.
     */
    public static final int FEED_EXCLUDE_LIMIT = 100;

    private final PostsService postsService;
    private final CommentRepository commentRepository;
    private final PostsRandomShakeRepository postsRandomShakeRepository;
    private final PostsRepository postsRepository;
    private final CampaignCardService campaignCardService;

    /**
     * 연말 프로모션 카드(곡 + 한 줄)로 작성 폼을 채운다. 한 줄이 제목 길이({@link WebWriteForm#TITLE_MAX_LENGTH}) 안이면
     * 제목으로, 넘으면(카드는 70자까지) 본문으로 넣고 제목은 비워 둔다.
     */
    public Optional<WebWriteForm> draftFromCampaignCard(Long campaignCardId) {
        return campaignCardService.findVisible(campaignCardId).map(WebPostService::toDraft);
    }

    private static WebWriteForm toDraft(CampaignCard card) {
        WebMusic music = new WebMusic(card.getAlbumName(), card.getSongName(), card.getArtistName(),
            card.getArtworkUrl(), card.getPreviewMusicUrl());
        String message = card.getMessage();
        boolean fitsTitle = message.length() <= WebWriteForm.TITLE_MAX_LENGTH;
        return new WebWriteForm(fitsTitle ? message : "", fitsTitle ? "" : message, music,
            CompletionType.AUTO_COMPLETION, WebWriteForm.DEFAULT_LIMIT);
    }

    /**
     * 비로그인 방문자에게 보여줄 진행 중인 사연 하나를 고른다. 흔들기와 같은 Redis 랜덤 풀을 쓰고, 풀이 비었거나 Redis 장애면
     * DB 에서 고른다.
     */
    public Optional<Long> pickRandomPostId() {
        return postsRandomShakeRepository
            .pickRandomExcludingInOneShot(Set.of(), PostsService.MAX_SHAKE_ATTEMPTS)
            .map(ShowRandomStoryOnShakeResponse::postId)
            // 차단 목록이 없으므로 아무 사용자와도 겹치지 않는 0 을 넘긴다 (NOT IN 빈 목록 회피, PostsService 와 동일)
            .or(() -> postsRepository.findRandomActivePostExcludingUserIds(List.of(0L))
                .map(Posts::getId));
    }

    /**
     * 내가 쓴 사연 목록 (삭제된 사연 제외), 최신 글부터. 앱 내 사연과 같은 {@link PostsService#getMyPosts} 를 쓴다.
     */
    public List<WebMyPostView> myPosts(Long userId) {
        return postsService.getMyPosts(userId).getMyPostResponses().stream()
            .map(WebMyPostView::from)
            .sorted(Comparator.comparing(WebMyPostView::postId).reversed()) // TSID 는 시간순
            .toList();
    }

    /**
     * 피드에 이어 붙일 다음 사연을 고른다. 이미 본 사연({@code seenPostIds}, 최대 {@link #FEED_EXCLUDE_LIMIT}개)은 빼고,
     * 랜덤 풀에 남은 게 없거나 Redis 장애면 DB 에서 고른다. 진행 중인 사연을 모두 봤으면 비어 있다.
     */
    public Optional<Long> pickNextFeedPostId(Collection<Long> seenPostIds) {
        Set<Long> seen = seenPostIds.stream()
            .filter(Objects::nonNull)
            .limit(FEED_EXCLUDE_LIMIT)
            .collect(Collectors.toUnmodifiableSet());
        return postsRandomShakeRepository
            .pickRandomPostIdExcluding(seen, seen.size() + PostsService.MAX_SHAKE_ATTEMPTS)
            // NOT IN 빈 목록 회피: 존재하지 않는 0 을 넘긴다
            .or(() -> postsRepository.findRandomActivePostIdExcludingIds(seen.isEmpty() ? List.of(0L) : seen));
    }

    /**
     * 댓글을 {@link #COMMENT_PAGE_SIZE}개씩 나눠 보여준다. 로그인한 방문자면 차단한 사용자의 댓글을 뺀다 (앱과 동일).
     * <p>
     * 웹 화면은 닉네임·좋아요를 쓰지 않으므로 게시글 1회 + 댓글 1회만 조회하고, 읽기 전용 트랜잭션으로
     * Hibernate 변경 감지 스냅샷을 만들지 않는다. 다음 페이지 유무는 한 개 더 읽어서 판단한다 (COUNT 쿼리 없음).
     */
    @Transactional(readOnly = true)
    public WebPostView read(Long postId, Long viewerId, int page) {
        Posts post = postsRepository.findById(postId).orElseThrow(PostsNotFoundException::new);
        int safePage = Math.max(page, 1);
        List<Comment> comments = commentRepository.findPageByPostsId(postId, viewerId,
            COMMENT_PAGE_SIZE + 1, (safePage - 1) * COMMENT_PAGE_SIZE);
        boolean hasMore = comments.size() > COMMENT_PAGE_SIZE;
        List<Comment> visible = hasMore ? comments.subList(0, COMMENT_PAGE_SIZE) : comments;
        return WebPostView.of(post, visible, safePage, hasMore, viewerId);
    }

    /**
     * 본인 사연을 직접 완성(마감)한다. 앱의 PATCH /posts/{postId}/complete 와 같은 로직이며, 본인 글이 아니면
     * IllegalArgumentException 을 던진다.
     */
    public void complete(Long userId, Long postId) {
        postsService.completePost(userId, postId);
    }

    public Long write(Long userId, CreatePostRequest request) {
        return postsService.createPost(userId, request).postId();
    }
}
