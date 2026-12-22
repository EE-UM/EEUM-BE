package com.eeum.domain.posts.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.eeum.domain.comment.repository.CommentCountRepository;
import com.eeum.domain.comment.repository.CommentRepository;
import com.eeum.domain.like.repository.LikeRepository;
import com.eeum.domain.notification.publisher.SpamFilterPublisher;
import com.eeum.domain.posts.dto.request.CreatePostRequest;
import com.eeum.domain.posts.dto.response.CompletePostResponse;
import com.eeum.domain.posts.dto.response.CreatePostResponse;
import com.eeum.domain.posts.dto.response.PostsCountResponse;
import com.eeum.domain.posts.dto.response.PostsReadResponse;
import com.eeum.domain.posts.entity.Album;
import com.eeum.domain.posts.entity.CompletionType;
import com.eeum.domain.posts.entity.DeleteReason;
import com.eeum.domain.posts.entity.Posts;
import com.eeum.domain.posts.repository.PostsCommentCountRepository;
import com.eeum.domain.posts.repository.PostsIdListRepository;
import com.eeum.domain.posts.repository.PostsQueryModelRepository;
import com.eeum.domain.posts.repository.PostsRandomShakeRepository;
import com.eeum.domain.posts.repository.PostsRepository;
import com.eeum.domain.user.entity.User;
import com.eeum.domain.user.repository.UserRepository;
import com.eeum.global.analytics.AnalyticsPublisher;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@ExtendWith(MockitoExtension.class)
class PostsServiceTest {

    @InjectMocks
    private PostsService postsService;

    @Mock
    private AnalyticsPublisher analyticsPublisher;

    @Mock
    private PostsRepository postsRepository;

    @Mock
    private PostsQueryModelRepository postsQueryModelRepository;

    @Mock
    private PostsIdListRepository postsIdListRepository;

    @Mock
    private CommentRepository commentRepository;

    @Mock
    private CommentCountRepository commentCountRepository;

    @Mock
    private LikeRepository likeRepository;

    @Mock
    private PostsRandomShakeRepository postsRandomShakeRepository;

    @Mock
    private PostsCommentCountRepository postsCommentCountRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private SpamFilterPublisher spamFilterPublisher;

    @Mock
    private PostsDeletionService postsDeletionService;

    private static final Long USER_ID = 1L;
    private static final Long POST_ID = 100L;

    @BeforeEach
    void setUp() {
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clear();
    }

    private Posts createPost(Long userId, boolean isCompleted) {
        Album album = Album.of("앨범", "노래", "아티스트", "http://art.url", "http://music.url");
        Posts post = Posts.of("제목", "내용", album, userId);
        post.updateCompletionType(CompletionType.MANUAL_COMPLETION);
        if (isCompleted) {
            post.updateIsCompleted();
        }
        return post;
    }

    @Test
    @DisplayName("게시글을 조회하면 해당 게시글을 작성한 유저의 id 값이 포함된다.")
    void readPostWithUserId() {
        // given
        long writerId = 1L;
        Long viewrId = 2L;
        Posts post = createPost(writerId, false);
        User author = User.of("작성자닉네임", "authorUser", "author@test.com", "USER", "provider",
            "provider_id", true);

        // stub
        given(postsRepository.findById(POST_ID)).willReturn(Optional.of(post));
        given(likeRepository.existsByPostIdAndUserId(POST_ID, viewrId)).willReturn(false);
        given(userRepository.findById(writerId)).willReturn(Optional.of(author));
        given(commentRepository.findAllByPostsId(POST_ID, viewrId)).willReturn(List.of());

        // when
        PostsReadResponse response = postsService.read(viewrId, POST_ID);

        // then
        assertThat(response.userId()).isEqualTo(writerId);
        assertThat(response.nickname()).isEqualTo("작성자닉네임");
    }

    @Test
    @DisplayName("AUTO_COMPLETION 타입에 commentCountLimit 이 null 이면 createPost 시 예외 발생")
    void createPost_autoCompletionWithoutLimit_throws() {
        CreatePostRequest request = new CreatePostRequest(
            "제목", "내용", "앨범", "노래", "아티스트", "url", "url2",
            CompletionType.AUTO_COMPLETION, null // limit 없음
        );

        assertThatThrownBy(() -> postsService.createPost(USER_ID, request))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Comment count limit");

        verify(postsRepository, never()).save(any());
    }

