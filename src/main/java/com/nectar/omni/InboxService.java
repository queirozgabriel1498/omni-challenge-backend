package com.nectar.omni;

import com.nectar.omni.Dtos.ConversationSummary;
import com.nectar.omni.Dtos.InboundRequest;
import com.nectar.omni.Dtos.MessageView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Regras da caixa de entrada: recebimento de mensagens (inbound), envio de
 * respostas (outbound) e consultas para a tela do atendente.
 */
@Service
class InboxService {

    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final ProviderClient providerClient;

    InboxService(ConversationRepository conversations, MessageRepository messages, ProviderClient providerClient) {
        this.conversations = conversations;
        this.messages = messages;
        this.providerClient = providerClient;
    }

    // --- Recebimento (webhook) ---

    @Transactional
    public MessageView ingest(InboundRequest req) {
        Conversation conversation = conversations
                .findByProviderAndChannelAccountAndContactIdentity(req.provider(), req.channelAccount(), req.contactIdentity())
                .orElseGet(() -> conversations.save(new Conversation(
                        req.provider(), req.channelAccount(), req.contactIdentity(), req.contactName())));

        Message message = new Message();
        message.setExternalId(req.externalId());
        message.setConversationId(conversation.getId());
        message.setDirection(Direction.INBOUND);
        message.setText(req.text());
        message.setSentAt(req.sentAt() != null ? req.sentAt() : Instant.now());
        message.setReceivedAt(Instant.now());
        // deliveryStatus fica null para inbound — conceito exclusivo de outbound
        messages.save(message);

        conversation.setUnreadCount(conversation.getUnreadCount() + 1);
        if (conversation.getLastMessageAt() == null || message.getSentAt().isAfter(conversation.getLastMessageAt())) {
            conversation.setLastMessageAt(message.getSentAt());
        }
        conversations.save(conversation);

        return MessageView.of(message);
    }

    // --- Consultas ---

    @Transactional(readOnly = true)
    public List<ConversationSummary> listConversations() {
        Map<Long, Message> lastMessages = new HashMap<>();
        for (Message m : messages.findLatestMessagePerConversation()) {
            lastMessages.put(m.getConversationId(), m);
        }

        List<ConversationSummary> result = new ArrayList<>();
        for (Conversation c : conversations.findAllByOrderByLastMessageAtDesc()) {
            Message last = lastMessages.get(c.getId());
            result.add(new ConversationSummary(
                    c.getId(), c.getProvider(), c.getChannelAccount(), c.getContactName(),
                    c.getContactIdentity(), c.getUnreadCount(), c.getLastMessageAt(),
                    last != null ? last.getText() : null));
        }
        return result;
    }

    @Transactional
    public List<MessageView> getMessages(Long conversationId) {
        Conversation conversation = conversations.findById(conversationId)
                .orElseThrow(() -> new IllegalArgumentException("Conversa nao encontrada: " + conversationId));

        // Abrir a conversa zera o contador de nao-lidas.
        conversation.setUnreadCount(0);
        conversations.save(conversation);

        List<MessageView> result = new ArrayList<>();
        for (Message m : messages.findByConversationIdOrderBySentAtAsc(conversationId)) {
            result.add(MessageView.of(m));
        }
        return result;
    }

    // --- Envio ---

    @Transactional
    public MessageView sendReply(Long conversationId, String text) {
        Conversation conversation = conversations.findById(conversationId)
                .orElseThrow(() -> new IllegalArgumentException("Conversa nao encontrada: " + conversationId));

        Message message = new Message();
        message.setConversationId(conversationId);
        message.setDirection(Direction.OUTBOUND);
        message.setText(text);
        message.setSentAt(Instant.now());
        message.setReceivedAt(Instant.now());
        message.setDeliveryStatus(DeliveryStatus.PENDING);
        messages.save(message);

        try {
            providerClient.send(conversation.getProvider(), conversation.getContactIdentity(), text);
            message.setDeliveryStatus(DeliveryStatus.SENT);
        } catch (Exception e) {
            message.setDeliveryStatus(DeliveryStatus.FAILED);
        }
        messages.save(message);

        conversation.setLastMessageAt(message.getSentAt());
        conversations.save(conversation);

        return MessageView.of(message);
    }
}

/**
 * Cliente mock do provedor de saida. Em producao bateria na API do
 * WhatsApp/Instagram/etc.
 */
@Component
class ProviderClient {

    private static final Logger log = LoggerFactory.getLogger(ProviderClient.class);

    void send(String provider, String toIdentity, String text) {
        if (ThreadLocalRandom.current().nextInt(100) < 30) {
            log.warn("[provider:{}] falha ao enviar para {}", provider, toIdentity);
            throw new IllegalStateException("Provedor " + provider + " indisponivel");
        }
        log.info("[provider:{}] enviado para {}: {}", provider, toIdentity, text);
    }
}
