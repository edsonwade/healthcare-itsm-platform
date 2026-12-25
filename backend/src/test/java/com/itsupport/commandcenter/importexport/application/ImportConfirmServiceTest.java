package com.itsupport.commandcenter.importexport.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.itsupport.commandcenter.importexport.domain.DuplicateStrategy;
import com.itsupport.commandcenter.shared.error.ConflictException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.util.unit.DataSize;

/** TASK-045: chunks, and what happens when one fails. */
class ImportConfirmServiceTest {

    private static final UUID JOB = UUID.randomUUID();
    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();
    private static final UUID C = UUID.randomUUID();

    private final ImportJobWriter writer = mock(ImportJobWriter.class);
    private final ImportConfirmService service =
            new ImportConfirmService(writer, new ImportProperties(DataSize.ofMegabytes(1), 100, 2));

    @Test
    void shouldImportInChunksAndRetryAFailedChunkRowByRow() {
        when(writer.start(JOB, DuplicateStrategy.UPDATE)).thenReturn(List.of(A, B, C));
        doThrow(new DataIntegrityViolationException("secret detail")).when(writer).importRows(JOB, List.of(A, B));
        doThrow(new DataIntegrityViolationException("secret detail")).when(writer).importRows(JOB, List.of(B));

        service.confirm(JOB, "UPDATE");

        InOrder order = inOrder(writer);
        order.verify(writer).start(JOB, DuplicateStrategy.UPDATE);
        order.verify(writer).importRows(JOB, List.of(A, B));
        order.verify(writer).importRows(JOB, List.of(A));
        order.verify(writer).importRows(JOB, List.of(B));
        order.verify(writer).fail(B, "The row could not be stored.");
        order.verify(writer).importRows(JOB, List.of(C));
        order.verify(writer).finish(JOB, true);
        verifyNoMoreInteractions(writer);
    }

    @Test
    void shouldGiveTheReasonOfARuleAndCloseTheImportAsFailedWhenItCannotGoOn() {
        when(writer.start(JOB, DuplicateStrategy.SKIP)).thenReturn(List.of(A));
        doThrow(new ConflictException("Not possible.")).when(writer).importRows(JOB, List.of(A));
        doThrow(new IllegalStateException("database gone")).when(writer).fail(A, "Not possible.");

        assertThatThrownBy(() -> service.confirm(JOB, "SKIP")).hasMessage("database gone");
        verify(writer).finish(JOB, false);
    }

    @Test
    void shouldTouchNothingWhenTheImportWasAlreadyConfirmed() {
        when(writer.start(any(), any())).thenThrow(new ConflictException("This import was already confirmed."));

        assertThatThrownBy(() -> service.confirm(JOB, "SKIP")).isInstanceOf(ConflictException.class);
        verify(writer, never()).finish(any(), anyBoolean());
    }
}