    @Test
    @DisplayName("MANUAL_COMPLETION 타입으로 createPost 호출 시 게시물 저장 및 응답 반환")
    void createPost_manualCompletion_success() {
        CreatePostRequest request = new CreatePostRequest(
            "제목", "내용", "앨범", "노래", "아티스트", "url", "url2",
            CompletionType.MANUAL_COMPLETION, null
        );
        Posts savedPost = createPost(USER_ID, false);
        given(postsRepository.save(any(Posts.class))).willReturn(savedPost);

        CreatePostResponse response = postsService.createPost(USER_ID, request);

        assertThat(response).isNotNull();
        verify(postsRepository).save(any(Posts.class));
        verify(commentCountRepository).save(any());
        verify(postsRandomShakeRepository).addCandidate(any());
        verify(postsCommentCountRepository).save(any());
    }

    @Test
    @DisplayName("AUTO_COMPLETION 타입에 commentCountLimit 이 있으면 createPost 성공")
    void createPost_autoCompletion_withLimit_success() {
        CreatePostRequest request = new CreatePostRequest(
            "제목", "내용", "앨범", "노래", "아티스트", "url", "url2",
            CompletionType.AUTO_COMPLETION, 5L
        );
        Posts savedPost = createPost(USER_ID, false);
        given(postsRepository.save(any(Posts.class))).willReturn(savedPost);

        CreatePostResponse response = postsService.createPost(USER_ID, request);

        assertThat(response).isNotNull();
        verify(postsRepository).save(any(Posts.class));
    }

    @Test
    @DisplayName("completePost 호출 시 해당 게시물의 isCompleted 가 true 로 변경됨")
    void completePost_setsIsCompleted() {
        Posts post = createPost(USER_ID, false);
        given(postsRepository.findByIdAndUserId(POST_ID, USER_ID)).willReturn(Optional.of(post));

        CompletePostResponse response = postsService.completePost(USER_ID, POST_ID);

        assertThat(response).isNotNull();
        assertThat(response.isCompleted()).isTrue();
    }

    @Test
    @DisplayName("completePost 는 커밋 후 랜덤 풀에서 게시물을 제거한다")
    void completePost_removesFromRandomPoolAfterCommit() {
        Posts post = createPost(USER_ID, false);
        given(postsRepository.findByIdAndUserId(POST_ID, USER_ID)).willReturn(Optional.of(post));

        postsService.completePost(USER_ID, POST_ID);
        verify(postsRandomShakeRepository, never()).removeCandidate(any());

        TransactionSynchronizationManager.getSynchronizations()
            .forEach(TransactionSynchronization::afterCommit);
        verify(postsRandomShakeRepository).removeCandidate(String.valueOf(post.getId()));
    }

    @Test
    @DisplayName("completePost 호출 시 게시물을 찾을 수 없으면 예외 발생")
    void completePost_throwsWhenPostNotFound() {
        given(postsRepository.findByIdAndUserId(POST_ID, USER_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> postsService.completePost(USER_ID, POST_ID))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("delete 호출 시 게시물이 없으면 IllegalArgumentException 발생")
    void delete_throwsWhenPostNotFound() {
        given(postsRepository.findById(POST_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> postsService.delete(USER_ID, POST_ID))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("작성자가 delete 호출 시 USER 사유로 soft delete 된다")
    void delete_byAuthor_softDeletesWithUserReason() {
        given(postsRepository.findById(POST_ID)).willReturn(Optional.of(createPost(USER_ID, false)));

        Long deletedId = postsService.delete(USER_ID, POST_ID);

        assertThat(deletedId).isEqualTo(POST_ID);
        verify(postsDeletionService).softDelete(POST_ID, USER_ID, DeleteReason.USER);
    }

    @Test
    @DisplayName("작성자가 아닌 유저가 delete 호출 시 예외가 발생하고 삭제되지 않는다")
    void delete_byOtherUser_throws() {
        given(postsRepository.findById(POST_ID)).willReturn(Optional.of(createPost(2L, false)));

        assertThatThrownBy(() -> postsService.delete(USER_ID, POST_ID))
            .isInstanceOf(IllegalArgumentException.class);

        verify(postsDeletionService, never()).softDelete(any(), any(), any());
    }

    @Test
    @DisplayName("게시글 수 조회 시 진행중/완료 구분 없이 전체 게시글 수를 반환한다")
    void countPosts() {
        given(postsRepository.count()).willReturn(42L);

        PostsCountResponse response = postsService.countPosts();

        assertThat(response.count()).isEqualTo(42L);
    }
}
