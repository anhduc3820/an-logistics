package vn.anlogistics.tms.order.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import vn.anlogistics.tms.order.infrastructure.OrderStore;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.shared.IdGenerator;

/** BR-06, Đ-36: văn phòng xin URL ký sẵn để tải ảnh cho đơn trả hàng. */
class OrderUploadTest {

    private static final UUID COMPANY = UUID.randomUUID();
    private static final UUID ORDER = UUID.randomUUID();
    private static final UUID PHOTO = UUID.randomUUID();

    private final CompanyContext context = mock(CompanyContext.class);
    private final OrderStore store = mock(OrderStore.class);
    private final FileStorage storage = mock(FileStorage.class);
    private final IdGenerator ids = () -> PHOTO;
    private final CreateOrderUploadUseCase useCase = new CreateOrderUploadUseCase(context, store, storage, ids);

    @BeforeEach
    void setUp() {
        when(context.requireCompanyId()).thenReturn(COMPANY);
        when(store.findById(COMPANY, ORDER)).thenReturn(Optional.of(mock(OrderStore.OrderRow.class)));
        when(storage.presignUpload(any(), anyString(), anyString(), org.mockito.ArgumentMatchers.anyLong(), any()))
                .thenAnswer(call -> new FileStorage.PresignedUpload(
                        call.getArgument(1), "https://s3.example/put", Map.of(), Instant.EPOCH));
    }

    @Test
    void presignsAKeyUnderTheOrderFolderFor15Minutes() {
        var result = useCase.handle(ORDER, "image/jpeg", 1000);

        var key = ArgumentCaptor.forClass(String.class);
        verify(storage)
                .presignUpload(
                        org.mockito.ArgumentMatchers.eq(FileStorage.Bucket.PROOFS),
                        key.capture(),
                        org.mockito.ArgumentMatchers.eq("image/jpeg"),
                        org.mockito.ArgumentMatchers.eq(1000L),
                        org.mockito.ArgumentMatchers.eq(Duration.ofMinutes(15)));
        assertThat(key.getValue()).isEqualTo("orders/" + COMPANY + "/" + ORDER + "/" + PHOTO + ".jpg");
        assertThat(result.key()).isEqualTo(key.getValue());
    }

    @Test
    void rejectsAFileThatIsNotAPhoto() {
        assertRejected("application/pdf", 1000);
    }

    @Test
    void rejectsAnEmptyOrOversizedPhoto() {
        assertRejected("image/png", 0);
        assertRejected("image/png", 10 * 1024 * 1024 + 1);
    }

    @Test
    void unknownOrderIsNotFound() {
        assertThatThrownBy(() -> useCase.handle(UUID.randomUUID(), "image/jpeg", 1000))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    private void assertRejected(String contentType, long length) {
        assertThatThrownBy(() -> useCase.handle(ORDER, contentType, length))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        verify(storage, never())
                .presignUpload(any(), anyString(), anyString(), org.mockito.ArgumentMatchers.anyLong(), any());
    }
}
