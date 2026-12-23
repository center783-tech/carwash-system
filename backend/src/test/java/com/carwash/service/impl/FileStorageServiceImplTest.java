package com.carwash.service.impl;

import com.carwash.exception.BusinessException;
import io.minio.MinioClient;
import io.minio.RemoveObjectArgs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/** 刪除檔案時可刪範圍的限制 */
class FileStorageServiceImplTest {

    private static final String BASE = "http://localhost:9000/";

    private MinioClient minio;
    private FileStorageServiceImpl service;

    @BeforeEach
    void setUp() {
        minio = mock(MinioClient.class);
        service = new FileStorageServiceImpl(minio);
        ReflectionTestUtils.setField(service, "publicUrl", BASE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"carwash-service-images", "carwash-review-images", "carwash-member-avatars"})
    void deleteImage_allowedBucket_isRemoved(String bucket) throws Exception {
        service.deleteImage(BASE + bucket + "/a.jpg");

        verify(minio).removeObject(argThat((RemoveObjectArgs a) ->
                a.bucket().equals(bucket) && a.object().equals("a.jpg")));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            BASE + "carwash-order-photos/a.jpg", BASE + "other-bucket/a.jpg", BASE + "carwash-service-images/",
            BASE + "carwash-service-images/../carwash-order-photos/a.jpg", BASE + "a.jpg",
            "http://evil.example/carwash-service-images/a.jpg"})
    void deleteImage_outsideAllowedScope_isRejected(String url) {
        assertThatThrownBy(() -> service.deleteImage(url)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(minio);
    }

    /** 訂單照片刪除功能走這個方法，行為要維持原樣 */
    @Test
    void delete_orderPhoto_stillWorks() throws Exception {
        service.delete(BASE + "carwash-order-photos/a.jpg");

        verify(minio).removeObject(any(RemoveObjectArgs.class));
    }
}
