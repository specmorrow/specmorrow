package com.specmorrow.infra.configuration.api;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.core.ResolvableType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.SliceImpl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpOutputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import tools.jackson.databind.json.JsonMapper;

/**
 * A Jackson {@link org.springframework.http.converter.HttpMessageConverter} that serializes Spring
 * Data {@link Page} and {@link Slice} as a plain JSON array, carrying paging metadata in HTTP
 * headers.
 */
public class PagingJacksonHttpMessageConverter extends JacksonJsonHttpMessageConverter {

    private static final String X_HAS_NEXT_PAGE = "X-Has-Next-Page";
    private static final String X_PAGE = "X-Page";
    private static final String X_SIZE = "X-Size";
    private static final String X_TOTAL_COUNT = "X-Total-Count";

    public PagingJacksonHttpMessageConverter(final JsonMapper jsonMapper) {
        super(jsonMapper);
    }

    @Override
    public boolean canRead(final ResolvableType type, final MediaType mediaType) {
        // Raw String bodies (the MCP transport reads one) belong to StringHttpMessageConverter.
        if (String.class.equals(type.resolve())) {
            return false;
        }
        // Slice is not a plain bean so the parent would reject it; claim it ourselves and let
        // read() handle it.
        if (Slice.class.isAssignableFrom(type.resolve(Object.class))) {
            return canRead(mediaType);
        }
        return super.canRead(type, mediaType);
    }

    @Override
    public Object read(
            final ResolvableType type,
            final HttpInputMessage inputMessage,
            final Map<String, Object> hints)
            throws IOException, HttpMessageNotReadableException {
        final Class<?> rawType = type.resolve(Object.class);
        if (Slice.class.isAssignableFrom(rawType)
                && inputMessage.getHeaders().getFirst(X_HAS_NEXT_PAGE) != null) {
            final Class<?> elementClass = type.as(Slice.class).getGeneric(0).resolve(Object.class);
            final ResolvableType listType =
                    ResolvableType.forClassWithGenerics(List.class, elementClass);
            final List<?> list = (List<?>) super.read(listType, inputMessage, hints);
            final boolean hasNext =
                    Boolean.parseBoolean(inputMessage.getHeaders().getFirst(X_HAS_NEXT_PAGE));
            final int page =
                    Optional.ofNullable(inputMessage.getHeaders().getFirst(X_PAGE))
                            .map(Integer::parseInt)
                            .orElse(0);
            final int size =
                    Optional.ofNullable(inputMessage.getHeaders().getFirst(X_SIZE))
                            .map(Integer::parseInt)
                            .orElse(0);
            final Pageable pageable = size > 0 ? PageRequest.of(page, size) : Pageable.unpaged();
            if (Page.class.isAssignableFrom(rawType)) {
                final long totalCount =
                        Optional.ofNullable(inputMessage.getHeaders().getFirst(X_TOTAL_COUNT))
                                .map(Long::parseLong)
                                .orElse(0L);
                return new PageImpl<>(list, pageable, totalCount);
            }
            return new SliceImpl<>(list, pageable, hasNext);
        }
        return super.read(type, inputMessage, hints);
    }

    @Override
    public boolean canWrite(
            final ResolvableType type, final Class<?> valueClass, final MediaType mediaType) {
        // Slice is not a plain bean so the parent would reject it; claim it ourselves and let
        // writeInternal() handle it.
        if (Slice.class.isAssignableFrom(valueClass)) {
            return canWrite(mediaType);
        }
        return super.canWrite(type, valueClass, mediaType);
    }

    @Override
    protected void writeInternal(
            final Object object,
            final ResolvableType resolvableType,
            final HttpOutputMessage outputMessage,
            final Map<String, Object> hints)
            throws IOException, HttpMessageNotWritableException {
        if (object instanceof Slice<?> slice) {
            final HttpHeaders headers = outputMessage.getHeaders();
            headers.add(X_HAS_NEXT_PAGE, String.valueOf(slice.hasNext()));
            final Pageable pageable = slice.getPageable();
            if (pageable.isPaged()) {
                headers.add(X_PAGE, String.valueOf(pageable.getPageNumber()));
                headers.add(X_SIZE, String.valueOf(pageable.getPageSize()));
            }
            if (slice instanceof Page<?> page) {
                headers.add(X_TOTAL_COUNT, String.valueOf(page.getTotalElements()));
            }
            final Class<?> elementClass =
                    resolvableType.as(Slice.class).getGeneric(0).resolve(Object.class);
            final ResolvableType listType =
                    ResolvableType.forClassWithGenerics(List.class, elementClass);
            super.writeInternal(slice.getContent(), listType, outputMessage, hints);
        } else {
            super.writeInternal(object, resolvableType, outputMessage, hints);
        }
    }
}
