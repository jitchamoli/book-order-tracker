package com.bookshop.ordertracker.order.messaging;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrderKafkaErrorHandlerTest {

    @Test
    void recoversAnInvalidEventOnlyAfterKafkaAcknowledgesTheDeadLetter() {
        KafkaTemplate<String, String> kafka = mock();
        SendResult<String, String> sent = mock();
        when(kafka.send(ArgumentMatchers.<ProducerRecord<String, String>>any()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker unavailable")))
                .thenReturn(CompletableFuture.completedFuture(sent));
        var handler = new OrderKafkaConfig().orderProcessingErrorHandler(kafka);
        var record = new ConsumerRecord<>(OrderKafkaConfig.TOPIC, 2, 7L, "key", "not-an-order-id");
        var failure = new IllegalArgumentException("Invalid order ID");

        assertThat(handler.handleOne(failure, record, null, null)).isFalse();
        assertThat(handler.handleOne(failure, record, null, null)).isTrue();
        verify(kafka, times(2)).send(argThat((ProducerRecord<String, String> deadLetter) ->
                deadLetter.topic().equals(OrderKafkaConfig.DEAD_LETTER_TOPIC)
                        && deadLetter.partition() == 2
                        && record.key().equals(deadLetter.key())
                        && record.value().equals(deadLetter.value())));
    }
}
