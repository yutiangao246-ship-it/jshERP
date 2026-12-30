package com.jsh.erp.reactive;

import com.jsh.erp.exception.BusinessRunTimeException;
import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.MediaType;
import org.springframework.http.codec.multipart.FilePart;
import reactor.core.publisher.Mono;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

/**
 * WebFlux 异步文件上传载体：以非阻塞方式将 FilePart 读取为受大小上限保护的字节数组，
 * 避免在 Netty 事件循环线程中调用阻塞 I/O。
 */
public final class UploadedFile {

    public static final int DEFAULT_MAX_FILE_BYTES = 10 * 1024 * 1024;

    private final String originalFilename;
    private final String contentType;
    private final byte[] bytes;

    public UploadedFile(String originalFilename, String contentType, byte[] bytes) {
        this.originalFilename = originalFilename;
        this.contentType = contentType;
        this.bytes = bytes != null ? bytes : new byte[0];
    }

    public static Mono<UploadedFile> from(FilePart filePart) {
        return from(filePart, DEFAULT_MAX_FILE_BYTES);
    }

    public static Mono<UploadedFile> from(FilePart filePart, long maxBytes) {
        if (filePart == null) {
            return Mono.error(new BusinessRunTimeException(400, "上传文件不能为空"));
        }
        int limit = (maxBytes > 0 && maxBytes <= Integer.MAX_VALUE) ? (int) maxBytes : DEFAULT_MAX_FILE_BYTES;
        MediaType mediaType = filePart.headers().getContentType();
        String ct = mediaType != null ? mediaType.toString() : MediaType.APPLICATION_OCTET_STREAM_VALUE;
        String filename = filePart.filename();
        return DataBufferUtils.join(filePart.content(), limit)
                .map(dataBuffer -> {
                    try {
                        byte[] content = new byte[dataBuffer.readableByteCount()];
                        dataBuffer.read(content);
                        return new UploadedFile(filename, ct, content);
                    } finally {
                        DataBufferUtils.release(dataBuffer);
                    }
                })
                .switchIfEmpty(Mono.just(new UploadedFile(filename, ct, new byte[0])))
                .onErrorMap(DataBufferLimitException.class,
                        e -> new BusinessRunTimeException(413, "上传文件大小超出限制"));
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public String getContentType() {
        return contentType;
    }

    public byte[] getBytes() {
        return bytes;
    }

    public long getSize() {
        return bytes.length;
    }

    public InputStream getInputStream() {
        return new ByteArrayInputStream(bytes);
    }

    public boolean isEmpty() {
        return bytes.length == 0;
    }
}
