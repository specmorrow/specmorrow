package com.specmorrow.infra.configuration.api;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.core.ResolvableType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.SliceImpl;
import org.springframework.http.MediaType;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.http.MockHttpOutputMessage;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PagingJacksonHttpMessageConverter")
class PagingJacksonHttpMessageConverterTest {

    private PagingJacksonHttpMessageConverter converter;

    @BeforeEach
    void setUp() {
        converter = new PagingJacksonHttpMessageConverter(JsonMapper.builder().build());
    }

    @Nested
    @DisplayName("canRead")
    class CanRead {

        @Test
        @DisplayName(
                "Should accept page, slice, and list JSON when the media type is application/json")
        void acceptsSupportedTypes() {
            // Act / Assert
            assertThat(
                            converter.canRead(
                                    ResolvableType.forClass(Page.class),
                                    MediaType.APPLICATION_JSON))
                    .isTrue();
            assertThat(
                            converter.canRead(
                                    ResolvableType.forClass(Slice.class),
                                    MediaType.APPLICATION_JSON))
                    .isTrue();
            assertThat(
                            converter.canRead(
                                    ResolvableType.forClass(List.class),
                                    MediaType.APPLICATION_JSON))
                    .isTrue();
        }
    }

    @Nested
    @DisplayName("read")
    class Read {

        @Test
        @DisplayName("Should read a page when paged JSON and metadata headers are provided")
        void readsPage() throws IOException {
            // Arrange
            final MockHttpInputMessage message =
                    new MockHttpInputMessage(getClass().getResourceAsStream("/request.json"));
            message.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            message.getHeaders().add("X-Has-Next-Page", "false");
            message.getHeaders().add("X-Page", "0");
            message.getHeaders().add("X-Size", "10");
            message.getHeaders().add("X-Total-Count", "1");

            // Act
            final Object o =
                    converter.read(
                            ResolvableType.forClassWithGenerics(Page.class, Customer.class),
                            message,
                            Collections.emptyMap());

            // Assert
            assertThat(o).isInstanceOf(Page.class);
            final Page<Customer> page = (Page<Customer>) o;
            assertThat(page.getContent()).hasSize(1);
            assertThat(page.getContent().get(0).name).isEqualTo("John Doe");
        }

        @Test
        @DisplayName("Should read a slice when paged JSON and slice headers are provided")
        void readsSlice() throws IOException {
            // Arrange
            final MockHttpInputMessage message =
                    new MockHttpInputMessage(getClass().getResourceAsStream("/request.json"));
            message.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            message.getHeaders().add("X-Has-Next-Page", "false");
            message.getHeaders().add("X-Page", "0");
            message.getHeaders().add("X-Size", "10");

            // Act
            final Object o =
                    converter.read(
                            ResolvableType.forClassWithGenerics(Slice.class, Customer.class),
                            message,
                            Collections.emptyMap());

            // Assert
            assertThat(o).isInstanceOf(Slice.class);
            final Slice<Customer> slice = (Slice<Customer>) o;
            assertThat(slice.getContent()).hasSize(1);
            assertThat(slice.getContent().get(0).name).isEqualTo("John Doe");
        }

        @Test
        @DisplayName("Should read an unpaged slice when only the next-page header is provided")
        void readsUnpagedSlice() throws IOException {
            // Arrange
            final MockHttpInputMessage message =
                    new MockHttpInputMessage(getClass().getResourceAsStream("/request.json"));
            message.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            message.getHeaders().add("X-Has-Next-Page", "false");

            // Act
            final Object o =
                    converter.read(
                            ResolvableType.forClassWithGenerics(Slice.class, Customer.class),
                            message,
                            Collections.emptyMap());

            // Assert
            assertThat(o).isInstanceOf(Slice.class);
            final Slice<Customer> slice = (Slice<Customer>) o;
            assertThat(slice.getContent()).hasSize(1);
            assertThat(slice.getContent().get(0).name).isEqualTo("John Doe");
        }

        @Test
        @DisplayName("Should read a list when JSON has no paging metadata")
        void readsList() throws IOException {
            // Arrange
            final MockHttpInputMessage message =
                    new MockHttpInputMessage(getClass().getResourceAsStream("/request.json"));
            message.getHeaders().setContentType(MediaType.APPLICATION_JSON);

            // Act
            final Object o =
                    converter.read(
                            ResolvableType.forClassWithGenerics(List.class, Customer.class),
                            message,
                            Collections.emptyMap());

            // Assert
            assertThat(o).isInstanceOf(List.class);
            final List<Customer> list = (List<Customer>) o;
            assertThat(list).hasSize(1);
            assertThat(list.get(0).name).isEqualTo("John Doe");
        }

