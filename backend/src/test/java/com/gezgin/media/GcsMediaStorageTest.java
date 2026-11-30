package com.gezgin.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.cloud.storage.BlobId;
import com.google.cloud.storage.BlobInfo;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageException;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The bucket adapter against an in-memory fake of the Cloud Storage client: no network, no credentials (D-005, D-054). */
class GcsMediaStorageTest {

    private static final String KEY = "abcdefghijklmnopqrstuvwxyz012345";

    private final Map<BlobId, byte[]> objects = new HashMap<>();
    private final Storage storage = mock(Storage.class);

    @BeforeEach
    void fake() {
        when(storage.create(any(BlobInfo.class), any(byte[].class))).thenAnswer(call -> {
            BlobInfo info = call.getArgument(0);
            objects.put(info.getBlobId(), call.getArgument(1));
            return null;
        });
        when(storage.readAllBytes(any(BlobId.class))).thenAnswer(call -> {
            byte[] content = objects.get(call.<BlobId>getArgument(0));
            if (content == null) {
                throw new StorageException(404, "not found");
            }
            return content;
        });
        when(storage.delete(any(BlobId.class))).thenAnswer(call -> objects.remove(call.<BlobId>getArgument(0)) != null);
    }

    @Test
    void storesReadsAndDeletesUnderThePrefixAndKey() {
        GcsMediaStorage media = new GcsMediaStorage(storage, "bucket-a", "media");

        media.put(KEY, new byte[] {1, 2, 3});

        assertThat(objects).containsOnlyKeys(BlobId.of("bucket-a", "media/" + KEY));
        assertThat(media.get(KEY)).hasValueSatisfying(bytes -> assertThat(bytes).containsExactly(1, 2, 3));
        media.delete(KEY);
        assertThat(objects).isEmpty();
        assertThat(media.get(KEY)).isEmpty();
    }

    @Test
    void aBlankPrefixPutsTheObjectAtTheBucketRoot_andASlashPrefixIsNormalized() {
        new GcsMediaStorage(storage, "b", "").put(KEY, new byte[] {1});
        new GcsMediaStorage(storage, "b", "/folder/sub/").put(KEY, new byte[] {2});

        assertThat(objects).containsOnlyKeys(BlobId.of("b", KEY), BlobId.of("b", "folder/sub/" + KEY));
    }

    @Test
    void aMissingObjectIsEmpty_andDeletingItIsNotAnError() {
        GcsMediaStorage media = new GcsMediaStorage(storage, "b", "");

        assertThat(media.get(KEY)).isEmpty();
        media.delete(KEY);
    }

    @Test
    void aKeyThatIsNotUrlSafeNeverReachesTheBucket() {
        GcsMediaStorage media = new GcsMediaStorage(storage, "b", "");

        assertThatThrownBy(() -> media.put("../../escape-the-prefix-0123456789", new byte[] {1}))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> media.put("short", new byte[] {1})).isInstanceOf(IllegalArgumentException.class);
        assertThat(media.get("../x")).isEmpty();
        media.delete("a/b");
        assertThat(objects).isEmpty();
    }

    @Test
    void aStorageErrorIsRaisedWithoutTheServiceText() {
        when(storage.create(any(BlobInfo.class), any(byte[].class)))
                .thenThrow(new StorageException(403, "bucket secret-bucket denied for account x"));
        GcsMediaStorage media = new GcsMediaStorage(storage, "secret-bucket", "");

        assertThatThrownBy(() -> media.put(KEY, new byte[] {1}))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("403")
                .hasMessageNotContaining("secret-bucket");
    }

    @Test
    void theSecretsStayOutOfToString() {
        MediaProperties.Gcs gcs = new MediaProperties.Gcs("b", "", "p", "{\"private_key\":\"top-secret\"}");

        assertThat(gcs.toString()).doesNotContain("top-secret").contains("b");
    }
}
