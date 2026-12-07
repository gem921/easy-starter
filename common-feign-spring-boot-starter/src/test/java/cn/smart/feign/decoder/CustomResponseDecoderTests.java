package cn.smart.feign.decoder;

import cn.smart.core.exception.BizException;
import com.fasterxml.jackson.databind.ObjectMapper;
import feign.Feign;
import feign.Request;
import feign.RequestLine;
import feign.Response;
import feign.codec.DecodeException;
import feign.codec.Decoder;
import feign.optionals.OptionalDecoder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.http.HttpMessageConverters;
import org.springframework.cloud.openfeign.support.ResponseEntityDecoder;
import org.springframework.cloud.openfeign.support.SpringDecoder;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.ResponseEntity;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CustomResponseDecoderTests {
    private Decoder decoder;

    @BeforeEach
    void setUp() {
        Decoder springDecoder = new OptionalDecoder(
                new ResponseEntityDecoder(new SpringDecoder(HttpMessageConverters::new)));
        decoder = new CustomResponseDecoder(springDecoder, new ObjectMapper());
    }

    @Test
    void unwrapsObjectUsingSpringDecoder() throws Exception {
        User result = (User) decoder.decode(jsonResponse(
                "{\"code\":0,\"message\":\"ok\",\"data\":{\"id\":1,\"name\":\"Gem\"}}"), User.class);

        assertThat(result.id).isEqualTo(1);
        assertThat(result.name).isEqualTo("Gem");
    }

    @Test
    void preservesGenericListType() throws Exception {
        Type type = new ParameterizedTypeReference<List<User>>() { }.getType();

        Object result = decoder.decode(jsonResponse(
                "{\"code\":0,\"msg\":\"ok\",\"data\":[{\"id\":1,\"name\":\"Gem\"}]}"), type);

        assertThat((List<?>) result).hasSize(1).first().isInstanceOf(User.class);
    }

    @Test
    void preservesResponseEntityAndOptionalWrappers() throws Exception {
        Type responseEntityType = new ParameterizedTypeReference<ResponseEntity<User>>() { }.getType();
        Type optionalType = new ParameterizedTypeReference<Optional<User>>() { }.getType();

        ResponseEntity<?> entity = (ResponseEntity<?>) decoder.decode(jsonResponse(
                "{\"code\":0,\"message\":\"ok\",\"data\":{\"id\":1}}"), responseEntityType);
        Optional<?> optional = (Optional<?>) decoder.decode(jsonResponse(
                "{\"code\":0,\"message\":\"ok\",\"data\":{\"id\":2}}"), optionalType);

        assertThat(entity.getBody()).isInstanceOf(User.class);
        assertThat(((User) entity.getBody()).id).isEqualTo(1);
        assertThat(optional).containsInstanceOf(User.class);
        assertThat(((User) optional.get()).id).isEqualTo(2);
    }

    @Test
    void delegatesNonEnvelopeJsonAndJsonArrays() throws Exception {
        User user = (User) decoder.decode(jsonResponse("{\"id\":1,\"name\":\"Gem\"}"), User.class);
        Type listType = new ParameterizedTypeReference<List<User>>() { }.getType();
        List<?> users = (List<?>) decoder.decode(jsonResponse("[{\"id\":2}]"), listType);

        assertThat(user.name).isEqualTo("Gem");
        assertThat(users).hasSize(1).first().isInstanceOf(User.class);
    }

    @Test
    void doesNotUnwrapObjectWithoutDataField() throws Exception {
        Status result = (Status) decoder.decode(
                jsonResponse("{\"code\":0,\"message\":\"ready\"}"), Status.class);

        assertThat(result.code).isZero();
        assertThat(result.message).isEqualTo("ready");
    }

    @Test
    void delegatesPlainTextAndEmptyBodies() throws Exception {
        assertThat(decoder.decode(response("plain text", "text/plain"), String.class)).isEqualTo("plain text");
        assertThat(decoder.decode(response("", "text/plain"), String.class)).isNull();
    }

    @Test
    void delegatesBinaryBodies() throws Exception {
        byte[] content = new byte[] {0, 1, 2, 3};

        assertThat(decoder.decode(response(content, "application/octet-stream"), byte[].class))
                .isEqualTo(content);
    }

    @Test
    void unwrapsStringWithoutJsonQuotes() throws Exception {
        assertThat(decoder.decode(jsonResponse(
                "{\"code\":0,\"message\":\"ok\",\"data\":\"plain text\"}"), String.class))
                .isEqualTo("plain text");
    }

    @Test
    void decodesNullDataAsAnEmptyBody() throws Exception {
        String body = "{\"code\":0,\"message\":\"ok\",\"data\":null}";
        Type optionalType = new ParameterizedTypeReference<Optional<String>>() { }.getType();
        Type entityType = new ParameterizedTypeReference<ResponseEntity<String>>() { }.getType();

        assertThat(decoder.decode(jsonResponse(body), String.class)).isNull();
        assertThat(decoder.decode(jsonResponse(body), optionalType)).isEqualTo(Optional.empty());

        ResponseEntity<?> entity = (ResponseEntity<?>) decoder.decode(jsonResponse(body), entityType);
        assertThat(entity.getStatusCodeValue()).isEqualTo(200);
        assertThat(entity.getBody()).isNull();
    }

    @Test
    void throwsBusinessExceptionForNonZeroCode() {
        assertThatThrownBy(() -> decoder.decode(jsonResponse(
                "{\"code\":403,\"message\":\"forbidden\",\"data\":null}"), User.class))
                .isInstanceOf(BizException.class)
                .satisfies(error -> {
                    BizException exception = (BizException) error;
                    assertThat(exception.getCode()).isEqualTo(403);
                    assertThat(exception.getMessage()).isEqualTo("forbidden");
                });
    }

    @Test
    void feignClientPreservesBusinessExceptionAsCause() {
        TestClient client = Feign.builder()
                .decoder(decoder)
                .client((request, options) -> jsonResponse(
                        "{\"code\":403,\"message\":\"forbidden\",\"data\":null}")
                        .toBuilder().request(request).build())
                .target(TestClient.class, "http://localhost");

        assertThatThrownBy(client::getUser)
                .isInstanceOf(DecodeException.class)
                .hasCauseInstanceOf(BizException.class)
                .satisfies(error -> assertThat(((BizException) error.getCause()).getCode()).isEqualTo(403));
    }

    private Response jsonResponse(String body) {
        return response(body, "application/json");
    }

    private Response response(String body, String contentType) {
        return response(body.getBytes(StandardCharsets.UTF_8), contentType);
    }

    private Response response(byte[] body, String contentType) {
        Request request = Request.create(Request.HttpMethod.GET, "http://localhost/test",
                Collections.emptyMap(), null, StandardCharsets.UTF_8, null);
        return Response.builder()
                .status(200)
                .reason("OK")
                .request(request)
                .headers(Collections.singletonMap("Content-Type", Arrays.asList(contentType)))
                .body(body)
                .build();
    }

    static class User {
        public int id;
        public String name;
    }

    static class Status {
        public int code;
        public String message;
    }

    interface TestClient {
        @RequestLine("GET /test")
        User getUser();
    }
}
