package com.eeum.domain.posts.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.eeum.domain.posts.dto.response.AlbumSearchResponse;
import com.eeum.domain.posts.entity.DeveloperToken;
import java.util.Collection;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class AppleMusicSearchGatewayTest {

    private static final String BASE_URL = "https://api.music.apple.com";

    private static final String RESPONSE = """
        {"results":{"songs":{"data":[
          {"attributes":{"albumName":"앨범","name":"노래","artistName":"가수",
            "artwork":{"url":"https://img/{w}x{h}.jpg"},
            "previews":[{"url":"https://preview.m4a"}]}},
          {"attributes":{"albumName":"앨범2","name":"노래2","artistName":"가수2",
            "artwork":{"url":"https://img2/{w}x{h}.jpg"},
            "previews":[]}}
        ]}}}
        """;

    @Mock
    private DeveloperTokenProvider developerTokenProvider;

    private MockRestServiceServer server;
    private AppleMusicSearchGateway gateway;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        server = MockRestServiceServer.bindTo(builder).build();
        gateway = new AppleMusicSearchGateway(builder.build(), developerTokenProvider,
            new ObjectMapper());
        given(developerTokenProvider.getToken()).willReturn(DeveloperToken.of("token"));
    }

    @Test
    void offset이_0이면_offset_파라미터를_보내지_않는다() {
        server.expect(requestTo(
                BASE_URL + "/v1/catalog/kr/search?term=IU&types=songs&limit=10"))
            .andRespond(withSuccess(RESPONSE, MediaType.APPLICATION_JSON));

        gateway.search("IU", "songs", "10", 0);

        server.verify();
    }

    @Test
    void offset이_있으면_offset_파라미터를_보낸다() {
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(
                BASE_URL + "/v1/catalog/kr/search")))
            .andExpect(queryParam("offset", "25"))
            .andExpect(queryParam("limit", "25"))
            .andRespond(withSuccess(RESPONSE, MediaType.APPLICATION_JSON));

        gateway.search("IU", "songs", "25", 25);

        server.verify();
    }

    @Test
    void 미리듣기가_없는_곡도_파싱한다() {
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(BASE_URL)))
            .andRespond(withSuccess(RESPONSE, MediaType.APPLICATION_JSON));

        Collection<AlbumSearchResponse> result = gateway.search("IU", "songs", "10", 0);

        assertThat(result).hasSize(2);
        assertThat(result).extracting(AlbumSearchResponse::previewMusicUrl)
            .containsExactly("https://preview.m4a", "");
        assertThat(result).extracting(AlbumSearchResponse::artworkUrl)
            .containsExactly("https://img/300x300.jpg", "https://img2/300x300.jpg");
    }
}
