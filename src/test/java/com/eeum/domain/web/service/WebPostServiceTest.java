package com.eeum.domain.web.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.eeum.domain.comment.entity.Comment;
import com.eeum.domain.comment.repository.CommentRepository;
import com.eeum.domain.posts.dto.response.GetMyPostResponse;
import com.eeum.domain.posts.dto.response.GetMyPostsResponse;
import com.eeum.domain.posts.dto.response.ShowRandomStoryOnShakeResponse;
import com.eeum.domain.posts.entity.Album;
import com.eeum.domain.posts.entity.Posts;
import com.eeum.domain.posts.exception.PostsNotFoundException;
import com.eeum.domain.posts.repository.PostsRandomShakeRepository;
import com.eeum.domain.posts.repository.PostsRepository;
import com.eeum.domain.posts.service.PostsService;
import com.eeum.domain.web.dto.WebMyPostView;
import com.eeum.domain.web.dto.WebPostView;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import com.eeum.domain.campaign.dto.request.CampaignCardCreateRequest;
import com.eeum.domain.campaign.entity.CampaignCard;
import com.eeum.domain.campaign.service.CampaignCardService;
import com.eeum.domain.web.dto.WebWriteForm;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WebPostServiceTest {

    @Mock
    private PostsService postsService;
    @Mock
    private PostsRandomShakeRepository postsRandomShakeRepository;
    @Mock
    private PostsRepository postsRepository;
    @Mock
    private CommentRepository commentRepository;
    @Mock
    private CampaignCardService campaignCardService;
    @InjectMocks
    private WebPostService webPostService;

    @Test
    void 프로모션_카드로_작성_폼을_채운다() {
        CampaignCard card = new CampaignCardCreateRequest("Last Christmas", "Wham!", "Album",
            "https://a/1.jpg", "https://p/1.m4a", "첫눈 오던 날").toEntity();
        given(campaignCardService.findVisible(3L)).willReturn(Optional.of(card));

        WebWriteForm form = webPostService.draftFromCampaignCard(3L).orElseThrow();

        assertThat(form.title()).isEqualTo("첫눈 오던 날");
        assertThat(form.music().songName()).isEqualTo("Last Christmas");
        assertThat(form.music().appleMusicUrl()).isEqualTo("https://p/1.m4a");
        assertThat(form.isCommentCountLimitValid()).isTrue();
    }

    @Test
    void 제목보다_긴_한_줄은_본문으로_채운다() {
        String message = "가".repeat(WebWriteForm.TITLE_MAX_LENGTH + 1);
        CampaignCard card = new CampaignCardCreateRequest("Last Christmas", "Wham!", "Album",
            "https://a/1.jpg", "https://p/1.m4a", message).toEntity();
        given(campaignCardService.findVisible(3L)).willReturn(Optional.of(card));

        WebWriteForm form = webPostService.draftFromCampaignCard(3L).orElseThrow();

        assertThat(form.title()).isEmpty();
        assertThat(form.content()).isEqualTo(message);
    }

    @Test
    void 랜덤_풀에서_사연을_고른다() {
        given(postsRandomShakeRepository.pickRandomExcludingInOneShot(Set.of(),
            PostsService.MAX_SHAKE_ATTEMPTS))
            .willReturn(Optional.of(new ShowRandomStoryOnShakeResponse(5L, 1L, "t", "c")));

        assertThat(webPostService.pickRandomPostId()).contains(5L);
        verify(postsRepository, never()).findRandomActivePostExcludingUserIds(List.of(0L));
    }

    @Test
    void 랜덤_풀이_비면_DB에서_고른다() {
        given(postsRandomShakeRepository.pickRandomExcludingInOneShot(anySet(), anyInt()))
            .willReturn(Optional.empty());
        Posts post = mock(Posts.class);
        given(post.getId()).willReturn(9L);
        given(postsRepository.findRandomActivePostExcludingUserIds(List.of(0L)))
            .willReturn(Optional.of(post));

        assertThat(webPostService.pickRandomPostId()).contains(9L);
    }

    @Test
    void 진행_중인_사연이_없으면_비어_있다() {
        given(postsRandomShakeRepository.pickRandomExcludingInOneShot(anySet(), anyInt()))
            .willReturn(Optional.empty());
        given(postsRepository.findRandomActivePostExcludingUserIds(List.of(0L)))
            .willReturn(Optional.empty());

        assertThat(webPostService.pickRandomPostId()).isEmpty();
    }

    @Test
    void 내_사연은_최신_글부터_보여준다() {
        given(postsService.getMyPosts(7L)).willReturn(new GetMyPostsResponse(2L, List.of(
            new GetMyPostResponse(1L, "첫 사연", "https://a/300x300bb.jpg", true, 5L, 5L),
            new GetMyPostResponse(2L, "두 번째", null, false, 1L, 10L))));

        List<WebMyPostView> posts = webPostService.myPosts(7L);

        assertThat(posts).extracting(WebMyPostView::postId).containsExactly(2L, 1L);
        assertThat(posts.get(1).artworkUrl()).isEqualTo("https://a/600x600bb.jpg");
        assertThat(posts.get(1).completed()).isTrue();
        assertThat(posts.get(0).commentCount()).isEqualTo(1L);
    }

    @Test
    void 피드의_다음_사연은_본_사연을_빼고_랜덤_풀에서_고른다() {
        given(postsRandomShakeRepository.pickRandomPostIdExcluding(Set.of(1L, 2L),
            2 + PostsService.MAX_SHAKE_ATTEMPTS))
            .willReturn(Optional.of(5L));

        assertThat(webPostService.pickNextFeedPostId(List.of(1L, 2L))).contains(5L);
        verify(postsRepository, never()).findRandomActivePostIdExcludingIds(anySet());
    }

    @Test
    void 랜덤_풀에_남은_사연이_없으면_DB에서_본_사연을_빼고_고른다() {
        given(postsRandomShakeRepository.pickRandomPostIdExcluding(anySet(), anyInt()))
            .willReturn(Optional.empty());
        given(postsRepository.findRandomActivePostIdExcludingIds(Set.of(1L)))
            .willReturn(Optional.of(9L));

        assertThat(webPostService.pickNextFeedPostId(List.of(1L))).contains(9L);
    }

    @Test
    void 본_사연이_없으면_DB_조회에_빈_NOT_IN_대신_0을_넘긴다() {
        given(postsRandomShakeRepository.pickRandomPostIdExcluding(Set.of(), PostsService.MAX_SHAKE_ATTEMPTS))
            .willReturn(Optional.empty());
        given(postsRepository.findRandomActivePostIdExcludingIds(List.of(0L)))
            .willReturn(Optional.empty());

        assertThat(webPostService.pickNextFeedPostId(List.of())).isEmpty();
    }

    @Test
    void 본_사연은_최대_개수까지만_제외한다() {
        List<Long> seen = IntStream.rangeClosed(1, WebPostService.FEED_EXCLUDE_LIMIT + 20)
            .mapToObj(Long::valueOf).toList();
        given(postsRandomShakeRepository.pickRandomPostIdExcluding(anySet(), anyInt()))
            .willReturn(Optional.of(500L));

        webPostService.pickNextFeedPostId(seen);

        verify(postsRandomShakeRepository).pickRandomPostIdExcluding(
            argThat(set -> set.size() == WebPostService.FEED_EXCLUDE_LIMIT),
            eq(WebPostService.FEED_EXCLUDE_LIMIT + PostsService.MAX_SHAKE_ATTEMPTS));
    }

    @Test
    void 첫_페이지는_댓글을_한_개_더_읽어_다음_페이지_유무를_판단한다() {
        Posts post = post(true);
        given(postsRepository.findById(1L)).willReturn(Optional.of(post));
        given(commentRepository.findPageByPostsId(1L, 7L, WebPostService.COMMENT_PAGE_SIZE + 1, 0))
            .willReturn(comments(WebPostService.COMMENT_PAGE_SIZE + 1));

        WebPostView view = webPostService.read(1L, 7L, 1);

        assertThat(view.comments()).hasSize(WebPostService.COMMENT_PAGE_SIZE);
        assertThat(view.hasMore()).isTrue();
        assertThat(view.completed()).isTrue();
        assertThat(view.mine()).isFalse();
        verifyNoInteractions(postsService);
    }

    @Test
    void 작성자가_보면_본인_사연으로_표시한다() {
        given(postsRepository.findById(1L)).willReturn(Optional.of(post(false)));
        given(commentRepository.findPageByPostsId(1L, 3L, WebPostService.COMMENT_PAGE_SIZE + 1, 0))
            .willReturn(List.of());

        assertThat(webPostService.read(1L, 3L, 1).mine()).isTrue();
    }

    @Test
    void 비로그인_방문자에게는_본인_사연이_아니다() {
        given(postsRepository.findById(1L)).willReturn(Optional.of(post(false)));
        given(commentRepository.findPageByPostsId(1L, null, WebPostService.COMMENT_PAGE_SIZE + 1, 0))
            .willReturn(List.of());

        assertThat(webPostService.read(1L, null, 1).mine()).isFalse();
    }

    @Test
    void 사연_완성은_앱과_같은_완성_로직을_쓴다() {
        webPostService.complete(3L, 1L);

        verify(postsService).completePost(3L, 1L);
    }

    @Test
    void 페이지_번호로_오프셋을_계산하고_마지막_페이지면_더_보기가_없다() {
        given(postsRepository.findById(1L)).willReturn(Optional.of(post(false)));
        given(commentRepository.findPageByPostsId(1L, null, WebPostService.COMMENT_PAGE_SIZE + 1,
            WebPostService.COMMENT_PAGE_SIZE * 2))
            .willReturn(comments(3));

        WebPostView view = webPostService.read(1L, null, 3);

        assertThat(view.comments()).hasSize(3);
        assertThat(view.hasMore()).isFalse();
        assertThat(view.page()).isEqualTo(3);
    }

    @Test
    void 페이지가_1보다_작으면_첫_페이지로_본다() {
        given(postsRepository.findById(1L)).willReturn(Optional.of(post(false)));
        given(commentRepository.findPageByPostsId(1L, null, WebPostService.COMMENT_PAGE_SIZE + 1, 0))
            .willReturn(List.of());

        assertThat(webPostService.read(1L, null, 0).page()).isEqualTo(1);
    }

    @Test
    void 게시글이_없으면_예외를_던진다() {
        given(postsRepository.findById(1L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> webPostService.read(1L, null, 1))
            .isInstanceOf(PostsNotFoundException.class);
        verifyNoInteractions(commentRepository);
    }

    private static Posts post(boolean completed) {
        Posts post = Posts.of("제목", "본문", Album.of("앨범", "곡", "가수", null, null), 3L);
        if (completed) {
            post.updateIsCompleted();
        }
        return post;
    }

    private static List<Comment> comments(int count) {
        return IntStream.range(0, count)
            .mapToObj(i -> Comment.of("댓글" + i, 1L, 9L, "u",
                com.eeum.domain.comment.entity.Album.of("앨범", "노래" + i, "가수", null, null)))
            .toList();
    }
}
