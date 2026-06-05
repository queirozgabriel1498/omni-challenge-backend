package com.nectar.omni;

import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

/** DTOs de entrada e saida da API. */
public class Dtos {

    /** Corpo do webhook de mensagem recebida. */
    public record InboundRequest(
            String provider,
            String externalId,
            String channelAccount,
            String contactIdentity,
            String contactName,
            String text,
            Instant sentAt
    ) {
    }

    public record SendReplyRequest(@NotBlank String text) {
    }

    public record ConversationSummary(
            Long id,
            String provider,
            String channelAccount,
            String contactName,
            String contactIdentity,
            int unreadCount,
            Instant lastMessageAt,
            String lastMessagePreview
    ) {
    }

    public record MessageView(
            Long id,
            Long conversationId,
            String direction,
            String text,
            Instant sentAt,
            Instant receivedAt,
            String deliveryStatus
    ) {
        static MessageView of(Message m) {
            return new MessageView(
                    m.getId(),
                    m.getConversationId(),
                    m.getDirection() != null ? m.getDirection().name() : null,
                    m.getText(),
                    m.getSentAt(),
                    m.getReceivedAt(),
                    m.getDeliveryStatus() != null ? m.getDeliveryStatus().name() : null
            );
        }
    }
}
