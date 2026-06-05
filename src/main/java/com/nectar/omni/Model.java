package com.nectar.omni;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

enum Direction {
    INBOUND, OUTBOUND
}

enum DeliveryStatus {
    PENDING, SENT, FAILED
}

@Entity
@Table(name = "conversations")
class Conversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String provider;

    /** Conta/numero/pagina pela qual a conversa entrou. */
    @Column(nullable = false)
    private String channelAccount;

    /** Identidade do contato dentro do provedor (telefone, handle, ...). */
    @Column(nullable = false)
    private String contactIdentity;

    private String contactName;

    private int unreadCount;

    private Instant lastMessageAt;

    Conversation() {
    }

    Conversation(String provider, String channelAccount, String contactIdentity, String contactName) {
        this.provider = provider;
        this.channelAccount = channelAccount;
        this.contactIdentity = contactIdentity;
        this.contactName = contactName;
    }

    Long getId() { return id; }
    String getProvider() { return provider; }
    String getChannelAccount() { return channelAccount; }
    String getContactIdentity() { return contactIdentity; }
    String getContactName() { return contactName; }
    int getUnreadCount() { return unreadCount; }
    Instant getLastMessageAt() { return lastMessageAt; }

    void setUnreadCount(int unreadCount) { this.unreadCount = unreadCount; }
    void setLastMessageAt(Instant lastMessageAt) { this.lastMessageAt = lastMessageAt; }
}

@Entity
@Table(name = "messages")
class Message {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Id do evento no provedor de origem. Nulo para mensagens enviadas pelo
     * atendente (outbound).
     */
    @Column(name = "external_id")
    private String externalId;

    @Column(nullable = false)
    private Long conversationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Direction direction;

    @Column(nullable = false, length = 4000)
    private String text;

    /** Momento em que a mensagem foi enviada, segundo o provedor/atendente. */
    @Column(nullable = false)
    private Instant sentAt;

    /** Momento em que o nosso sistema registrou a mensagem. */
    @Column(nullable = false)
    private Instant receivedAt;

    @Enumerated(EnumType.STRING)
    private DeliveryStatus deliveryStatus;

    Long getId() { return id; }
    String getExternalId() { return externalId; }
    Long getConversationId() { return conversationId; }
    Direction getDirection() { return direction; }
    String getText() { return text; }
    Instant getSentAt() { return sentAt; }
    Instant getReceivedAt() { return receivedAt; }
    DeliveryStatus getDeliveryStatus() { return deliveryStatus; }

    void setExternalId(String externalId) { this.externalId = externalId; }
    void setConversationId(Long conversationId) { this.conversationId = conversationId; }
    void setDirection(Direction direction) { this.direction = direction; }
    void setText(String text) { this.text = text; }
    void setSentAt(Instant sentAt) { this.sentAt = sentAt; }
    void setReceivedAt(Instant receivedAt) { this.receivedAt = receivedAt; }
    void setDeliveryStatus(DeliveryStatus deliveryStatus) { this.deliveryStatus = deliveryStatus; }
}
