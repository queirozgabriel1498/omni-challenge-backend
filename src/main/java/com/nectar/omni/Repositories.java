package com.nectar.omni;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

interface ConversationRepository extends JpaRepository<Conversation, Long> {

    Optional<Conversation> findByProviderAndChannelAccountAndContactIdentity(
            String provider, String channelAccount, String contactIdentity);

    List<Conversation> findAllByOrderByLastMessageAtDesc();
}

interface MessageRepository extends JpaRepository<Message, Long> {

    List<Message> findByConversationIdOrderBySentAtAsc(Long conversationId);

    Message findFirstByConversationIdOrderBySentAtDesc(Long conversationId);

    /** Busca a ultima mensagem (por sentAt) de cada conversa em uma unica query. */
    @Query("SELECT m FROM Message m WHERE m.sentAt = " +
           "(SELECT MAX(m2.sentAt) FROM Message m2 WHERE m2.conversationId = m.conversationId)")
    List<Message> findLatestMessagePerConversation();
}