        @Test
        @DisplayName("Should fall back to object deserialization when a raw slice type is provided")
        void fallsBackForRawSlice() throws IOException {
            // Arrange
            final MockHttpInputMessage message =
                    new MockHttpInputMessage(getClass().getResourceAsStream("/request.json"));
            message.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            message.getHeaders().add("X-Has-Next-Page", "true");

            // Act
            final Object o =
                    converter.read(
                            ResolvableType.forClass(Slice.class), message, Collections.emptyMap());

            // Assert
            assertThat(o).isInstanceOf(Slice.class);
            assertThat(((Slice<?>) o).getContent()).hasSize(1);
        }
    }

    @Nested
    @DisplayName("canWrite")
    class CanWrite {

        @Test
        @DisplayName("Should accept a page when writing JSON")
        void acceptsPage() {
            // Act / Assert
            assertThat(
                            converter.canWrite(
                                    ResolvableType.forClassWithGenerics(Page.class, Customer.class),
                                    Page.class,
                                    MediaType.APPLICATION_JSON))
                    .isTrue();
        }

        @Test
        @DisplayName("Should accept a slice when writing JSON")
        void acceptsSlice() {
            // Act / Assert
            assertThat(
                            converter.canWrite(
                                    ResolvableType.forClassWithGenerics(
                                            Slice.class, Customer.class),
                                    Slice.class,
                                    MediaType.APPLICATION_JSON))
                    .isTrue();
        }

        @Test
        @DisplayName("Should accept a list when writing JSON")
        void acceptsList() {
            // Act / Assert
            assertThat(
                            converter.canWrite(
                                    ResolvableType.forClassWithGenerics(List.class, Customer.class),
                                    List.class,
                                    MediaType.APPLICATION_JSON))
                    .isTrue();
        }
    }

    @Nested
    @DisplayName("writeInternal")
    class WriteInternal {

        @Test
        @DisplayName("Should write page content and paging headers when a page is provided")
        void writesPage() throws IOException {
            // Arrange
            final MockHttpOutputMessage message = new MockHttpOutputMessage();
            final Object o =
                    new PageImpl<>(
                            Collections.singletonList(
                                    new Customer(123L, "John Doe", "user@host.com")),
                            PageRequest.of(0, 10),
                            1);

            // Act
            converter.writeInternal(
                    o,
                    ResolvableType.forClassWithGenerics(Page.class, Customer.class),
                    message,
                    Collections.emptyMap());

            // Assert
            assertThat(message.getHeaders().getFirst("X-Has-Next-Page")).isEqualTo("false");
            assertThat(message.getHeaders().getFirst("X-Page")).isEqualTo("0");
            assertThat(message.getHeaders().getFirst("X-Size")).isEqualTo("10");
            assertThat(message.getHeaders().getFirst("X-Total-Count")).isEqualTo("1");
            assertThat(message.getBodyAsString())
                    .isEqualTo("[{\"id\":123,\"name\":\"John Doe\",\"email\":\"user@host.com\"}]");
        }

        @Test
        @DisplayName("Should write an empty page when the page has no content")
        void writesEmptyPage() throws IOException {
            // Arrange
            final MockHttpOutputMessage message = new MockHttpOutputMessage();
            final Object o = new PageImpl<>(Collections.emptyList(), PageRequest.of(0, 10), 0);

            // Act
            converter.writeInternal(
                    o,
                    ResolvableType.forClassWithGenerics(Page.class, Customer.class),
                    message,
                    Collections.emptyMap());

            // Assert
            assertThat(message.getHeaders().getFirst("X-Has-Next-Page")).isEqualTo("false");
            assertThat(message.getHeaders().getFirst("X-Total-Count")).isEqualTo("0");
            assertThat(message.getBodyAsString()).isEqualTo("[]");
        }

        @Test
        @DisplayName("Should write an empty slice when the slice has no content")
        void writesEmptySlice() throws IOException {
            // Arrange
            final MockHttpOutputMessage message = new MockHttpOutputMessage();
            final Object o = new SliceImpl<>(Collections.emptyList());

            // Act
            converter.writeInternal(
                    o,
                    ResolvableType.forClassWithGenerics(Slice.class, Customer.class),
                    message,
                    Collections.emptyMap());

            // Assert
            assertThat(message.getHeaders().getFirst("X-Has-Next-Page")).isEqualTo("false");
            assertThat(message.getHeaders().getFirst("X-Page")).isNull();
            assertThat(message.getBodyAsString()).isEqualTo("[]");
        }
    }

    static class Customer {
        long id;
        String name;
        String email;

        public Customer() { }

        public Customer(final long id, final String name, final String email) {
            this.id = id;
            this.name = name;
            this.email = email;
        }

        public long getId() {
            return id;
        }

        public void setId(final long id) {
            this.id = id;
        }

        public String getName() {
            return name;
        }

        public void setName(final String name) {
            this.name = name;
        }

        public String getEmail() {
            return email;
        }

        public void setEmail(final String email) {
            this.email = email;
        }
    }
}
