package com.itsupport.commandcenter.search.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionAttribute;

/** AC-1 of TASK-041: every public method runs in a read-only transaction. */
class SimilarTicketsQueryServiceTest {

    @Test
    void shouldRunEveryPublicMethodInAReadOnlyTransaction() {
        AnnotationTransactionAttributeSource transactions = new AnnotationTransactionAttributeSource();

        assertThat(Arrays.stream(SimilarTicketsQueryService.class.getDeclaredMethods())
                .filter(method -> Modifier.isPublic(method.getModifiers())))
                .isNotEmpty()
                .allSatisfy((Method method) -> {
                    TransactionAttribute transaction = transactions.getTransactionAttribute(method,
                            SimilarTicketsQueryService.class);
                    assertThat(transaction).isNotNull();
                    assertThat(transaction.isReadOnly()).isTrue();
                });
    }
}
